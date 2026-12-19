package learnclass;

import java.sql.Connection;
import java.sql.Savepoint;
import java.sql.SQLException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Student Assignment attempts and Owner-only grading. */
public final class SubmissionService {
    private final Connection connection;
    private final AuthService auth;
    private final Clock clock;

    public SubmissionService(Connection connection,AuthService auth) { this(connection,auth,Clock.systemUTC()); }
    public SubmissionService(Connection connection,AuthService auth,Clock clock) {
        this.connection=Objects.requireNonNull(connection);
        this.auth=Objects.requireNonNull(auth);
        this.clock=Objects.requireNonNull(clock);
    }

    public Map<String,Object> listAssignedAssignments(String token) throws SQLException {
        var actor=auth.current(token);
        if (!"OK".equals(actor.get("status"))) { return decision("DENIED","SESSION_INVALID"); }
        if (!"STUDENT".equals(actor.get("systemRole"))) { return decision("DENIED","STUDENT_REQUIRED"); }
        try (var statement=connection.prepareStatement("""
                SELECT r.recipient_id,a.activity_id,a.class_id,a.title,a.status,a.deadline
                FROM activity_recipients r JOIN activities a ON a.activity_id=r.activity_id
                JOIN classes c ON c.class_id=a.class_id JOIN users u ON u.user_id=r.student_id
                JOIN class_members cm ON cm.class_id=a.class_id AND cm.user_id=r.student_id
                WHERE r.student_id=? AND u.system_role='STUDENT' AND u.status='ACTIVE'
                  AND c.status='ACTIVE' AND cm.status='ACTIVE' AND a.type='ASSIGNMENT'
                  AND a.status IN ('PUBLISHED','CLOSED') ORDER BY r.recipient_id
                """)) {
            statement.setLong(1,((Number)actor.get("userId")).longValue());
            try (var rows=statement.executeQuery()) {
                List<Map<String,Object>> assignments=new ArrayList<>();
                while (rows.next()) {
                    Map<String,Object> item=new LinkedHashMap<>();
                    item.put("recipientId",rows.getLong("recipient_id"));item.put("activityId",rows.getLong("activity_id"));
                    item.put("classId",rows.getLong("class_id"));item.put("title",rows.getString("title"));
                    item.put("activityStatus",rows.getString("status"));
                    var due=rows.getObject("deadline",OffsetDateTime.class);
                    item.put("deadline",due==null ? null : due.toString());
                    assignments.add(Collections.unmodifiableMap(item));
                }
                return Map.of("status","OK","assignments",List.copyOf(assignments));
            }
        }
    }

    public Map<String,Object> checkSubmitAssignment(String token,long recipientId) throws SQLException {
        var context=context(token,recipientId);
        return "OK".equals(context.get("status")) ? Map.of("status","OK","activityId",context.get("activityId")) : context;
    }

    public Map<String,Object> submitAssignment(String token,long recipientId,String content,String fileUrl) throws SQLException {
        return inTransaction(() -> submitInTransaction(token,recipientId,content,fileUrl));
    }

    public Map<String,Object> checkSubmitQuiz(String token,long recipientId) throws SQLException {
        var context=context(token,recipientId,"QUIZ");
        return "OK".equals(context.get("status")) ? Map.of("status","OK","activityId",context.get("activityId")) : context;
    }

    /** Score comes exclusively from stored question points and option correctness. */
    public Map<String,Object> submitQuiz(String token,long recipientId,Map<?,?> answers) throws SQLException {
        return inTransaction(() -> submitQuizInTransaction(token,recipientId,answers));
    }

    private record QuizOption(long questionId,boolean correct) { }

    private Map<String,Object> submitQuizInTransaction(String token,long recipientId,Map<?,?> answers) throws SQLException {
        var context=context(token,recipientId,"QUIZ");
        if (!"OK".equals(context.get("status"))) { return context; }
        if (answers==null) { return decision("INVALID","INVALID_ANSWERS"); }
        Map<Long,Long> selected=new LinkedHashMap<>();
        try {
            for (var answer:answers.entrySet()) {
                long questionId=Long.parseLong(String.valueOf(answer.getKey())),optionId=Long.parseLong(String.valueOf(answer.getValue()));
                if (questionId<=0 || optionId<=0) { return decision("INVALID","INVALID_ANSWER_ID"); }
                if (selected.putIfAbsent(questionId,optionId)!=null) { return decision("INVALID","DUPLICATE_QUESTION"); }
            }
        } catch (NumberFormatException error) { return decision("INVALID","INVALID_ANSWER_ID"); }
        long actorId=((Number)context.get("actorId")).longValue(),activityId=((Number)context.get("activityId")).longValue();
        OffsetDateTime due;BigDecimal maximum;
        try (var statement=connection.prepareStatement("""
                SELECT a.deadline,a.max_score FROM activities a JOIN classes c USING(class_id)
                JOIN users u ON u.user_id=? JOIN class_members cm ON cm.class_id=c.class_id AND cm.user_id=u.user_id
                WHERE a.activity_id=? AND a.type='QUIZ' AND a.status='PUBLISHED' AND c.status='ACTIVE'
                  AND u.system_role='STUDENT' AND u.status='ACTIVE' AND cm.status='ACTIVE'
                FOR SHARE OF a,c,u,cm
                """)) {
            statement.setLong(1,actorId);statement.setLong(2,activityId);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return changedQuizContext(token,recipientId); }
                due=row.getObject(1,OffsetDateTime.class);maximum=row.getBigDecimal(2);
            }
        }
        Map<Long,BigDecimal> points=new LinkedHashMap<>();Map<Long,QuizOption> options=new LinkedHashMap<>();
        try (var statement=connection.prepareStatement("SELECT question_id,points FROM quiz_questions WHERE activity_id=? ORDER BY question_id FOR SHARE")) {
            statement.setLong(1,activityId);
            try (var rows=statement.executeQuery()) { while (rows.next()) { points.put(rows.getLong(1),rows.getBigDecimal(2)); } }
        }
        try (var statement=connection.prepareStatement("""
                SELECT o.option_id,o.question_id,o.is_correct FROM quiz_options o JOIN quiz_questions q USING(question_id)
                WHERE q.activity_id=? ORDER BY o.option_id FOR SHARE OF o
                """)) {
            statement.setLong(1,activityId);
            try (var rows=statement.executeQuery()) { while (rows.next()) { options.put(rows.getLong(1),new QuizOption(rows.getLong(2),rows.getBoolean(3))); } }
        }
        var total=points.values().stream().reduce(BigDecimal.ZERO,BigDecimal::add);
        if (points.isEmpty() || total.compareTo(maximum)!=0
                || points.keySet().stream().anyMatch(q -> options.values().stream().filter(o -> o.questionId()==q && o.correct()).count()!=1)) {
            return decision("INVALID","QUIZ_INVALID_STRUCTURE");
        }
        try (var statement=connection.prepareStatement("""
                SELECT recipient_id FROM activity_recipients WHERE recipient_id=? AND activity_id=? AND student_id=? FOR UPDATE
                """)) {
            statement.setLong(1,recipientId);statement.setLong(2,activityId);statement.setLong(3,actorId);
            try (var row=statement.executeQuery()) { if (!row.next()) { return changedQuizContext(token,recipientId); } }
        }
        int attempt;
        try (var statement=connection.prepareStatement("SELECT coalesce(max(attempt_number),0)+1 FROM submissions WHERE recipient_id=?")) {
            statement.setLong(1,recipientId);try (var row=statement.executeQuery()) { row.next();attempt=row.getInt(1); }
        }
        var submittedAt=OffsetDateTime.ofInstant(clock.instant(),ZoneOffset.UTC);long submissionId;
        try (var statement=connection.prepareStatement("""
                INSERT INTO submissions(recipient_id,attempt_number,started_at,status) VALUES(?,?,?,'IN_PROGRESS') RETURNING submission_id
                """)) {
            statement.setLong(1,recipientId);statement.setInt(2,attempt);statement.setObject(3,submittedAt);
            try (var row=statement.executeQuery()) { row.next();submissionId=row.getLong(1); }
        }
        BigDecimal score=BigDecimal.ZERO.setScale(2);
        try (var insert=connection.prepareStatement("INSERT INTO quiz_answers(submission_id,question_id,option_id) VALUES(?,?,?)")) {
            for (var answer:selected.entrySet()) {
                long questionId=answer.getKey(),optionId=answer.getValue();
                if (!points.containsKey(questionId)) { return decision("INVALID","QUESTION_NOT_IN_QUIZ"); }
                QuizOption option=options.get(optionId);
                if (option==null || option.questionId()!=questionId) { return decision("INVALID","OPTION_NOT_IN_QUESTION"); }
                insert.setLong(1,submissionId);insert.setLong(2,questionId);insert.setLong(3,optionId);insert.executeUpdate();
                if (option.correct()) { score=score.add(points.get(questionId)); }
            }
        }
        try (var statement=connection.prepareStatement("""
                UPDATE submissions SET submitted_at=?,score=?,status='GRADED'
                WHERE submission_id=? AND recipient_id=? AND status='IN_PROGRESS'
                """)) {
            statement.setObject(1,submittedAt);statement.setBigDecimal(2,score);statement.setLong(3,submissionId);statement.setLong(4,recipientId);
            if (statement.executeUpdate()!=1) { throw new SQLException("Quiz submission changed during grading","40001"); }
        }
        return Map.of("status","OK","submissionId",submissionId,"recipientId",recipientId,"attemptNumber",attempt,
                "submissionStatus","GRADED","score",score,"maxScore",maximum,"submittedAt",submittedAt.toString(),
                "isLate",due!=null && submittedAt.toInstant().isAfter(due.toInstant()));
    }

    private Map<String,Object> changedQuizContext(String token,long recipientId) throws SQLException {
        var context=context(token,recipientId,"QUIZ");
        return "OK".equals(context.get("status")) ? decision("DENIED","ACCESS_CHANGED") : context;
    }

    @FunctionalInterface
    private interface TransactionWork { Map<String,Object> run() throws SQLException; }

    private Map<String,Object> inTransaction(TransactionWork work) throws SQLException {
        boolean ownTransaction=connection.getAutoCommit();
        if (ownTransaction) { connection.setAutoCommit(false); }
        Savepoint point=null;boolean finished=false;
        try {
            point=connection.setSavepoint();
            var result=work.run();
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
        } finally { if (ownTransaction && finished) { connection.setAutoCommit(true); } }
    }

    private Map<String,Object> submitInTransaction(String token,long recipientId,String content,String fileUrl) throws SQLException {
        var context=context(token,recipientId);
        if (!"OK".equals(context.get("status"))) { return context; }
        content=content==null || content.isBlank() ? null : content;
        fileUrl=fileUrl==null || fileUrl.isBlank() ? null : fileUrl.strip();
        if (content==null && fileUrl==null) { return decision("INVALID","EMPTY_SUBMISSION"); }
        long actorId=((Number)context.get("actorId")).longValue();
        long activityId=((Number)context.get("activityId")).longValue();
        OffsetDateTime due;
        // Lock activity before recipient, also matching the cleanup lock order.
        try (var statement=connection.prepareStatement("""
                SELECT a.deadline FROM activities a JOIN classes c ON c.class_id=a.class_id
                JOIN users u ON u.user_id=?
                JOIN class_members cm ON cm.class_id=c.class_id AND cm.user_id=u.user_id
                WHERE a.activity_id=? AND a.type='ASSIGNMENT' AND a.status='PUBLISHED'
                  AND c.status='ACTIVE' AND u.system_role='STUDENT' AND u.status='ACTIVE' AND cm.status='ACTIVE'
                FOR SHARE OF a,c,u,cm
                """)) {
            statement.setLong(1,actorId);statement.setLong(2,activityId);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return changedContext(token,recipientId); }
                due=row.getObject(1,OffsetDateTime.class);
            }
        }
        try (var statement=connection.prepareStatement("""
                SELECT recipient_id FROM activity_recipients
                WHERE recipient_id=? AND activity_id=? AND student_id=? FOR UPDATE
                """)) {
            statement.setLong(1,recipientId);statement.setLong(2,activityId);statement.setLong(3,actorId);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return changedContext(token,recipientId); }
            }
        }
        int attempt;
        try (var statement=connection.prepareStatement("SELECT COALESCE(MAX(attempt_number),0)+1 FROM submissions WHERE recipient_id=?")) {
            statement.setLong(1,recipientId);
            try (var row=statement.executeQuery()) { row.next();attempt=row.getInt(1); }
        }
        var submittedAt=OffsetDateTime.ofInstant(clock.instant(),ZoneOffset.UTC);
        try (var statement=connection.prepareStatement("""
                INSERT INTO submissions(recipient_id,attempt_number,content,file_url,started_at,submitted_at,score,feedback,status)
                VALUES (?,?,?,?,?,?,NULL,NULL,'SUBMITTED') RETURNING submission_id
                """)) {
            statement.setLong(1,recipientId);statement.setInt(2,attempt);
            statement.setString(3,content);statement.setString(4,fileUrl);
            statement.setObject(5,submittedAt);statement.setObject(6,submittedAt);
            try (var row=statement.executeQuery()) {
                row.next();
                return Map.of("status","OK","submissionId",row.getLong(1),"recipientId",recipientId,
                        "attemptNumber",attempt,"submissionStatus","SUBMITTED","submittedAt",submittedAt.toString(),
                        "isLate",due!=null && submittedAt.toInstant().isAfter(due.toInstant()));
            }
        }
    }

    private Map<String,Object> changedContext(String token,long recipientId) throws SQLException {
        var context=context(token,recipientId);
        return "OK".equals(context.get("status")) ? decision("DENIED","ACCESS_CHANGED") : context;
    }

    private Map<String,Object> context(String token,long recipientId) throws SQLException {
        return context(token,recipientId,"ASSIGNMENT");
    }

    private Map<String,Object> context(String token,long recipientId,String type) throws SQLException {
        var actor=auth.current(token);
        if (!"OK".equals(actor.get("status"))) { return decision("DENIED","SESSION_INVALID"); }
        if (!"STUDENT".equals(actor.get("systemRole"))) { return decision("DENIED","STUDENT_REQUIRED"); }
        if (recipientId<=0) { return decision("INVALID","INVALID_RECIPIENT_ID"); }
        try (var statement=connection.prepareStatement("""
                SELECT r.student_id,a.activity_id,a.class_id,a.type,a.status AS activity_status,
                       c.status AS class_status,u.system_role,u.status AS account_status,cm.status AS member_status
                FROM activity_recipients r JOIN activities a ON a.activity_id=r.activity_id
                JOIN classes c ON c.class_id=a.class_id JOIN users u ON u.user_id=r.student_id
                LEFT JOIN class_members cm ON cm.class_id=a.class_id AND cm.user_id=r.student_id
                WHERE r.recipient_id=?
                """)) {
            statement.setLong(1,recipientId);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return decision("NOT_FOUND","RECIPIENT_NOT_FOUND"); }
                long actorId=((Number)actor.get("userId")).longValue();
                if (row.getLong("student_id")!=actorId) { return decision("DENIED","QUIZ".equals(type) ? "NOT_YOUR_QUIZ" : "NOT_YOUR_ASSIGNMENT"); }
                if (!"STUDENT".equals(row.getString("system_role")) || !"ACTIVE".equals(row.getString("account_status"))) { return decision("DENIED","ACCOUNT_INACTIVE"); }
                if (!"ACTIVE".equals(row.getString("class_status"))) { return decision("DENIED","CLASS_DISABLED"); }
                if (!"ACTIVE".equals(row.getString("member_status"))) { return decision("DENIED","MEMBERSHIP_INACTIVE"); }
                if (!type.equals(row.getString("type"))) { return decision("INVALID","QUIZ".equals(type) ? "NOT_QUIZ" : "NOT_ASSIGNMENT"); }
                if ("CLOSED".equals(row.getString("activity_status"))) { return decision("DENIED","ACTIVITY_CLOSED"); }
                if (!"PUBLISHED".equals(row.getString("activity_status"))) { return decision("DENIED","NOT_PUBLISHED"); }
                return Map.of("status","OK","actorId",actorId,"activityId",row.getLong("activity_id"),"classId",row.getLong("class_id"));
            }
        }
    }

    /** All submitted attempts of the signed-in Student, including ungraded attempts. */
    public Map<String,Object> getMyGrades(String token) throws SQLException {
        var actor=auth.current(token);
        if (!"OK".equals(actor.get("status"))) { return decision("DENIED","SESSION_INVALID"); }
        if (!"STUDENT".equals(actor.get("systemRole"))) { return decision("DENIED","STUDENT_REQUIRED"); }
        try (var statement=connection.prepareStatement("""
                SELECT s.*,r.student_id,u.full_name,a.activity_id,a.class_id,a.title,a.max_score,
                       a.type AS activity_type,a.deadline
                FROM submissions s JOIN activity_recipients r USING(recipient_id)
                JOIN activities a USING(activity_id) JOIN classes c USING(class_id)
                JOIN users u ON u.user_id=r.student_id
                JOIN class_members cm ON cm.class_id=a.class_id AND cm.user_id=r.student_id
                WHERE r.student_id=? AND u.system_role='STUDENT' AND u.status='ACTIVE'
                  AND c.status='ACTIVE' AND cm.status='ACTIVE' AND a.status IN ('PUBLISHED','CLOSED')
                  AND s.status IN ('SUBMITTED','GRADED') AND s.submitted_at IS NOT NULL
                ORDER BY a.class_id,a.activity_id,s.attempt_number,s.submission_id
                """)) {
            statement.setLong(1,((Number)actor.get("userId")).longValue());
            try (var rows=statement.executeQuery()) {
                List<Map<String,Object>> grades=new ArrayList<>();List<Long> ids=new ArrayList<>();
                while (rows.next()) { grades.add(personalRow(rows));ids.add(rows.getLong("submission_id")); }
                return Map.of("status","OK","grades",List.copyOf(grades),"submissionIds",List.copyOf(ids));
            }
        }
    }

    /** Personal detail never grants Co-owner access to another Student's submission. */
    public Map<String,Object> getSubmission(String token,long submissionId) throws SQLException {
        var actor=auth.current(token);
        if (!"OK".equals(actor.get("status"))) { return decision("DENIED","SESSION_INVALID"); }
        if (!"STUDENT".equals(actor.get("systemRole"))) { return decision("DENIED","STUDENT_REQUIRED"); }
        if (submissionId<=0) { return decision("INVALID","INVALID_SUBMISSION_ID"); }
        try (var statement=connection.prepareStatement("""
                SELECT s.*,r.student_id,u.full_name,u.status AS account_status,u.system_role,
                       a.activity_id,a.class_id,a.title,a.max_score,a.type AS activity_type,a.deadline,
                       a.status AS activity_status,c.status AS class_status,cm.status AS member_status
                FROM submissions s JOIN activity_recipients r USING(recipient_id)
                JOIN activities a USING(activity_id) JOIN classes c USING(class_id)
                JOIN users u ON u.user_id=r.student_id
                LEFT JOIN class_members cm ON cm.class_id=a.class_id AND cm.user_id=r.student_id
                WHERE s.submission_id=?
                """)) {
            statement.setLong(1,submissionId);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return decision("NOT_FOUND","SUBMISSION_NOT_FOUND"); }
                if (row.getLong("student_id")!=((Number)actor.get("userId")).longValue()) { return decision("DENIED","NOT_YOUR_SUBMISSION"); }
                if (!"ACTIVE".equals(row.getString("account_status")) || !"STUDENT".equals(row.getString("system_role"))) { return decision("DENIED","ACCOUNT_INACTIVE"); }
                if (!"ACTIVE".equals(row.getString("class_status"))) { return decision("DENIED","CLASS_DISABLED"); }
                if (!"ACTIVE".equals(row.getString("member_status"))) { return decision("DENIED","MEMBERSHIP_INACTIVE"); }
                if (!List.of("PUBLISHED","CLOSED").contains(row.getString("activity_status"))) { return decision("DENIED","ACTIVITY_NOT_READY"); }
                if (!List.of("SUBMITTED","GRADED").contains(row.getString("status")) || row.getObject("submitted_at")==null) {
                    return decision("DENIED","SUBMISSION_NOT_READY");
                }
                return Map.of("status","OK","submission",personalRow(row));
            }
        }
    }

    private static Map<String,Object> personalRow(java.sql.ResultSet row) throws SQLException {
        Map<String,Object> item=new LinkedHashMap<>(gradingRow(row));
        item.put("activity_type",row.getString("activity_type"));
        var due=row.getObject("deadline",OffsetDateTime.class);
        var submitted=row.getObject("submitted_at",OffsetDateTime.class);
        item.put("is_late",due!=null && submitted!=null && submitted.toInstant().isAfter(due.toInstant()));
        return Collections.unmodifiableMap(item);
    }

    /** UI preflight. The write repeats authorization inside its transaction. */
    public Map<String,Object> checkGradeSubmission(String token,long submissionId) throws SQLException {
        var context=gradingContext(token,submissionId);
        return "OK".equals(context.get("status"))
                ? Map.of("status","OK","maxScore",context.get("maxScore"),"submissionStatus",context.get("submissionStatus")) : context;
    }

    public Map<String,Object> listSubmissionsForGrading(String token,long activityId) throws SQLException {
        var context=ownerAssignment(token,activityId);
        if (!"OK".equals(context.get("status"))) { return context; }
        try (var statement=connection.prepareStatement("""
                SELECT s.*,r.student_id,u.full_name,a.activity_id,a.class_id,a.title,a.max_score
                FROM submissions s JOIN activity_recipients r USING(recipient_id)
                JOIN activities a USING(activity_id) JOIN classes c USING(class_id)
                JOIN users u ON u.user_id=r.student_id JOIN users owner ON owner.user_id=c.owner_id
                WHERE a.activity_id=? AND c.owner_id=? AND c.status='ACTIVE'
                  AND owner.system_role='TEACHER' AND owner.status='ACTIVE' AND a.type='ASSIGNMENT'
                  AND a.status IN ('PUBLISHED','CLOSED') AND s.status IN ('SUBMITTED','GRADED')
                  AND s.submitted_at IS NOT NULL ORDER BY r.student_id,s.attempt_number
                """)) {
            statement.setLong(1,activityId);statement.setLong(2,((Number)context.get("actorId")).longValue());
            try (var rows=statement.executeQuery()) {
                List<Map<String,Object>> items=new ArrayList<>();
                while (rows.next()) { items.add(gradingRow(rows)); }
                return Map.of("status","OK","submissions",List.copyOf(items));
            }
        }
    }

    public Map<String,Object> getSubmissionForGrading(String token,long submissionId) throws SQLException {
        var context=gradingContext(token,submissionId);
        if (!"OK".equals(context.get("status"))) { return context; }
        try (var statement=connection.prepareStatement("""
                SELECT s.*,r.student_id,u.full_name,a.activity_id,a.class_id,a.title,a.max_score
                FROM submissions s JOIN activity_recipients r USING(recipient_id)
                JOIN activities a USING(activity_id) JOIN classes c USING(class_id)
                JOIN users u ON u.user_id=r.student_id JOIN users owner ON owner.user_id=c.owner_id
                WHERE s.submission_id=? AND c.owner_id=? AND c.status='ACTIVE'
                  AND owner.system_role='TEACHER' AND owner.status='ACTIVE' AND a.type='ASSIGNMENT'
                  AND a.status IN ('PUBLISHED','CLOSED') AND s.status IN ('SUBMITTED','GRADED')
                  AND s.submitted_at IS NOT NULL
                """)) {
            statement.setLong(1,submissionId);statement.setLong(2,((Number)context.get("actorId")).longValue());
            try (var row=statement.executeQuery()) {
                return row.next() ? Map.of("status","OK","submission",gradingRow(row)) : decision("DENIED","ACCESS_CHANGED");
            }
        }
    }

    public Map<String,Object> gradeSubmission(String token,long submissionId,Object score,String feedback) throws SQLException {
        return inTransaction(() -> gradeInTransaction(token,submissionId,score,feedback));
    }

    private Map<String,Object> gradeInTransaction(String token,long submissionId,Object score,String feedback) throws SQLException {
        var context=gradingContext(token,submissionId);
        if (!"OK".equals(context.get("status"))) { return context; }
        long activityId=((Number)context.get("activityId")).longValue();
        long recipientId=((Number)context.get("recipientId")).longValue();
        BigDecimal maxScore;
        // Same activity -> recipient -> submission lock order as submitting/cleanup.
        try (var statement=connection.prepareStatement("""
                SELECT a.max_score FROM activities a JOIN classes c USING(class_id)
                JOIN users owner ON owner.user_id=c.owner_id
                WHERE a.activity_id=? AND c.owner_id=? AND c.status='ACTIVE'
                  AND owner.system_role='TEACHER' AND owner.status='ACTIVE'
                  AND a.type='ASSIGNMENT' AND a.status IN ('PUBLISHED','CLOSED')
                FOR SHARE OF a,c,owner
                """)) {
            statement.setLong(1,activityId);statement.setLong(2,((Number)context.get("actorId")).longValue());
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return changedGradingContext(token,submissionId); }
                maxScore=row.getBigDecimal(1);
            }
        }
        try (var statement=connection.prepareStatement("""
                SELECT recipient_id FROM activity_recipients
                WHERE recipient_id=? AND activity_id=? FOR SHARE
                """)) {
            statement.setLong(1,recipientId);statement.setLong(2,activityId);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return changedGradingContext(token,submissionId); }
            }
        }
        try (var statement=connection.prepareStatement("""
                SELECT status,submitted_at FROM submissions
                WHERE submission_id=? AND recipient_id=? FOR UPDATE
                """)) {
            statement.setLong(1,submissionId);statement.setLong(2,recipientId);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return changedGradingContext(token,submissionId); }
                if (!("SUBMITTED".equals(row.getString(1)) || "GRADED".equals(row.getString(1))) || row.getObject(2)==null) {
                    return decision("DENIED","SUBMISSION_NOT_READY");
                }
            }
        }
        BigDecimal value;
        try {
            value=new BigDecimal(Objects.requireNonNull(score).toString().strip()).setScale(2,RoundingMode.UNNECESSARY);
        } catch (IllegalArgumentException | ArithmeticException | NullPointerException error) {
            return decision("INVALID","INVALID_SCORE");
        }
        if (value.signum()<0 || value.compareTo(maxScore)>0) { return decision("INVALID","SCORE_OUT_OF_RANGE"); }
        String comment=feedback==null || feedback.isBlank() ? null : feedback;
        try (var statement=connection.prepareStatement("""
                UPDATE submissions SET score=?,feedback=?,status='GRADED'
                WHERE submission_id=? AND recipient_id=? AND status IN ('SUBMITTED','GRADED')
                  AND submitted_at IS NOT NULL RETURNING submission_id
                """)) {
            statement.setBigDecimal(1,value);statement.setString(2,comment);
            statement.setLong(3,submissionId);statement.setLong(4,recipientId);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return changedGradingContext(token,submissionId); }
                Map<String,Object> result=new LinkedHashMap<>();
                result.put("status","OK");result.put("submissionId",submissionId);result.put("score",value);
                result.put("feedback",comment);result.put("submissionStatus","GRADED");
                return Collections.unmodifiableMap(result);
            }
        }
    }

    private Map<String,Object> changedGradingContext(String token,long submissionId) throws SQLException {
        var context=gradingContext(token,submissionId);
        return "OK".equals(context.get("status")) ? decision("DENIED","ACCESS_CHANGED") : context;
    }

    private Map<String,Object> ownerAssignment(String token,long activityId) throws SQLException {
        var actor=auth.current(token);
        if (!"OK".equals(actor.get("status"))) { return decision("DENIED","SESSION_INVALID"); }
        if (!"TEACHER".equals(actor.get("systemRole"))) { return decision("DENIED","OWNER_REQUIRED"); }
        if (activityId<=0) { return decision("INVALID","INVALID_ACTIVITY_ID"); }
        try (var statement=connection.prepareStatement("""
                SELECT a.class_id,a.type,a.status,a.max_score,c.owner_id,c.status AS class_status
                FROM activities a JOIN classes c USING(class_id) WHERE a.activity_id=?
                """)) {
            statement.setLong(1,activityId);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return decision("NOT_FOUND","ACTIVITY_NOT_FOUND"); }
                long actorId=((Number)actor.get("userId")).longValue();
                if (row.getLong("owner_id")!=actorId) { return decision("DENIED","NOT_CLASS_OWNER"); }
                if (!"ACTIVE".equals(row.getString("class_status"))) { return decision("DENIED","CLASS_DISABLED"); }
                if (!"ASSIGNMENT".equals(row.getString("type"))) { return decision("INVALID","NOT_ASSIGNMENT"); }
                if (!List.of("PUBLISHED","CLOSED").contains(row.getString("status"))) { return decision("DENIED","ACTIVITY_NOT_READY"); }
                return Map.of("status","OK","actorId",actorId,"maxScore",row.getBigDecimal("max_score"),"classId",row.getLong("class_id"));
            }
        }
    }

    private Map<String,Object> gradingContext(String token,long submissionId) throws SQLException {
        var actor=auth.current(token);
        if (!"OK".equals(actor.get("status"))) { return decision("DENIED","SESSION_INVALID"); }
        if (!"TEACHER".equals(actor.get("systemRole"))) { return decision("DENIED","OWNER_REQUIRED"); }
        if (submissionId<=0) { return decision("INVALID","INVALID_SUBMISSION_ID"); }
        try (var statement=connection.prepareStatement("""
                SELECT s.recipient_id,s.status,s.submitted_at,a.activity_id
                FROM submissions s JOIN activity_recipients r USING(recipient_id)
                JOIN activities a USING(activity_id) WHERE s.submission_id=?
                """)) {
            statement.setLong(1,submissionId);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return decision("NOT_FOUND","SUBMISSION_NOT_FOUND"); }
                var activity=ownerAssignment(token,row.getLong("activity_id"));
                if (!"OK".equals(activity.get("status"))) { return activity; }
                if (!List.of("SUBMITTED","GRADED").contains(row.getString("status")) || row.getObject("submitted_at")==null) {
                    return decision("DENIED","SUBMISSION_NOT_READY");
                }
                return Map.of("status","OK","actorId",activity.get("actorId"),"activityId",row.getLong("activity_id"),
                        "recipientId",row.getLong("recipient_id"),"maxScore",activity.get("maxScore"),"submissionStatus",row.getString("status"));
            }
        }
    }

    private static Map<String,Object> gradingRow(java.sql.ResultSet row) throws SQLException {
        Map<String,Object> item=new LinkedHashMap<>();
        for (String field:List.of("submission_id","recipient_id","student_id","activity_id","class_id","attempt_number")) {
            item.put(field,row.getLong(field));
        }
        for (String field:List.of("full_name","title","content","file_url","status","feedback")) { item.put(field,row.getString(field)); }
        item.put("score",row.getBigDecimal("score"));item.put("max_score",row.getBigDecimal("max_score"));
        var time=row.getObject("submitted_at",OffsetDateTime.class);item.put("submitted_at",time==null ? null : time.toString());
        return Collections.unmodifiableMap(item);
    }

    private static Map<String,Object> decision(String status,String reason) { return Map.of("status",status,"reason",reason); }
}
