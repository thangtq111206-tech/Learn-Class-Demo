package learnclass;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/** Real database authentication; sessions live only in this application process. */
public final class AuthService implements AutoCloseable {
    private final Connection connection;
    private final Clock clock;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private static final Duration SESSION_LIFETIME = Duration.ofHours(8);

    public AuthService(Connection connection) { this(connection, Clock.systemUTC()); }
    public AuthService(Connection connection, Clock clock) {
        this.connection = Objects.requireNonNull(connection);
        this.clock = Objects.requireNonNull(clock);
    }

    public Map<String, Object> login(String email, String password) throws SQLException {
        if (email == null || email.isBlank() || password == null || password.isEmpty()) { return denied(); }
        try (var statement = connection.prepareStatement(
                "SELECT user_id, system_role, status, password_hash FROM users WHERE email = ?")) {
            statement.setString(1, email.strip().toLowerCase(Locale.ROOT));
            try (var row = statement.executeQuery()) {
                if (!row.next() || !"ACTIVE".equals(row.getString("status"))
                        || !PasswordHash.verify(password, row.getString("password_hash"))) { return denied(); }
                byte[] bytes = new byte[32];
                random.nextBytes(bytes);
                String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
                Session session = new Session(token, row.getLong("user_id"), row.getString("system_role"), clock.instant());
                sessions.put(token, session);
                return response(session);
            }
        }
    }

    public Map<String, Object> current(String token) throws SQLException {
        Session session = token == null ? null : sessions.get(token);
        if (session == null) { return denied(); }
        if (!clock.instant().isBefore(session.createdAt().plus(SESSION_LIFETIME))) {
            sessions.remove(token);
            return denied();
        }
        try (var statement = connection.prepareStatement("SELECT system_role, status FROM users WHERE user_id = ?")) {
            statement.setLong(1, session.userId());
            try (var row = statement.executeQuery()) {
                if (!row.next() || !"ACTIVE".equals(row.getString("status"))) {
                    sessions.remove(token);
                    return denied();
                }
                Session refreshed = new Session(token, session.userId(), row.getString("system_role"), session.createdAt());
                sessions.put(token, refreshed);
                return response(refreshed);
            }
        }
    }

    public Map<String, Object> logout(String token) {
        return token != null && sessions.remove(token) != null ? Map.of("status", "OK") : denied();
    }

    private static Map<String, Object> denied() { return Map.of("status", "DENIED"); }
    private static Map<String, Object> response(Session session) {
        return Map.of("status", "OK", "userId", session.userId(), "systemRole", session.systemRole(),
                "sessionToken", session.token());
    }
    /** Connection lifetime remains the responsibility of its owner. */
    @Override public void close() { sessions.clear(); }
}
