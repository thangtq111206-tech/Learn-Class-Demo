package learnclass;

import java.time.Instant;

/** Identity is obtained from a successful database login, never caller-supplied IDs. */
public record Session(String token, long userId, String systemRole, Instant createdAt) { }
