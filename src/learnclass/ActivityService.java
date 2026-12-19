package learnclass;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Types;
import java.sql.Savepoint;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.Collection;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;

/** Owner-only activity authoring and atomic publication with selected recipients. */
public final class ActivityService {
    private static final Set<String> FIELDS = Set.of("title", "description", "deadline", "maxScore");
    private static final BigDecimal MAX_SCORE = new BigDecimal("99999999.99");
    private static final String OWNER_GUARD = """
            EXISTS (SELECT 1 FROM classes c JOIN users owner ON owner.user_id=?
                    WHERE c.class_id=a.class_id AND c.owner_id=owner.user_id AND c.status='ACTIVE'
                      AND owner.system_role='TEACHER' AND owner.status='ACTIVE')
            """;
    private final Connection connection;
    private final AuthService auth;
    private final PermissionService permissions;

    public ActivityService(Connection connection, AuthService auth) {
        this.connection=Objects.requireNonNull(connection);
        this.auth=Objects.requireNonNull(auth);
        permissions=new PermissionService(connection,auth);
    }

    public Map<String,Object> createAssignment(String token,long classId,Map<String,Object> fields) throws SQLException {
        return createActivity(token,classId,fields,"ASSIGNMENT");
    }

    public Map<String,Object> createQuiz(String token,long classId,Map<String,Object> fields) throws SQLException {
        return createActivity(token,classId,fields,"QUIZ");
    }

    private Map<String,Object> createActivity(String token,long classId,Map<String,Object> fields,String type) throws SQLException {
        var actor=classContext(token,classId);
        if (!"OK".equals(actor.get("status"))) { return actor; }
        DraftValues values;
        try { values=validate(fields,false); } catch (IllegalArgumentException error) { return status("INVALID"); }
        try (var statement=connection.prepareStatement("""
                INSERT INTO activities(class_id,title,description,type,deadline,max_score,status)
                SELECT c.class_id,?,?,?,?,?,'DRAFT'
                FROM classes c JOIN users owner ON owner.user_id=c.owner_id
                WHERE c.class_id=? AND c.status='ACTIVE'
                  AND owner.user_id=? AND owner.system_role='TEACHER' AND owner.status='ACTIVE'
                RETURNING activity_id
                """)) {
            statement.setString(1,values.title());
            statement.setString(2,values.description());
            statement.setString(3,type);
            deadline(statement,4,values.deadline());
            statement.setBigDecimal(5,values.maxScore());
            statement.setLong(6,classId);
            statement.setLong(7,((Number)actor.get("actorId")).longValue());
            try (var row=statement.executeQuery()) {
                return row.next() ? Map.of("status","OK","activityId",row.getLong(1),"activityStatus","DRAFT") : decision("DENIED","ACCESS_CHANGED");
            }
        }
    }

    /** Read-only UI preflight; createAssignment still checks again before writing. */
    public Map<String,Object> checkCreateAssignment(String token,long classId) throws SQLException {
        var context=classContext(token,classId);
        return "OK".equals(context.get("status")) ? status("OK") : context;
    }

    /** Read-only UI preflight; update/delete retain their own checks and SQL guards. */
    public Map<String,Object> checkDraftChange(String token,long activityId) throws SQLException {
        var context=draftContext(token,activityId);
        return "OK".equals(context.get("status")) ? status("OK") : context;
    }

    public Map<String,Object> getActivity(String token,long activityId) throws SQLException {
        var context=context(token,activityId);
        if (!"OK".equals(context.get("status"))) { return context; }
        try (var statement=connection.prepareStatement("""
                SELECT a.activity_id,a.class_id,a.title,a.description,a.type,a.deadline,a.max_score,a.status
                FROM activities a WHERE a.activity_id=? AND a.type='ASSIGNMENT' AND
                """+OWNER_GUARD)) {
            statement.setLong(1,activityId);
            statement.setLong(2,((Number)context.get("actorId")).longValue());
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return decision("DENIED","ACCESS_CHANGED"); }
                Map<String,Object> result=new LinkedHashMap<>();
                result.put("status","OK");
                result.put("activityId",row.getLong("activity_id"));
                result.put("classId",row.getLong("class_id"));
                result.put("title",row.getString("title"));
                result.put("description",row.getString("description"));
                result.put("type",row.getString("type"));
                var due=row.getObject("deadline",OffsetDateTime.class);
                result.put("deadline",due==null ? null : due.toString());
                result.put("maxScore",row.getBigDecimal("max_score"));
                result.put("activityStatus",row.getString("status"));
                return Collections.unmodifiableMap(result);
            }
        }
    }

    public Map<String,Object> updateDraft(String token,long activityId,Map<String,Object> changes) throws SQLException {
        var context=draftContext(token,activityId);
        if (!"OK".equals(context.get("status"))) { return context; }
        DraftValues values;
        try { values=validate(changes,true); } catch (IllegalArgumentException error) { return status("INVALID"); }
        try (var statement=connection.prepareStatement("""
                UPDATE activities a SET title=CASE WHEN ? THEN ? ELSE a.title END,
                    description=CASE WHEN ? THEN ? ELSE a.description END,
                    deadline=CASE WHEN ? THEN ?::timestamptz ELSE a.deadline END,
                    max_score=CASE WHEN ? THEN ?::numeric ELSE a.max_score END
                WHERE a.activity_id=? AND a.type='ASSIGNMENT' AND a.status='DRAFT' AND
                """+OWNER_GUARD+" RETURNING a.activity_id")) {
            statement.setBoolean(1,changes.containsKey("title"));
            statement.setString(2,values.title());
            statement.setBoolean(3,changes.containsKey("description"));
            statement.setString(4,values.description());
            statement.setBoolean(5,changes.containsKey("deadline"));
            deadline(statement,6,values.deadline());
            statement.setBoolean(7,changes.containsKey("maxScore"));
            statement.setBigDecimal(8,values.maxScore());
            statement.setLong(9,activityId);
            statement.setLong(10,((Number)context.get("actorId")).longValue());
            try (var row=statement.executeQuery()) {
                if (row.next()) { return Map.of("status","OK","activityId",activityId); }
            }
        }
        return changedContext(token,activityId);
    }

    public Map<String,Object> deleteDraft(String token,long activityId) throws SQLException {
        var context=draftContext(token,activityId);
        if (!"OK".equals(context.get("status"))) { return context; }
        try (var statement=connection.prepareStatement("""
                DELETE FROM activities a WHERE a.activity_id=? AND a.type='ASSIGNMENT' AND a.status='DRAFT' AND
                """+OWNER_GUARD+" RETURNING a.activity_id")) {
            statement.setLong(1,activityId);
            statement.setLong(2,((Number)context.get("actorId")).longValue());
            try (var row=statement.executeQuery()) {
                if (row.next()) { return Map.of("status","OK","activityId",activityId); }
            }
        }
        return changedContext(token,activityId);
    }

    public Map<String,Object> listAssignableStudents(String token,long activityId) throws SQLException {
        var context=publicationContext(token,activityId);
        if (!"OK".equals(context.get("status"))) { return context; }
        if ("QUIZ".equals(context.get("type"))) {
            var valid=validateQuizForPublication(activityId);
            if (!"OK".equals(valid.get("status"))) { return valid; }
        }
        try (var statement=connection.prepareStatement("""
                SELECT u.user_id,u.full_name FROM activities a
                JOIN class_members cm ON cm.class_id=a.class_id
                JOIN users u ON u.user_id=cm.user_id
                WHERE a.activity_id=? AND a.type IN ('ASSIGNMENT','QUIZ') AND a.status='DRAFT'
                  AND u.system_role='STUDENT' AND u.status='ACTIVE' AND cm.status='ACTIVE' AND
                """+OWNER_GUARD+" ORDER BY u.user_id")) {
            statement.setLong(1,activityId);
            statement.setLong(2,((Number)context.get("actorId")).longValue());
            try (var rows=statement.executeQuery()) {
                List<Long> ids=new ArrayList<>();List<Map<String,Object>> students=new ArrayList<>();
                while (rows.next()) {
                    long id=rows.getLong(1);ids.add(id);
                    students.add(Map.of("userId",id,"fullName",rows.getString(2)));
                }
                return Map.of("status","OK","studentIds",List.copyOf(ids),"students",List.copyOf(students));
            }
        }
    }

    /** Assigning and publishing share one atomic operation; no detached DRAFT recipients are committed. */
    public Map<String,Object> assignActivity(String token,long activityId,Collection<?> studentIds) throws SQLException {
        return publishActivity(token,activityId,studentIds);
    }

    public Map<String,Object> publishActivity(String token,long activityId,Collection<?> studentIds) throws SQLException {
        boolean ownTransaction=connection.getAutoCommit();
        if (ownTransaction) { connection.setAutoCommit(false); }
        Savepoint point=null;
        boolean finished=false;
        try {
            point=connection.setSavepoint();
            var result=publishInTransaction(token,activityId,studentIds);
            if ("OK".equals(result.get("status"))) {
                connection.releaseSavepoint(point);point=null;
                if (ownTransaction) { connection.commit();finished=true; }
            } else {
                connection.rollback(point);connection.releaseSavepoint(point);point=null;
                if (ownTransaction) { connection.rollback();finished=true; }
            }
            return result;
        } catch (SQLException | RuntimeException error) {
            try {
                if (ownTransaction) { connection.rollback();finished=true; }
                else if (point!=null) { connection.rollback(point);connection.releaseSavepoint(point); }
            } catch (SQLException rollbackError) { error.addSuppressed(rollbackError); }
            throw error;
        } finally {
            // Never enable auto-commit after an unsuccessful rollback.
            if (ownTransaction && finished) { connection.setAutoCommit(true); }
        }
    }

    private Map<String,Object> publishInTransaction(String token,long activityId,Collection<?> studentIds) throws SQLException {
        var context=publicationContext(token,activityId);
        if (!"OK".equals(context.get("status"))) { return context; }
        if (studentIds==null || studentIds.isEmpty()) { return decision("INVALID","NO_RECIPIENTS"); }
        var unique=new LinkedHashSet<Long>();
        for (Object value:studentIds) {
            long id;
            try { id=Long.parseLong(String.valueOf(value).strip()); }
            catch (NumberFormatException error) { return decision("INVALID","INVALID_RECIPIENT"); }
            if (id<=0) { return decision("INVALID","INVALID_RECIPIENT"); }
            if (!unique.add(id)) { return decision("INVALID","DUPLICATE_RECIPIENT"); }
        }
        List<Long> ids=new ArrayList<>(unique);ids.sort(Long::compareTo);
        long actorId=((Number)context.get("actorId")).longValue();
        long classId;
        // Lock the Assignment and keep its Owner/class eligible until commit.
        try (var statement=connection.prepareStatement("""
                SELECT a.class_id,a.type,a.status FROM activities a
                JOIN classes c ON c.class_id=a.class_id JOIN users owner ON owner.user_id=c.owner_id
                WHERE a.activity_id=? AND owner.user_id=? AND c.status='ACTIVE'
                  AND owner.system_role='TEACHER' AND owner.status='ACTIVE'
                FOR UPDATE OF a FOR SHARE OF c,owner
                """)) {
            statement.setLong(1,activityId);statement.setLong(2,actorId);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return changedPublicationContext(token,activityId); }
                if (!List.of("ASSIGNMENT","QUIZ").contains(row.getString("type"))) { return decision("INVALID","INVALID_ACTIVITY_TYPE"); }
                if (!"DRAFT".equals(row.getString("status"))) { return notDraft(); }
                classId=row.getLong("class_id");
                if ("QUIZ".equals(row.getString("type"))) {
                    var valid=validateQuizForPublication(activityId);
                    if (!"OK".equals(valid.get("status"))) { return valid; }
                }
            }
        }
        try (var statement=connection.prepareStatement("""
                UPDATE activities a SET status='PUBLISHED'
                WHERE a.activity_id=? AND a.type IN ('ASSIGNMENT','QUIZ') AND a.status='DRAFT' AND
                """+OWNER_GUARD)) {
            statement.setLong(1,activityId);statement.setLong(2,actorId);
            if (statement.executeUpdate()!=1) { return changedPublicationContext(token,activityId); }
        }
        try (var eligible=connection.prepareStatement("""
                SELECT u.user_id FROM users u JOIN class_members cm ON cm.user_id=u.user_id
                WHERE cm.class_id=? AND u.user_id=? AND u.system_role='STUDENT'
                  AND u.status='ACTIVE' AND cm.status='ACTIVE'
                FOR SHARE OF u,cm
                """);
             var insert=connection.prepareStatement("""
                INSERT INTO activity_recipients(activity_id,student_id) VALUES (?,?)
                ON CONFLICT (activity_id,student_id) DO NOTHING RETURNING recipient_id
                """)) {
            for (long id:ids) {
                eligible.setLong(1,classId);eligible.setLong(2,id);
                try (var row=eligible.executeQuery()) {
                    if (!row.next()) {
                        return Map.of("status","INVALID","reason","RECIPIENT_NOT_ACTIVE_MEMBER","studentId",id,"classId",classId);
                    }
                }
                insert.setLong(1,activityId);insert.setLong(2,id);
                try (var row=insert.executeQuery()) {
                    if (!row.next()) { return Map.of("status","CONFLICT","reason","RECIPIENT_EXISTS","studentId",id); }
                }
            }
        }
        return Map.of("status","OK","activityId",activityId,"activityStatus","PUBLISHED","studentIds",List.copyOf(ids),"recipientCount",ids.size());
    }

    /** Read-only roster status. Deliberately contains no answers, grades or feedback. */
    public Map<String,Object> getSubmissionStatus(String token,long activityId) throws SQLException {
        var actor=auth.current(token);
        if (!"OK".equals(actor.get("status"))) { return decision("DENIED","SESSION_INVALID"); }
        if (!List.of("TEACHER","STUDENT").contains(String.valueOf(actor.get("systemRole")))) { return decision("DENIED","CLASS_MANAGER_REQUIRED"); }
        if (activityId<=0) { return decision("INVALID","INVALID_ID"); }
        // Authorization, roster and EXISTS checks share one PostgreSQL statement snapshot.
        try (var statement=connection.prepareStatement("""
                SELECT a.class_id,a.title,a.status AS activity_status,c.status AS class_status,
                       (viewer.system_role='TEACHER' AND c.owner_id=viewer.user_id
                         OR viewer.system_role='STUDENT' AND cm.status='ACTIVE' AND cm.class_role='CO_OWNER') AS can_view,
                       r.recipient_id,r.student_id,student.full_name,
                       EXISTS(SELECT 1 FROM submissions s WHERE s.recipient_id=r.recipient_id
                         AND s.status IN ('SUBMITTED','GRADED') AND s.submitted_at IS NOT NULL) AS has_submitted
                FROM activities a JOIN classes c USING(class_id)
                JOIN users viewer ON viewer.user_id=? AND viewer.status='ACTIVE'
                LEFT JOIN class_members cm ON cm.class_id=a.class_id AND cm.user_id=viewer.user_id
                LEFT JOIN activity_recipients r ON r.activity_id=a.activity_id
                LEFT JOIN users student ON student.user_id=r.student_id
                WHERE a.activity_id=? ORDER BY r.student_id
                """)) {
            statement.setLong(1,((Number)actor.get("userId")).longValue());statement.setLong(2,activityId);
            try (var rows=statement.executeQuery()) {
                if (!rows.next()) { return decision("NOT_FOUND","ACTIVITY_NOT_FOUND"); }
                if (!rows.getBoolean("can_view")) { return decision("DENIED","NOT_CLASS_MANAGER"); }
                if (!"ACTIVE".equals(rows.getString("class_status"))) { return decision("DENIED","CLASS_DISABLED"); }
                if (!List.of("PUBLISHED","CLOSED").contains(rows.getString("activity_status"))) { return decision("DENIED","ACTIVITY_NOT_READY"); }
                long classId=rows.getLong("class_id");String title=rows.getString("title"),state=rows.getString("activity_status");
                List<Long> submitted=new ArrayList<>(),missing=new ArrayList<>();List<Map<String,Object>> students=new ArrayList<>();
                do {
                    long recipientId=rows.getLong("recipient_id");if (rows.wasNull()) { continue; }
                    long studentId=rows.getLong("student_id");boolean hasSubmitted=rows.getBoolean("has_submitted");
                    (hasSubmitted ? submitted : missing).add(studentId);
                    students.add(Map.of("studentId",studentId,"fullName",rows.getString("full_name"),"recipientId",recipientId,
                            "submissionStatus",hasSubmitted ? "SUBMITTED" : "MISSING"));
                } while (rows.next());
                return Map.of("status","OK","activityId",activityId,"classId",classId,"title",title,"activityStatus",state,
                        "submittedStudentIds",List.copyOf(submitted),"missingStudentIds",List.copyOf(missing),"students",List.copyOf(students));
            }
        }
    }

    private Map<String,Object> changedContext(String token,long activityId) throws SQLException {
        var current=context(token,activityId);
        if (!"OK".equals(current.get("status"))) { return current; }
        return "DRAFT".equals(current.get("activityStatus")) ? decision("DENIED","ACCESS_CHANGED") : notDraft();
    }

    private Map<String,Object> context(String token,long activityId) throws SQLException {
        return activityContext(token,activityId,"ASSIGNMENT");
    }

    private Map<String,Object> publicationContext(String token,long activityId) throws SQLException {
        var context=activityContext(token,activityId,null);
        if (!"OK".equals(context.get("status"))) { return context; }
        return "DRAFT".equals(context.get("activityStatus")) ? context : notDraft();
    }

    private Map<String,Object> changedPublicationContext(String token,long activityId) throws SQLException {
        var context=publicationContext(token,activityId);
        return "OK".equals(context.get("status")) ? decision("DENIED","ACCESS_CHANGED") : context;
    }

    private Map<String,Object> validateQuizForPublication(long activityId) throws SQLException {
        try (var statement=connection.prepareStatement("""
                SELECT a.max_score,count(q.question_id) AS question_count,coalesce(sum(q.points),0) AS total,
                       count(q.question_id) FILTER(WHERE
                         (SELECT count(*) FROM quiz_options o WHERE o.question_id=q.question_id AND o.is_correct)<>1) AS invalid_questions
                FROM activities a LEFT JOIN quiz_questions q USING(activity_id)
                WHERE a.activity_id=? GROUP BY a.max_score
                """)) {
            statement.setLong(1,activityId);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return decision("NOT_FOUND","ACTIVITY_NOT_FOUND"); }
                if (row.getLong("question_count")==0) { return decision("INVALID","QUIZ_EMPTY"); }
                if (row.getLong("invalid_questions")!=0) { return decision("INVALID","QUIZ_ONE_CORRECT_REQUIRED"); }
                if (row.getBigDecimal("total").compareTo(row.getBigDecimal("max_score"))!=0) {
                    return Map.of("status","INVALID","reason","QUIZ_POINTS_MISMATCH","totalPoints",row.getBigDecimal("total"),"maxScore",row.getBigDecimal("max_score"));
                }
                return status("OK");
            }
        }
    }

    private Map<String,Object> activityContext(String token,long activityId,String expectedType) throws SQLException {
        var actor=auth.current(token);
        if (!"OK".equals(actor.get("status"))) { return decision("DENIED","SESSION_INVALID"); }
        if (!"TEACHER".equals(actor.get("systemRole"))) { return decision("DENIED","OWNER_REQUIRED"); }
        if (activityId<=0) { return decision("INVALID","INVALID_ID"); }
        try (var statement=connection.prepareStatement("SELECT class_id,type,status FROM activities WHERE activity_id=?")) {
            statement.setLong(1,activityId);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return decision("NOT_FOUND","ACTIVITY_NOT_FOUND"); }
                var access=classContext(token,row.getLong("class_id"));
                if (!"OK".equals(access.get("status"))) { return access; }
                if (expectedType!=null && !expectedType.equals(row.getString("type"))) { return Map.of("status","INVALID","reason","NOT_ASSIGNMENT"); }
                return Map.of("status","OK","actorId",access.get("actorId"),"activityStatus",row.getString("status"),"type",row.getString("type"));
            }
        }
    }

    private Map<String,Object> draftContext(String token,long activityId) throws SQLException {
        var context=context(token,activityId);
        if (!"OK".equals(context.get("status"))) { return context; }
        return "DRAFT".equals(context.get("activityStatus")) ? context : notDraft();
    }

    private Map<String,Object> classContext(String token,long classId) throws SQLException {
        var actor=auth.current(token);
        if (!"OK".equals(actor.get("status"))) { return decision("DENIED","SESSION_INVALID"); }
        if (!"TEACHER".equals(actor.get("systemRole"))) { return decision("DENIED","OWNER_REQUIRED"); }
        if (classId<=0) { return decision("INVALID","INVALID_ID"); }
        try (var statement=connection.prepareStatement("SELECT owner_id,status FROM classes WHERE class_id=?")) {
            statement.setLong(1,classId);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return decision("NOT_FOUND","CLASS_NOT_FOUND"); }
                if (!"ACTIVE".equals(row.getString("status"))) { return decision("DENIED","CLASS_DISABLED"); }
                if (row.getLong("owner_id")!=((Number)actor.get("userId")).longValue()) { return decision("DENIED","NOT_CLASS_OWNER"); }
            }
        }
        if (!"OK".equals(permissions.check(token,"CREATE_ACTIVITY",classId).get("status"))) { return decision("DENIED","ACCESS_CHANGED"); }
        return Map.of("status","OK","actorId",actor.get("userId"));
    }

    private record DraftValues(String title,String description,OffsetDateTime deadline,BigDecimal maxScore) { }

    private static DraftValues validate(Map<String,Object> fields,boolean partial) {
        if (fields==null || !FIELDS.containsAll(fields.keySet()) || (partial && fields.isEmpty())) { throw new IllegalArgumentException(); }
        String title=null,description=null;OffsetDateTime deadline=null;BigDecimal maxScore=null;
        if (!partial || fields.containsKey("title")) {
            if (!(fields.get("title") instanceof String text) || text.isBlank() || text.strip().length()>200) { throw new IllegalArgumentException(); }
            title=((String)fields.get("title")).strip();
        }
        if (fields.get("description")!=null) {
            if (!(fields.get("description") instanceof String)) { throw new IllegalArgumentException(); }
            description=(String)fields.get("description");
        }
        Object due=fields.get("deadline");
        if (due instanceof OffsetDateTime value) { deadline=value; }
        else if (due instanceof String text) {
            try { deadline=OffsetDateTime.parse(text); } catch (DateTimeParseException error) { throw new IllegalArgumentException(error); }
        } else if (due!=null) { throw new IllegalArgumentException(); }
        if (deadline!=null) { deadline=deadline.withOffsetSameInstant(ZoneOffset.UTC); }
        if (!partial || fields.containsKey("maxScore")) {
            Object raw=fields.get("maxScore");
            if (!(raw instanceof Number) && !(raw instanceof String)) { throw new IllegalArgumentException(); }
            try {
                maxScore=new BigDecimal(raw.toString());
                if (maxScore.signum()<=0 || maxScore.compareTo(MAX_SCORE)>0 || maxScore.stripTrailingZeros().scale()>2) {
                    throw new IllegalArgumentException();
                }
                maxScore=maxScore.setScale(2,RoundingMode.UNNECESSARY);
            }
            catch (ArithmeticException | NumberFormatException error) { throw new IllegalArgumentException(error); }
        }
        return new DraftValues(title,description,deadline,maxScore);
    }

    private static void deadline(java.sql.PreparedStatement statement,int index,OffsetDateTime value) throws SQLException {
        if (value==null) { statement.setNull(index,Types.TIMESTAMP_WITH_TIMEZONE); }
        else { statement.setObject(index,value); }
    }

    private static Map<String,Object> notDraft() { return Map.of("status","DENIED","reason","NOT_DRAFT"); }
    private static Map<String,Object> decision(String status,String reason) { return Map.of("status",status,"reason",reason); }
    private static Map<String,Object> status(String value) { return Map.of("status",value); }
}
