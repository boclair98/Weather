import com.example.WebSideProject.config.LegacyResetGuard;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.callback.Callback;
import org.flywaydb.core.api.callback.Context;
import org.flywaydb.core.api.callback.Event;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Runs only inside the disposable local QA cluster with the packaged migration classes. */
public class PostgresGuardProbe {
    private static final String INSERT =
            "insert into guard_only.users(name,email) values ('test', 'guard@example.test')";

    public static void main(String[] args) throws SQLException {
        var url = "jdbc:postgresql://127.0.0.1:" + Integer.parseInt(args[0]) + "/postgres";
        var password = System.getenv("WEATHER_QA_TEMP_PASSWORD");
        if (password == null || password.length() != 72) throw new IllegalStateException("Missing fixture");
        var guard = new LegacyResetGuard();
        var blocked = new AtomicBoolean();
        try (var other = DriverManager.getConnection(url, "weather_test", password);
             var writer = other.createStatement()) {
            writer.execute("set lock_timeout = '350ms'");
            var callback = new Callback() {
                public boolean supports(Event event, Context context) { return guard.supports(event, context); }
                public boolean canHandleInTransaction(Event event, Context context) {
                    return guard.canHandleInTransaction(event, context);
                }
                public String getCallbackName() { return "test-existing-data-guard"; }
                public void handle(Event event, Context context) {
                    guard.handle(event, context);
                    if (!"3".equals(context.getMigrationInfo().getVersion().getVersion())) return;
                    try {
                        writer.executeUpdate(INSERT);
                        throw new AssertionError("Concurrent insert escaped empty-database check");
                    } catch (SQLException e) {
                        if (!"55P03".equals(e.getSQLState())) throw new IllegalStateException(e);
                        blocked.set(true);
                    }
                }
            };
            Flyway.configure().dataSource(url, "weather_test", password).schemas("guard_only")
                    .callbacks(callback).load().migrate();
            if (!blocked.get() || writer.executeUpdate(INSERT) != 1) throw new AssertionError("Write after V3 failed");
        }
    }
}
