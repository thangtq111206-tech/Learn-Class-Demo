package learnclass;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** PostgreSQL DCL demo. Role bootstrap belongs to psql, never to a Java superuser connection. */
public final class DclService {
    private final Connection application;
    public DclService(Connection application) { this.application=Objects.requireNonNull(application); }

    public Map<String,Object> applicationRole() throws SQLException {
        try(var statement=application.createStatement();var row=statement.executeQuery("""
                SELECT current_user,rolsuper,rolcreaterole,current_database() FROM pg_roles WHERE rolname=current_user
                """)) {
            row.next();return Map.of("status","OK","username",row.getString(1),"isSuperuser",row.getBoolean(2),"canCreateRoles",row.getBoolean(3),"database",row.getString(4));
        }
    }

    public List<String> publicViewColumns() throws SQLException {
        try(var statement=application.createStatement();var rows=statement.executeQuery("""
                SELECT column_name FROM information_schema.columns WHERE table_schema='public' AND table_name='v_public_users' ORDER BY ordinal_position
                """)) {
            List<String> columns=new ArrayList<>();while(rows.next()) { columns.add(rows.getString(1)); }return List.copyOf(columns);
        }
    }

    /** Test fixture object setup only. Groups/login must already exist from 05_permissions.sql. */
    public Map<String,Object> prepareTestPermissions() throws SQLException,IOException {
        requireTestDatabase();
        try(var owner=freshApplicationConnection()) {
            owner.setAutoCommit(false);
            try(var statement=owner.createStatement()) {
                statement.execute(Files.readString(Path.of("sql","04_views_routines.sql"),StandardCharsets.UTF_8));
                statement.execute(Files.readString(Path.of("sql","dcl","object_grants.sql"),StandardCharsets.UTF_8));
                owner.commit();
            } catch(SQLException | RuntimeException error) { owner.rollback();throw error; }
        }
        return Map.of("status","OK");
    }

    public Map<String,Object> revokePublicUsersSelect() throws SQLException { return changeViewGrant(false); }
    public Map<String,Object> grantPublicUsersSelect() throws SQLException { return changeViewGrant(true); }

    private Map<String,Object> changeViewGrant(boolean grant) throws SQLException {
        requireTestDatabase();
        try(var owner=freshApplicationConnection();var statement=owner.createStatement()) {
            try(var row=statement.executeQuery("""
                    SELECT 1 FROM pg_class WHERE oid=to_regclass('public.v_public_users') AND relkind='v'
                    AND relowner=(SELECT oid FROM pg_roles WHERE rolname=current_user)
                    AND obj_description(oid,'pg_class')='LearnClass DCL public users v1'
                    """)) {
                if (!row.next()) { throw new SQLException("Managed DCL view is not installed for this application owner","55000"); }
            }
            statement.execute(grant ? "GRANT SELECT ON public.v_public_users TO db_student" : "REVOKE SELECT ON public.v_public_users FROM db_student");
        }
        return Map.of("status","OK");
    }

    /** Only predefined harmless probes, on a fresh authenticated DB Student login. */
    public Map<String,Object> executeAs(String role,String sql) throws SQLException {
        if (!"db_student_login".equals(role)) { throw new IllegalArgumentException("Only the dedicated DB Student demo login is supported"); }
        String key=Objects.requireNonNull(sql).strip().replaceAll("\\s+"," ").replaceAll(";$","").toLowerCase(Locale.ROOT).replace("public.","");
        String query=switch(key) {
            case "select count(*) from v_public_users" -> "SELECT count(*) FROM public.v_public_users";
            case "select is_correct from quiz_options" -> "SELECT is_correct FROM public.quiz_options";
            case "select password_hash from users" -> "SELECT password_hash FROM public.users";
            case "select password_hash from v_public_users" -> "SELECT password_hash FROM public.v_public_users";
            case "select count(*) from users" -> "SELECT count(*) FROM public.users";
            case "update users set full_name=full_name where false" -> "UPDATE public.users SET full_name=full_name WHERE false";
            case "set role db_teacher" -> "SET ROLE db_teacher";
            case "set role db_admin" -> "SET ROLE db_admin";
            default -> throw new IllegalArgumentException("Select a predefined DCL probe, not arbitrary SQL");
        };
        requireTestDatabase();String stage="CONNECT";
        try(var student=DatabaseConnection.getDclConnection()) {
            if (!application.getMetaData().getURL().equals(student.getMetaData().getURL())) {
                throw new IllegalArgumentException("DCL and application must target the same dedicated test database");
            }
            try(var identity=student.createStatement();var row=identity.executeQuery("SELECT current_user,session_user")) {
                row.next();if (!role.equals(row.getString(1)) || !role.equals(row.getString(2))) { throw new IllegalArgumentException("Unexpected DCL connection identity"); }
            }
            stage="QUERY";Map<String,Object> result=new LinkedHashMap<>();
            result.put("status","OK");result.put("sqlState","00000");result.put("username",role);result.put("stage",stage);
            try(var statement=student.createStatement()) {
                if (statement.execute(query)) {
                    try(var rows=statement.getResultSet()) {
                        long count=0;
                        while(rows.next()) {
                            if (count==0 && "count".equals(rows.getMetaData().getColumnLabel(1))) { result.put("value",rows.getLong(1)); }
                            count++;
                        }
                        result.put("resultRows",count);
                    }
                } else { result.put("updatedRows",statement.getUpdateCount()); }
            }
            return Collections.unmodifiableMap(result);
        } catch(SQLException error) {
            return Map.of("status","QUERY".equals(stage) && "42501".equals(error.getSQLState()) ? "DENIED" : "ERROR",
                    "sqlState",Objects.toString(error.getSQLState(),"NONE"),"stage",stage,"username",role);
        }
    }

    private Connection freshApplicationConnection() throws SQLException {
        Connection fresh=DatabaseConnection.getTestConnection();
        if (!fresh.getMetaData().getURL().equals(application.getMetaData().getURL())) {
            fresh.close();throw new IllegalArgumentException("Application and test configuration must point to the same test database for DCL changes");
        }
        return fresh;
    }
    private void requireTestDatabase() throws SQLException {
        try(var statement=application.createStatement();var row=statement.executeQuery("SELECT current_database()")) {
            if (!row.next() || !row.getString(1).endsWith("_test")) { throw new IllegalArgumentException("DCL demo only supports a dedicated _test database"); }
        }
    }
}
