package learnclass;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.Objects;

/** Shared, read-only authorization check. Actor identity comes from AuthService. */
public final class PermissionService {
    public enum Action {
        APPROVE_MEMBER, GRADE_SUBMISSION, PROMOTE_CO_OWNER, READ_DOCUMENT, CREATE_ACTIVITY
    }

    private final Connection connection;
    private final AuthService auth;

    public PermissionService(Connection connection, AuthService auth) {
        this.connection = Objects.requireNonNull(connection);
        this.auth = Objects.requireNonNull(auth);
    }

    /** Global administration is separate from teaching permissions in a class. */
    public Map<String, Object> checkAdmin(String token) throws SQLException {
        var actor = auth.current(token);
        if (!"OK".equals(actor.get("status")) || !"ADMIN".equals(actor.get("systemRole"))) {
            return decision(false);
        }
        return Map.of("status", "OK", "actorId", actor.get("userId"));
    }

    public Map<String, Object> checkTeacher(String token) throws SQLException {
        var actor = auth.current(token);
        if (!"OK".equals(actor.get("status")) || !"TEACHER".equals(actor.get("systemRole"))) {
            return decision(false);
        }
        return Map.of("status", "OK", "actorId", actor.get("userId"));
    }

    public Map<String, Object> check(String token, String actionName, long classId) throws SQLException {
        Action action;
        try { action = Action.valueOf(actionName == null ? "" : actionName); }
        catch (IllegalArgumentException error) { return decision(false); }
        var current = auth.current(token);
        if (!"OK".equals(current.get("status")) || classId <= 0) { return decision(false); }
        long actorId = ((Number) current.get("userId")).longValue();
        // All mutable authorization data is read together, rather than trusting
        // a menu choice, a supplied actor ID, or a role cached at login time.
        try (var statement = connection.prepareStatement("""
                SELECT u.system_role, u.status AS user_status, c.owner_id,
                       c.status AS class_status, cm.class_role, cm.status AS member_status
                FROM users u CROSS JOIN classes c
                LEFT JOIN class_members cm ON cm.class_id = c.class_id AND cm.user_id = u.user_id
                WHERE u.user_id = ? AND c.class_id = ?
                """)) {
            statement.setLong(1, actorId);
            statement.setLong(2, classId);
            try (var row = statement.executeQuery()) {
                if (!row.next() || !"ACTIVE".equals(row.getString("user_status"))
                        || !"ACTIVE".equals(row.getString("class_status"))) { return decision(false); }
                boolean owner = "TEACHER".equals(row.getString("system_role"))
                        && row.getLong("owner_id") == actorId;
                boolean member = "STUDENT".equals(row.getString("system_role"))
                        && "ACTIVE".equals(row.getString("member_status"));
                boolean coOwner = member && "CO_OWNER".equals(row.getString("class_role"));
                return decision(switch (action) {
                    case APPROVE_MEMBER -> owner || coOwner;
                    case GRADE_SUBMISSION, PROMOTE_CO_OWNER, CREATE_ACTIVITY -> owner;
                    case READ_DOCUMENT -> owner || member;
                });
            }
        }
    }

    private static Map<String, Object> decision(boolean allowed) {
        return Map.of("status", allowed ? "OK" : "DENIED");
    }
}
