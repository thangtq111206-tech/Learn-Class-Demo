package learnclass;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.SQLNonTransientConnectionException;
import java.util.Properties;

/** PostgreSQL connections configured by environment or local properties; no embedded credentials. */
public final class DatabaseConnection {
    private DatabaseConnection() { }

    public static Connection getConnection() throws SQLException {
        return connect("LEARNCLASS_DB_", false);
    }

    public static Connection getTestConnection() throws SQLException {
        return connect("LEARNCLASS_TEST_DB_", true);
    }

    public static Connection getDclConnection() throws SQLException {
        if (!"db_student_login".equals(required("LEARNCLASS_DCL_DB_USER"))) {
            throw new IllegalArgumentException("DCL demo requires its dedicated db_student_login account");
        }
        return connect("LEARNCLASS_DCL_DB_", true);
    }

    private static Connection connect(String prefix, boolean test) throws SQLException {
        String url = required(prefix + "URL");
        if (!url.matches("jdbc:postgresql://[^/\\s]+/[A-Za-z0-9_]+")) {
            throw new IllegalArgumentException("Use a PostgreSQL JDBC URL without credentials or query parameters");
        }
        if (test && !url.matches("jdbc:postgresql://[^/\\s]+/[A-Za-z0-9_]+_test")) {
            throw new IllegalArgumentException("Test database URL must end in _test");
        }
        Properties properties = new Properties();
        properties.setProperty("user", required(prefix + "USER"));
        properties.setProperty("password", required(prefix + "PASSWORD"));
        properties.setProperty("ApplicationName", "LearnClass");
        properties.setProperty("connectTimeout", "5");
        properties.setProperty("socketTimeout", "15");
        Connection connection = DriverManager.getConnection(url, properties);
        try (var statement = connection.prepareStatement(
                "SELECT current_database(), rolsuper FROM pg_roles WHERE rolname = current_user");
             var result = statement.executeQuery()) {
            if (!result.next() || result.getBoolean(2)) {
                throw new SQLNonTransientConnectionException("LearnClass refuses a PostgreSQL superuser connection");
            }
            if (test && !result.getString(1).endsWith("_test")) {
                throw new SQLNonTransientConnectionException("Actual test database name must end in _test");
            }
            return connection;
        } catch (SQLException | RuntimeException error) {
            try { connection.close(); } catch (SQLException closeError) { error.addSuppressed(closeError); }
            throw error;
        }
    }

    private static String required(String name) {
        return ApplicationConfig.required(name);
    }
}
