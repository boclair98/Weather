package com.example.WebSideProject.config;

import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.callback.Callback;
import org.flywaydb.core.api.callback.Context;
import org.flywaydb.core.api.callback.Event;
import org.springframework.stereotype.Component;

import java.sql.SQLException;

/** V3 was a one-time reset. Keep its deployed checksum intact but never replay it over data. */
@Component
public final class LegacyResetGuard implements Callback {
    @Override
    public boolean supports(Event event, Context context) {
        return event == Event.BEFORE_EACH_MIGRATE;
    }

    @Override
    public boolean canHandleInTransaction(Event event, Context context) {
        return true;
    }

    @Override
    public String getCallbackName() {
        return "protect-existing-weather-data";
    }

    @Override
    public void handle(Event event, Context context) {
        var migration = context.getMigrationInfo();
        if (migration == null || migration.getVersion() == null
                || !"3".equals(migration.getVersion().getVersion())) return;
        var connection = context.getConnection();
        try (var statement = connection.createStatement()) {
            if ("PostgreSQL".equals(connection.getMetaData().getDatabaseProductName())) {
                if (connection.getAutoCommit()) {
                    throw new FlywayException("V3 requires a transactional PostgreSQL migration.");
                }
                // Prevent a first write between the check and the historic DELETE statements.
                // The locks are released by Flyway on commit or rollback of the migration.
                statement.execute("lock table users, weather_mail_histories, shedlock in share row exclusive mode nowait");
            }
            try (var rows = statement.executeQuery("""
                        select exists(select 1 from users)
                            or exists(select 1 from weather_mail_histories)
                            or exists(select 1 from shedlock)
                        """)) {
                if (!rows.next() || rows.getBoolean(1)) {
                    throw new FlywayException("V3 reset blocked. Check the existing weather database and migration history.");
                }
            }
        } catch (SQLException failure) {
            throw new FlywayException("Could not verify an empty database before V3. Migration stopped.", failure);
        }
    }
}
