package learnclass;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.util.Map;

/** Local functional checks against the configured database. All SQL is read-only. */
public final class VerifySetup {
    private static int checks;

    public static void main(String[] args) throws Exception {
        try (var connection = DatabaseConnection.getConnection(); var auth = new AuthService(connection)) {
            connection.setReadOnly(true);
            connection.setAutoCommit(false);
            var identity = connection.createStatement().executeQuery("""
                    SELECT current_database(), current_user, rolsuper, rolcreatedb, rolcreaterole
                    FROM pg_roles WHERE rolname=current_user
                    """);
            identity.next();
            System.out.println("Database: " + identity.getString(1) + "; JDBC user: " + identity.getString(2));
            check(!identity.getBoolean(3) && !identity.getBoolean(4) && !identity.getBoolean(5),
                    "JDBC account has no superuser/create database/create role privilege");
            identity.close();

            try (var statement = connection.createStatement(); var tables = statement.executeQuery("""
                    SELECT count(*) FROM information_schema.tables
                    WHERE table_schema='public' AND table_type='BASE TABLE'
                    """)) {
                tables.next();
                check(tables.getInt(1) == 11, "All 11 business tables exist");
            }
            // The checked-in assessment script contains two read-only result sets.
            String validation = Files.readString(Path.of("sql/checks/assessment_seed_check.sql"))
                    .replace("BEGIN READ ONLY;", "").replace("COMMIT;", "");
            try (var statement = connection.createStatement()) {
                boolean hasResult = statement.execute(validation);
                while (hasResult || statement.getUpdateCount() != -1) {
                    if (hasResult) {
                        try (var result = statement.getResultSet()) {
                            while (result.next()) {
                                String metric = result.getString(1);
                                long actual = result.getLong(2);
                                System.out.println(metric + " = " + actual);
                                if (metric.startsWith("invalid_")) { check(actual == 0, metric); }
                                if (metric.equals("assessment_students")) { check(actual == 1200, metric); }
                                if (metric.equals("assessment_teachers")) { check(actual == 12, metric); }
                            }
                        }
                    }
                    hasResult = statement.getMoreResults();
                }
            }

            // Use the updated assessment fixtures. Existing baseline accounts may
            // have different credentials on a database previously used by hand.
            var teacher = auth.login("teacher01@assessment.test.local", "123456");
            var student = auth.login("student0001@assessment.test.local", "123456");
            check(ok(teacher), "Updated assessment Teacher login");
            check(ok(student), "Updated assessment Student login");
            check(!ok(auth.login("blocked@test.local", "123456")), "Blocked account login denied");
            String teacherToken = (String) teacher.get("sessionToken");
            String studentToken = (String) student.get("sessionToken");
            long classId;
            long activityId;
            try (var statement = connection.prepareStatement("""
                    SELECT c.class_id,a.activity_id FROM classes c
                    JOIN activities a USING(class_id)
                    WHERE c.owner_id=? AND c.status='ACTIVE'
                      AND a.type='ASSIGNMENT' AND a.status IN ('PUBLISHED','CLOSED')
                    ORDER BY c.class_id,a.activity_id LIMIT 1
                    """)) {
                statement.setLong(1, ((Number) teacher.get("userId")).longValue());
                try (var result = statement.executeQuery()) {
                    check(result.next(), "Updated Teacher has a class and a published/closed Assignment");
                    classId = result.getLong(1);
                    activityId = result.getLong(2);
                }
            }
            System.out.println("Report scopes: classId=" + classId + "; activityId=" + activityId);
            var reports = new ReportService(connection, auth);
            for (var definition : reports.definitions()) {
                String name = definition.name();
                boolean studentReport = definition.scope() == ReportService.Scope.STUDENT;
                long scopeId = definition.scope().name().startsWith("ACTIVITY") ? activityId : classId;
                var response = reports.run(studentReport ? studentToken : teacherToken, name, scopeId);
                check(ok(response), "SQL report " + definition.option() + " " + name
                        + " (rows=" + response.get("rowCount") + ")");
            }
            check(!ok(reports.run(studentToken, "average_grade", activityId)), "Student cannot read Owner grade report");
            var outsider = auth.login("teacher02@assessment.test.local", "123456");
            check(ok(outsider), "Outsider fixture login");
            check(!ok(reports.run((String) outsider.get("sessionToken"), "class_documents", classId)),
                    "Outsider cannot read another class documents");
            check(ok(reports.run(studentToken, "my_classes", 0)),
                    "Updated assessment Student can query own classes");
            connection.rollback();
        }
        System.out.println("PASS: " + checks + " functional checks; no business data changed.");
    }

    private static boolean ok(Map<String, Object> value) { return "OK".equals(value.get("status")); }

    private static void check(boolean pass, String label) {
        if (!pass) { throw new IllegalStateException("FAIL: " + label); }
        checks++;
        System.out.println("PASS " + checks + ": " + label);
    }
}
