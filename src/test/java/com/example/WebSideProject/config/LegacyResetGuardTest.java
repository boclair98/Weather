package com.example.WebSideProject.config;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LegacyResetGuardTest {
    private final DriverManagerDataSource db = new DriverManagerDataSource(
            "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
    private final JdbcTemplate jdbc = new JdbcTemplate(db);

    private Flyway migrations(String target) {
        return Flyway.configure().dataSource(db).callbacks(new LegacyResetGuard()).target(target).load();
    }

    @Test
    void refusesToApplyTheHistoricalResetOverExistingRows() {
        migrations("2").migrate();
        jdbc.update("insert into users(name,email) values (?,?)", "로컬", "preserve@example.test");
        assertThatThrownBy(() -> migrations("7").migrate())
                .isInstanceOf(FlywayException.class).hasStackTraceContaining("V3 reset blocked");
        assertThat(jdbc.queryForObject("select count(*) from users", Integer.class)).isOne();
    }

    @Test
    void emptyBootstrapAndAStoredV6SubscriptionCanUpgradeWithoutReplayingV3() {
        migrations("6").migrate();
        jdbc.update("insert into users(name,email) values (?,?)", "로컬", "upgrade@example.test");
        assertThat(migrations("7").migrate().migrationsExecuted).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from users where subscribed and not paused", Integer.class)).isOne();
    }
}
