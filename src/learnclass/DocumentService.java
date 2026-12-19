package learnclass;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Demo URL documents: scoped sharing, with unlinking kept separate from document deletion. */
public final class DocumentService {
    private static final String MANAGER = """
            (u.system_role='TEACHER' AND c.owner_id=u.user_id OR u.system_role='STUDENT'
             AND EXISTS(SELECT 1 FROM class_members m WHERE m.class_id=c.class_id AND m.user_id=u.user_id
                        AND m.status='ACTIVE' AND m.class_role='CO_OWNER'))
            """;
    private static final String HAS_MANAGED_CLASS = "EXISTS(SELECT 1 FROM classes c WHERE c.status='ACTIVE' AND "+MANAGER+")";
    private final Connection connection;
    private final AuthService auth;
    public DocumentService(Connection connection,AuthService auth) {
        this.connection=Objects.requireNonNull(connection);this.auth=Objects.requireNonNull(auth);
    }

    /** Global creation needs at least one active class that the actor manages. */
    public Map<String,Object> checkCreateDocument(String token) throws SQLException {
        var actor=auth.current(token);
        if (!ok(actor)) { return decision("DENIED","SESSION_INVALID"); }
        try (var statement=connection.prepareStatement("SELECT u.user_id FROM users u WHERE u.user_id=? AND u.status='ACTIVE' AND "+HAS_MANAGED_CLASS)) {
            statement.setLong(1,((Number)actor.get("userId")).longValue());
            try (var row=statement.executeQuery()) {
                return row.next() ? Map.of("status","OK","actorId",row.getLong(1)) : decision("DENIED","DOCUMENT_MANAGER_REQUIRED");
            }
        }
    }

    public Map<String,Object> checkManageClass(String token,long classId) throws SQLException {
        var actor=auth.current(token);
        if (!ok(actor)) { return decision("DENIED","SESSION_INVALID"); }
        if (classId<=0) { return decision("INVALID","INVALID_ID"); }
        try (var statement=connection.prepareStatement("""
                SELECT c.status AS class_status,
                """+MANAGER+"""
                AS can_manage FROM classes c JOIN users u ON u.user_id=? AND u.status='ACTIVE' WHERE c.class_id=?
                """)) {
            statement.setLong(1,((Number)actor.get("userId")).longValue());statement.setLong(2,classId);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return decision("NOT_FOUND","CLASS_NOT_FOUND"); }
                if (!row.getBoolean("can_manage")) { return decision("DENIED","NOT_CLASS_MANAGER"); }
                if (!"ACTIVE".equals(row.getString("class_status"))) { return decision("DENIED","CLASS_DISABLED"); }
                return Map.of("status","OK","actorId",actor.get("userId"));
            }
        }
    }

    public Map<String,Object> createDocument(String token,String title,String fileUrl) throws SQLException {
        return transaction(() -> {
            var actor=checkCreateDocument(token);if (!ok(actor)) { return actor; }
            if (title==null || title.isBlank() || title.strip().length()>200 || fileUrl==null || fileUrl.isBlank()) {
                return decision("INVALID","INVALID_DOCUMENT");
            }
            try (var statement=connection.prepareStatement("""
                    INSERT INTO documents(created_by,title,file_url)
                    SELECT u.user_id,?,? FROM users u WHERE u.user_id=? AND u.status='ACTIVE' AND
                    """+HAS_MANAGED_CLASS+" RETURNING document_id")) {
                statement.setString(1,title.strip());statement.setString(2,fileUrl.strip());statement.setLong(3,((Number)actor.get("actorId")).longValue());
                try (var row=statement.executeQuery()) {
                    return row.next() ? Map.of("status","OK","documentId",row.getLong(1)) : decision("DENIED","DOCUMENT_MANAGER_REQUIRED");
                }
            }
        });
    }

    public Map<String,Object> listMyDocuments(String token) throws SQLException {
        var actor=checkCreateDocument(token);if (!ok(actor)) { return actor; }
        try (var statement=connection.prepareStatement("""
                SELECT d.* FROM documents d JOIN users u ON u.user_id=d.created_by
                WHERE d.created_by=? AND u.status='ACTIVE' AND
                """+HAS_MANAGED_CLASS+" ORDER BY d.document_id")) {
            statement.setLong(1,((Number)actor.get("actorId")).longValue());
            try (var rows=statement.executeQuery()) {
                List<Map<String,Object>> items=new ArrayList<>();List<Long> ids=new ArrayList<>();
                while (rows.next()) { items.add(documentRow(rows,false));ids.add(rows.getLong("document_id")); }
                return Map.of("status","OK","documentIds",List.copyOf(ids),"documents",List.copyOf(items));
            }
        }
    }

    public Map<String,Object> shareDocument(String token,long classId,long documentId) throws SQLException {
        return transaction(() -> {
            var actor=lockManager(token,classId);if (!ok(actor)) { return actor; }
            if (documentId<=0) { return decision("INVALID","INVALID_ID"); }
            try (var statement=connection.prepareStatement("SELECT document_id FROM documents WHERE document_id=? FOR SHARE")) {
                statement.setLong(1,documentId);
                try (var row=statement.executeQuery()) { if (!row.next()) { return decision("NOT_FOUND","DOCUMENT_NOT_FOUND"); } }
            }
            // A guessed ID must not make someone else's private URL visible in a managed class.
            try (var statement=connection.prepareStatement("""
                    INSERT INTO class_documents(class_id,document_id)
                    SELECT ?,d.document_id FROM documents d WHERE d.document_id=? AND
                      (d.created_by=? OR EXISTS(
                        SELECT 1 FROM class_documents src JOIN classes c ON c.class_id=src.class_id
                        JOIN users u ON u.user_id=? AND u.status='ACTIVE'
                        WHERE src.document_id=d.document_id AND c.status='ACTIVE' AND
                          (u.system_role='TEACHER' AND c.owner_id=u.user_id OR u.system_role='STUDENT' AND
                           EXISTS(SELECT 1 FROM class_members m WHERE m.class_id=c.class_id AND m.user_id=u.user_id AND m.status='ACTIVE'))))
                    ON CONFLICT (class_id,document_id) DO NOTHING RETURNING document_id
                    """)) {
                statement.setLong(1,classId);statement.setLong(2,documentId);
                long actorId=((Number)actor.get("actorId")).longValue();statement.setLong(3,actorId);statement.setLong(4,actorId);
                try (var row=statement.executeQuery()) {
                    if (row.next()) { return Map.of("status","OK","classId",classId,"documentId",documentId); }
                }
            }
            try (var statement=connection.prepareStatement("SELECT 1 FROM class_documents WHERE class_id=? AND document_id=?")) {
                statement.setLong(1,classId);statement.setLong(2,documentId);
                try (var row=statement.executeQuery()) {
                    return row.next() ? decision("CONFLICT","DOCUMENT_ALREADY_SHARED") : decision("DENIED","DOCUMENT_NOT_ACCESSIBLE");
                }
            }
        });
    }

    public Map<String,Object> unshareDocument(String token,long classId,long documentId) throws SQLException {
        return transaction(() -> {
            var actor=lockManager(token,classId);if (!ok(actor)) { return actor; }
            if (documentId<=0) { return decision("INVALID","INVALID_ID"); }
            try (var statement=connection.prepareStatement("DELETE FROM class_documents WHERE class_id=? AND document_id=? RETURNING document_id")) {
                statement.setLong(1,classId);statement.setLong(2,documentId);
                try (var row=statement.executeQuery()) {
                    return row.next() ? Map.of("status","OK","classId",classId,"documentId",documentId) : decision("NOT_FOUND","DOCUMENT_LINK_NOT_FOUND");
                }
            }
        });
    }

    public Map<String,Object> listClassDocuments(String token,long classId) throws SQLException {
        var actor=auth.current(token);if (!ok(actor)) { return decision("DENIED","SESSION_INVALID"); }
        if (classId<=0) { return decision("INVALID","INVALID_ID"); }
        // Read authorization and visible links together in one statement snapshot.
        try (var statement=connection.prepareStatement("""
                SELECT c.status AS class_status,
                       (u.system_role='TEACHER' AND c.owner_id=u.user_id OR u.system_role='STUDENT' AND cm.status='ACTIVE') AS can_read,
                       d.*,cd.shared_at FROM classes c JOIN users u ON u.user_id=? AND u.status='ACTIVE'
                LEFT JOIN class_members cm ON cm.class_id=c.class_id AND cm.user_id=u.user_id
                LEFT JOIN class_documents cd ON cd.class_id=c.class_id LEFT JOIN documents d ON d.document_id=cd.document_id
                WHERE c.class_id=? ORDER BY d.document_id
                """)) {
            statement.setLong(1,((Number)actor.get("userId")).longValue());statement.setLong(2,classId);
            try (var rows=statement.executeQuery()) {
                if (!rows.next()) { return decision("NOT_FOUND","CLASS_NOT_FOUND"); }
                if (!rows.getBoolean("can_read")) { return decision("DENIED","NOT_CLASS_READER"); }
                if (!"ACTIVE".equals(rows.getString("class_status"))) { return decision("DENIED","CLASS_DISABLED"); }
                List<Map<String,Object>> items=new ArrayList<>();List<Long> ids=new ArrayList<>();
                do {
                    long documentId=rows.getLong("document_id");if (rows.wasNull()) { continue; }
                    items.add(documentRow(rows,true));ids.add(documentId);
                } while (rows.next());
                return Map.of("status","OK","classId",classId,"documentIds",List.copyOf(ids),"documents",List.copyOf(items));
            }
        }
    }

    private Map<String,Object> lockManager(String token,long classId) throws SQLException {
        var actor=checkManageClass(token,classId);if (!ok(actor)) { return actor; }
        boolean student;
        try (var statement=connection.prepareStatement("""
                SELECT u.system_role FROM classes c JOIN users u ON u.user_id=? AND u.status='ACTIVE'
                WHERE c.class_id=? AND c.status='ACTIVE' AND
                """+MANAGER+" FOR SHARE OF c,u")) {
            statement.setLong(1,((Number)actor.get("actorId")).longValue());statement.setLong(2,classId);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return decision("DENIED","ACCESS_CHANGED"); }student="STUDENT".equals(row.getString(1));
            }
        }
        if (student) {
            try (var statement=connection.prepareStatement("""
                    SELECT 1 FROM class_members WHERE class_id=? AND user_id=? AND status='ACTIVE' AND class_role='CO_OWNER' FOR SHARE
                    """)) {
                statement.setLong(1,classId);statement.setLong(2,((Number)actor.get("actorId")).longValue());
                try (var row=statement.executeQuery()) { if (!row.next()) { return decision("DENIED","NOT_CLASS_MANAGER"); } }
            }
        }
        return actor;
    }

    private static Map<String,Object> documentRow(java.sql.ResultSet row,boolean shared) throws SQLException {
        Map<String,Object> item=new LinkedHashMap<>();item.put("documentId",row.getLong("document_id"));
        item.put("title",row.getString("title"));item.put("fileUrl",row.getString("file_url"));item.put("createdBy",row.getLong("created_by"));
        item.put("createdAt",row.getObject("created_at",OffsetDateTime.class).toString());
        if (shared) { item.put("sharedAt",row.getObject("shared_at",OffsetDateTime.class).toString()); }
        return Collections.unmodifiableMap(item);
    }

    @FunctionalInterface private interface Work { Map<String,Object> run() throws SQLException; }
    private Map<String,Object> transaction(Work work) throws SQLException {
        boolean own=connection.getAutoCommit();if (own) { connection.setAutoCommit(false); }
        Savepoint point=null;boolean finished=false;
        try {
            point=connection.setSavepoint();var result=work.run();if (!ok(result)) { connection.rollback(point); }
            connection.releaseSavepoint(point);point=null;
            if (own) { if (ok(result)) { connection.commit(); } else { connection.rollback(); }finished=true; }
            return result;
        } catch (SQLException | RuntimeException error) {
            try {
                if (own) { connection.rollback();finished=true; }
                else if (point!=null) { connection.rollback(point);connection.releaseSavepoint(point); }
            } catch (SQLException rollbackError) { error.addSuppressed(rollbackError); }throw error;
        } finally { if (own && finished) { connection.setAutoCommit(true); } }
    }
    private static boolean ok(Map<String,Object> value) { return "OK".equals(value.get("status")); }
    private static Map<String,Object> decision(String status,String reason) { return Map.of("status",status,"reason",reason); }
}
