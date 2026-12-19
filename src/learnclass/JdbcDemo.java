package learnclass;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;

/** Read-only JDBC walkthrough. Credentials come from the existing local configuration. */
public final class JdbcDemo {
    private static boolean paced;

    private JdbcDemo() { }

    public static void main(String[] args) {
        paced = Arrays.asList(args).contains("--paced");
        try {
            if (paced) { System.out.print("\033[2J\033[H"); System.out.flush(); }
            System.out.println("LEARNCLASS | JAVA + JDBC + POSTGRESQL");
            System.out.println("Du lieu va ket qua ben duoi duoc truy van truc tiep tu PostgreSQL.");
            pause(8);
            try (Connection connection = DatabaseConnection.getConnection()) {
                connection.setReadOnly(true);
                connection.setAutoCommit(false);
                var metadata = connection.getMetaData();
                System.out.println("\n[1/4] KET NOI JDBC THANH CONG");
                System.out.println("Java       : " + System.getProperty("java.version"));
                System.out.println("Driver     : " + metadata.getDriverName() + " " + metadata.getDriverVersion());
                System.out.println("PostgreSQL : " + metadata.getDatabaseProductVersion());
                query(connection, "SELECT current_database() AS database, current_user AS db_user", null);
                pause(12);

                System.out.println("\n[2/4] THONG KE DU LIEU HIEN TAI");
                query(connection, """
                        SELECT 'users' AS table_name, count(*) AS row_count FROM users
                        UNION ALL SELECT 'classes', count(*) FROM classes
                        UNION ALL SELECT 'class_members', count(*) FROM class_members
                        UNION ALL SELECT 'activities', count(*) FROM activities
                        UNION ALL SELECT 'submissions', count(*) FROM submissions
                        """, null);
                pause(18);

                System.out.println("\n[3/4] SELECT + JOIN + GROUP BY: 5 LOP DAU TIEN");
                query(connection, """
                        SELECT c.class_id, c.class_name, count(m.user_id) AS active_members
                        FROM classes c
                        LEFT JOIN class_members m ON m.class_id = c.class_id AND m.status = 'ACTIVE'
                        WHERE c.join_code LIKE 'LC%'
                        GROUP BY c.class_id, c.class_name
                        ORDER BY c.class_id LIMIT 5
                        """, null);
                pause(20);

                System.out.println("\n[4/4] PREPARED STATEMENT: TRUY VAN CO THAM SO");
                query(connection, """
                        SELECT activity_id, title, type, status
                        FROM activities WHERE class_id = ?
                        ORDER BY activity_id LIMIT 6
                        """, 105L);
                connection.commit();
                pause(14);
            }
            System.out.println("\nHOAN TAT: ket noi, truy van va dong tai nguyen JDBC thanh cong.");
            System.out.println("Toan bo truy van trong demo chi doc du lieu.");
            pause(8);
        } catch (SQLException error) {
            System.err.println("JDBC failed; SQLState=" + error.getSQLState()
                    + ". Check the local database configuration.");
            System.exit(1);
        } catch (IllegalArgumentException error) {
            System.err.println(error.getMessage());
            System.exit(1);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            System.err.println("Demo interrupted.");
            System.exit(1);
        }
    }

    private static void query(Connection connection, String sql, Long classId)
            throws SQLException, InterruptedException {
        System.out.println("\nSQL:\n" + sql.strip() + ";");
        if (classId != null) {
            System.out.println("Bind parameter 1 = " + classId + " (PreparedStatement.setLong)");
        }
        pause(5);
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            if (classId != null) { statement.setLong(1, classId); }
            try (ResultSet result = statement.executeQuery()) {
                var metadata = result.getMetaData();
                int columns = metadata.getColumnCount();
                for (int i = 1; i <= columns; i++) {
                    System.out.printf("%-28s", metadata.getColumnLabel(i));
                }
                System.out.println("\n" + "-".repeat(columns * 28));
                int rows = 0;
                while (result.next()) {
                    for (int i = 1; i <= columns; i++) {
                        System.out.printf("%-28s", result.getString(i));
                    }
                    System.out.println();
                    rows++;
                }
                System.out.println("(" + rows + " rows)");
            }
        }
    }

    private static void pause(int seconds) throws InterruptedException {
        if (paced) { Thread.sleep(seconds * 1000L); }
    }
}
