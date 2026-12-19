package learnclass;

import java.sql.SQLException;

/** T01 connection diagnostic, not a login/menu or business service. */
public final class DatabaseCheck {
    private DatabaseCheck() { }

    public static void main(String[] args) {
        if (args.length != 1 || !"--test".equals(args[0])) {
            System.err.println("Usage: learnclass.DatabaseCheck --test (LEARNCLASS_TEST_DB_* environment)");
            System.exit(2);
        }
        try (var connection = DatabaseConnection.getTestConnection();
             var statement = connection.createStatement();
             var result = statement.executeQuery("""
                     SELECT current_database(), current_user,
                         (SELECT rolsuper FROM pg_roles WHERE rolname = current_user),
                         (SELECT count(*) FROM information_schema.tables
                          WHERE table_schema = 'public' AND table_type = 'BASE TABLE')
                     """)) {
            result.next();
            System.out.println("Connection: OK");
            System.out.println("Database: " + result.getString(1));
            System.out.println("User: " + result.getString(2));
            System.out.println("Superuser: " + result.getBoolean(3));
            System.out.println("Business tables: " + result.getInt(4));
        } catch (SQLException error) {
            System.err.println("Connection failed; SQLState=" + error.getSQLState()
                    + ". Check host, port, database and local credentials.");
            System.exit(1);
        } catch (IllegalArgumentException error) {
            System.err.println(error.getMessage());
            System.exit(1);
        }
    }
}
