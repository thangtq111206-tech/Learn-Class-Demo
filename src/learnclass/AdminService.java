package learnclass;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Global account/class administration; no teaching or grading privileges. */
public final class AdminService {
    private final Connection connection;
    private final PermissionService permissions;

    public AdminService(Connection connection, AuthService auth) {
        this.connection = Objects.requireNonNull(connection);
        this.permissions = new PermissionService(connection, auth);
    }

    public Map<String, Object> listUsers(String token) throws SQLException {
        var actor = permissions.checkAdmin(token);
        if (!"OK".equals(actor.get("status"))) { return status("DENIED"); }
        try (var statement = connection.prepareStatement("""
                SELECT user_id, full_name, email, system_role, status FROM users
                WHERE EXISTS (SELECT 1 FROM users a
                              WHERE a.user_id=? AND a.system_role='ADMIN' AND a.status='ACTIVE')
                ORDER BY user_id
                """)) {
            statement.setLong(1, ((Number) actor.get("actorId")).longValue());
            try (var rows = statement.executeQuery()) {
                List<Map<String, Object>> users = new ArrayList<>();
                while (rows.next()) {
                    users.add(Map.of("userId", rows.getLong("user_id"), "fullName", rows.getString("full_name"),
                            "email", rows.getString("email"), "systemRole", rows.getString("system_role"),
                            "status", rows.getString("status")));
                }
                return users.isEmpty() ? status("DENIED") : Map.of("status", "OK", "users", List.copyOf(users));
            }
        }
    }

    public Map<String, Object> blockUser(String token, long userId) throws SQLException {
        return update(token, userId, "BLOCKED", """
                UPDATE users SET status=? WHERE user_id=?
                AND EXISTS (SELECT 1 FROM users a WHERE a.user_id=? AND a.system_role='ADMIN' AND a.status='ACTIVE')
                """);
    }

    public Map<String, Object> unblockUser(String token, long userId) throws SQLException {
        return update(token, userId, "ACTIVE", """
                UPDATE users SET status=? WHERE user_id=?
                AND EXISTS (SELECT 1 FROM users a WHERE a.user_id=? AND a.system_role='ADMIN' AND a.status='ACTIVE')
                """);
    }

    public Map<String, Object> disableClass(String token, long classId) throws SQLException {
        return update(token, classId, "DISABLED", """
                UPDATE classes SET status=? WHERE class_id=?
                AND EXISTS (SELECT 1 FROM users a WHERE a.user_id=? AND a.system_role='ADMIN' AND a.status='ACTIVE')
                """);
    }

    // SQL is supplied only by the three constant statements above. User data is bound.
    private Map<String, Object> update(String token, long id, String state, String sql) throws SQLException {
        var actor = permissions.checkAdmin(token);
        if (!"OK".equals(actor.get("status"))) { return status("DENIED"); }
        if (id <= 0) { return status("INVALID"); }
        try (var statement = connection.prepareStatement(sql)) {
            statement.setString(1, state);
            statement.setLong(2, id);
            statement.setLong(3, ((Number) actor.get("actorId")).longValue());
            if (statement.executeUpdate() == 1) { return status("OK"); }
        }
        return status("OK".equals(permissions.checkAdmin(token).get("status")) ? "NOT_FOUND" : "DENIED");
    }

    private static Map<String, Object> status(String value) { return Map.of("status", value); }
}
