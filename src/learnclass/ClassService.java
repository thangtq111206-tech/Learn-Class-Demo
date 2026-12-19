package learnclass;

import java.sql.Connection;
import java.sql.SQLException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Collections;
import java.util.LinkedHashMap;

/** Class creation, scoped listing/selection, and Student join requests. */
public final class ClassService {
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String APPROVAL_GUARD = """
            EXISTS (SELECT 1 FROM classes c
                JOIN users actor ON actor.user_id=?
                LEFT JOIN class_members moderator ON moderator.class_id=c.class_id AND moderator.user_id=actor.user_id
                WHERE c.class_id=? AND c.status='ACTIVE' AND actor.status='ACTIVE'
                  AND ((actor.system_role='TEACHER' AND c.owner_id=actor.user_id)
                    OR (actor.system_role='STUDENT' AND moderator.class_role='CO_OWNER' AND moderator.status='ACTIVE')))
            """;
    private final Connection connection;
    private final AuthService auth;
    private final PermissionService permissions;

    public ClassService(Connection connection, AuthService auth) {
        this.connection = Objects.requireNonNull(connection);
        this.auth = Objects.requireNonNull(auth);
        permissions = new PermissionService(connection, auth);
    }

    /** Console creation generates a code; the database UNIQUE constraint arbitrates collisions. */
    public Map<String, Object> createClass(String token, String name, String policy,
                                          String description) throws SQLException {
        for (int attempt = 0; attempt < 16; attempt++) {
            var code = new StringBuilder(6);
            for (int i = 0; i < 6; i++) {
                code.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
            }
            var result = createClass(token, name, code.toString(), policy, description);
            if ("OK".equals(result.get("status"))) {
                return Map.of("status", "OK", "classId", result.get("classId"), "joinCode", code.toString());
            }
            if (!"CONFLICT".equals(result.get("status"))) { return result; }
        }
        return status("CONFLICT");
    }

    public Map<String, Object> createClass(String token, String name, String code, String policy,
                                           String description) throws SQLException {
        var actor = permissions.checkTeacher(token);
        if (!"OK".equals(actor.get("status"))) { return status("DENIED"); }
        if (name == null || name.isBlank() || name.strip().length() > 150
                || code == null || code.isBlank() || code.strip().length() > 32
                || !("OPEN".equals(policy) || "APPROVAL".equals(policy))) { return status("INVALID"); }
        var savepoint = connection.getAutoCommit() ? null : connection.setSavepoint();
        try (var statement = connection.prepareStatement("""
                INSERT INTO classes(owner_id,class_name,description,join_code,join_policy,status)
                SELECT user_id, ?, ?, ?, ?, 'ACTIVE' FROM users
                WHERE user_id=? AND system_role='TEACHER' AND status='ACTIVE'
                RETURNING class_id
                """)) {
            statement.setString(1, name.strip());
            statement.setString(2, description);
            statement.setString(3, code.strip());
            statement.setString(4, policy);
            statement.setLong(5, ((Number) actor.get("actorId")).longValue());
            try (var row = statement.executeQuery()) {
                Map<String, Object> result = row.next()
                        ? Map.of("status", "OK", "classId", row.getLong(1)) : status("DENIED");
                if (savepoint != null) { connection.releaseSavepoint(savepoint); }
                return result;
            }
        } catch (SQLException error) {
            if (savepoint != null) {
                connection.rollback(savepoint);
                connection.releaseSavepoint(savepoint);
            }
            if ("23505".equals(error.getSQLState())) { return status("CONFLICT"); }
            throw error;
        }
    }

    public Map<String, Object> listMyClasses(String token) throws SQLException {
        var actor = auth.current(token);
        if (!"OK".equals(actor.get("status"))) { return status("DENIED"); }
        try (var statement = connection.prepareStatement("""
                SELECT c.class_id,c.owner_id,c.class_name,c.join_code,c.join_policy,c.status,
                       CASE WHEN c.owner_id=u.user_id AND u.system_role='TEACHER' THEN 'OWNER'
                            ELSE cm.class_role END AS relation
                FROM users u CROSS JOIN classes c
                LEFT JOIN class_members cm ON cm.class_id=c.class_id AND cm.user_id=u.user_id
                WHERE u.user_id=? AND u.status='ACTIVE' AND c.status='ACTIVE'
                  AND ((u.system_role='TEACHER' AND c.owner_id=u.user_id)
                    OR (u.system_role='STUDENT' AND cm.status='ACTIVE'))
                ORDER BY c.class_id
                """)) {
            statement.setLong(1, ((Number) actor.get("userId")).longValue());
            try (var rows = statement.executeQuery()) {
                List<Map<String, Object>> classes = new ArrayList<>();
                List<Long> ids = new ArrayList<>();
                while (rows.next()) {
                    long id = rows.getLong("class_id");
                    ids.add(id);
                    classes.add(Map.of("classId", id, "ownerId", rows.getLong("owner_id"),
                            "className", rows.getString("class_name"), "joinCode", rows.getString("join_code"),
                            "joinPolicy", rows.getString("join_policy"), "status", rows.getString("status"),
                            "relation", rows.getString("relation")));
                }
                return Map.of("status", "OK", "classIds", List.copyOf(ids), "classes", List.copyOf(classes));
            }
        }
    }

    public Map<String, Object> joinClass(String token, String code) throws SQLException {
        var actor = auth.current(token);
        if (!"OK".equals(actor.get("status")) || !"STUDENT".equals(actor.get("systemRole"))) {
            return status("DENIED");
        }
        if (code == null || code.isBlank() || code.strip().length() > 32) { return status("INVALID"); }
        long classId;
        try (var statement = connection.prepareStatement("SELECT class_id,status FROM classes WHERE join_code=?")) {
            statement.setString(1, code.strip());
            try (var row = statement.executeQuery()) {
                if (!row.next()) { return status("NOT_FOUND"); }
                if (!"ACTIVE".equals(row.getString("status"))) {
                    return Map.of("status", "DENIED", "reason", "CLASS_DISABLED");
                }
                classId = row.getLong("class_id");
            }
        }
        long actorId = ((Number) actor.get("userId")).longValue();
        // Read current role, account/class status, and policy within the write itself.
        // The composite key plus ON CONFLICT also protects concurrent join requests.
        try (var statement = connection.prepareStatement("""
                INSERT INTO class_members(class_id,user_id,class_role,status,joined_at)
                SELECT c.class_id,u.user_id,'MEMBER',
                       CASE WHEN c.join_policy='OPEN' THEN 'ACTIVE' ELSE 'PENDING' END,
                       CASE WHEN c.join_policy='OPEN' THEN CURRENT_TIMESTAMP ELSE NULL END
                FROM classes c CROSS JOIN users u
                WHERE c.class_id=? AND c.status='ACTIVE'
                  AND u.user_id=? AND u.system_role='STUDENT' AND u.status='ACTIVE'
                ON CONFLICT (class_id,user_id) DO NOTHING
                RETURNING status
                """)) {
            statement.setLong(1, classId);
            statement.setLong(2, actorId);
            try (var row = statement.executeQuery()) {
                if (row.next()) {
                    return Map.of("status", "OK", "classId", classId, "membershipStatus", row.getString("status"));
                }
            }
        }
        // Never reactivate, replace a role, or change timestamps of an existing membership.
        try (var statement = connection.prepareStatement("""
                SELECT cm.status FROM class_members cm
                JOIN classes c ON c.class_id=cm.class_id
                JOIN users u ON u.user_id=cm.user_id
                WHERE cm.class_id=? AND cm.user_id=? AND c.status='ACTIVE'
                  AND u.status='ACTIVE' AND u.system_role='STUDENT'
                """)) {
            statement.setLong(1, classId);
            statement.setLong(2, actorId);
            try (var row = statement.executeQuery()) {
                return row.next() ? Map.of("status", "CONFLICT", "classId", classId,
                        "membershipStatus", row.getString("status")) : status("DENIED");
            }
        }
    }

    public Map<String, Object> selectClass(String token, long classId) throws SQLException {
        var result = listMyClasses(token);
        if (!"OK".equals(result.get("status")) || classId <= 0) { return status("DENIED"); }
        for (Object value : (List<?>) result.get("classes")) {
            var item = (Map<?, ?>) value;
            if (((Number) item.get("classId")).longValue() == classId) {
                return Map.of("status", "OK", "classId", classId, "class", item);
            }
        }
        return status("DENIED");
    }

    public Map<String, Object> listPending(String token, long classId) throws SQLException {
        return listMemberships(token, classId, "PENDING");
    }

    public Map<String, Object> listMembers(String token, long classId) throws SQLException {
        return listMemberships(token, classId, "ACTIVE");
    }

    private Map<String, Object> listMemberships(String token, long classId, String membershipStatus) throws SQLException {
        var actor = auth.current(token);
        if (!"OK".equals(actor.get("status"))) { return status("DENIED"); }
        if (classId <= 0) { return status("INVALID"); }
        if (!"OK".equals(permissions.check(token, "APPROVE_MEMBER", classId).get("status"))) { return status("DENIED"); }
        try (var statement = connection.prepareStatement("""
                SELECT cm.user_id,u.full_name,u.email,u.status AS account_status,cm.class_role,cm.status,
                       cm.requested_at,cm.joined_at
                FROM class_members cm JOIN users u ON u.user_id=cm.user_id
                WHERE cm.class_id=? AND cm.status=? AND
                """ + APPROVAL_GUARD + " ORDER BY cm.user_id")) {
            statement.setLong(1, classId);
            statement.setString(2, membershipStatus);
            statement.setLong(3, ((Number) actor.get("userId")).longValue());
            statement.setLong(4, classId);
            try (var rows = statement.executeQuery()) {
                List<Map<String, Object>> members = new ArrayList<>();
                List<Long> ids = new ArrayList<>();
                while (rows.next()) {
                    long id = rows.getLong("user_id");
                    ids.add(id);
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("userId", id);
                    item.put("fullName", rows.getString("full_name"));
                    item.put("email", rows.getString("email"));
                    item.put("accountStatus", rows.getString("account_status"));
                    item.put("classRole", rows.getString("class_role"));
                    item.put("membershipStatus", rows.getString("status"));
                    item.put("requestedAt", rows.getTimestamp("requested_at").toInstant().toString());
                    var joined = rows.getTimestamp("joined_at");
                    item.put("joinedAt", joined == null ? null : joined.toInstant().toString());
                    members.add(Collections.unmodifiableMap(item));
                }
                return Map.of("status", "OK", "userIds", List.copyOf(ids), "members", List.copyOf(members));
            }
        }
    }

    public Map<String, Object> approveMember(String token, long classId, long userId) throws SQLException {
        var actor = auth.current(token);
        if (!"OK".equals(actor.get("status"))) { return status("DENIED"); }
        if (classId <= 0 || userId <= 0) { return status("INVALID"); }
        if (!"OK".equals(permissions.check(token, "APPROVE_MEMBER", classId).get("status"))) { return status("DENIED"); }
        // PENDING is part of the UPDATE condition: repeated/concurrent approval cannot overwrite joined_at.
        try (var statement = connection.prepareStatement("""
                UPDATE class_members cm SET status='ACTIVE',joined_at=CURRENT_TIMESTAMP
                WHERE cm.class_id=? AND cm.user_id=? AND cm.status='PENDING'
                  AND EXISTS (SELECT 1 FROM users target WHERE target.user_id=cm.user_id
                              AND target.system_role='STUDENT' AND target.status='ACTIVE') AND
                """ + APPROVAL_GUARD + " RETURNING cm.joined_at")) {
            statement.setLong(1, classId);
            statement.setLong(2, userId);
            statement.setLong(3, ((Number) actor.get("userId")).longValue());
            statement.setLong(4, classId);
            try (var row = statement.executeQuery()) {
                if (row.next()) {
                    return Map.of("status", "OK", "classId", classId, "userId", userId,
                            "membershipStatus", "ACTIVE", "joinedAt", row.getTimestamp(1).toInstant().toString());
                }
            }
        }
        if (!"OK".equals(permissions.check(token, "APPROVE_MEMBER", classId).get("status"))) { return status("DENIED"); }
        try (var statement = connection.prepareStatement("""
                SELECT cm.status,u.status AS account_status,u.system_role
                FROM class_members cm JOIN users u ON u.user_id=cm.user_id
                WHERE cm.class_id=? AND cm.user_id=?
                """)) {
            statement.setLong(1, classId);
            statement.setLong(2, userId);
            try (var row = statement.executeQuery()) {
                if (!row.next()) { return status("NOT_FOUND"); }
                if (!"ACTIVE".equals(row.getString("account_status")) || !"STUDENT".equals(row.getString("system_role"))) {
                    return Map.of("status", "DENIED", "reason", "TARGET_INACTIVE");
                }
                return "PENDING".equals(row.getString("status")) ? status("DENIED")
                        : Map.of("status", "CONFLICT", "reason", "NOT_PENDING");
            }
        }
    }

    public Map<String, Object> promoteCoOwner(String token, long classId, long userId) throws SQLException {
        return changeClassRole(token, classId, userId, "MEMBER", "CO_OWNER");
    }

    public Map<String, Object> revokeCoOwner(String token, long classId, long userId) throws SQLException {
        return changeClassRole(token, classId, userId, "CO_OWNER", "MEMBER");
    }

    private Map<String, Object> changeClassRole(String token, long classId, long userId,
                                               String previousRole, String desiredRole) throws SQLException {
        var actor = auth.current(token);
        if (!"OK".equals(actor.get("status"))) { return status("DENIED"); }
        if (classId <= 0 || userId <= 0) { return status("INVALID"); }
        if (!"OK".equals(permissions.check(token, "PROMOTE_CO_OWNER", classId).get("status"))) { return status("DENIED"); }
        // The write rechecks the actual Owner and eligible target, not menu visibility or cached roles.
        try (var statement = connection.prepareStatement("""
                UPDATE class_members cm SET class_role=?
                FROM users target,classes c,users actor
                WHERE cm.class_id=? AND cm.user_id=? AND cm.class_role=? AND cm.status='ACTIVE'
                  AND target.user_id=cm.user_id AND target.system_role='STUDENT' AND target.status='ACTIVE'
                  AND c.class_id=cm.class_id AND c.status='ACTIVE' AND c.owner_id=actor.user_id
                  AND actor.user_id=? AND actor.system_role='TEACHER' AND actor.status='ACTIVE'
                RETURNING cm.class_role
                """)) {
            statement.setString(1, desiredRole);
            statement.setLong(2, classId);
            statement.setLong(3, userId);
            statement.setString(4, previousRole);
            statement.setLong(5, ((Number) actor.get("userId")).longValue());
            try (var row = statement.executeQuery()) {
                if (row.next()) {
                    return Map.of("status", "OK", "classId", classId, "userId", userId, "classRole", row.getString(1));
                }
            }
        }
        if (!"OK".equals(permissions.check(token, "PROMOTE_CO_OWNER", classId).get("status"))) { return status("DENIED"); }
        try (var statement = connection.prepareStatement("""
                SELECT cm.class_role,cm.status,u.system_role,u.status AS account_status
                FROM class_members cm JOIN users u ON u.user_id=cm.user_id
                WHERE cm.class_id=? AND cm.user_id=?
                """)) {
            statement.setLong(1, classId);
            statement.setLong(2, userId);
            try (var row = statement.executeQuery()) {
                if (!row.next() || !"ACTIVE".equals(row.getString("status"))
                        || !"ACTIVE".equals(row.getString("account_status"))
                        || !"STUDENT".equals(row.getString("system_role"))) {
                    return Map.of("status", "INVALID", "reason", "TARGET_NOT_ACTIVE_MEMBER");
                }
                return desiredRole.equals(row.getString("class_role"))
                        ? Map.of("status", "CONFLICT", "classRole", desiredRole) : status("DENIED");
            }
        }
    }

    private static Map<String, Object> status(String value) { return Map.of("status", value); }
}
