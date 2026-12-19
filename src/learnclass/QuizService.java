package learnclass;

import java.math.BigDecimal;
import java.math.RoundingMode;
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

/** Owner-only DRAFT question/option authoring and a masked view for assigned Students. */
public final class QuizService {
    private final Connection connection;
    private final AuthService auth;
    public QuizService(Connection connection,AuthService auth) {
        this.connection=Objects.requireNonNull(connection);this.auth=Objects.requireNonNull(auth);
    }

    public Map<String,Object> checkDraft(String token,long activityId) throws SQLException {
        var actor=teacher(token);if (!ok(actor)) { return actor; }
        if (activityId<=0) { return decision("INVALID","INVALID_ID"); }
        try (var statement=connection.prepareStatement("""
                SELECT a.type,a.status,c.owner_id,c.status AS class_status
                FROM activities a JOIN classes c USING(class_id) WHERE a.activity_id=?
                """)) {
            statement.setLong(1,activityId);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return decision("NOT_FOUND","ACTIVITY_NOT_FOUND"); }
                if (row.getLong("owner_id")!=((Number)actor.get("actorId")).longValue()) { return decision("DENIED","NOT_CLASS_OWNER"); }
                if (!"ACTIVE".equals(row.getString("class_status"))) { return decision("DENIED","CLASS_DISABLED"); }
                if (!"QUIZ".equals(row.getString("type"))) { return decision("INVALID","NOT_QUIZ"); }
                if (!"DRAFT".equals(row.getString("status"))) { return decision("DENIED","NOT_DRAFT"); }
                return Map.of("status","OK","actorId",actor.get("actorId"),"activityId",activityId);
            }
        }
    }

    public Map<String,Object> checkQuestionChange(String token,long questionId) throws SQLException {
        return targetContext(token,questionId,false);
    }
    public Map<String,Object> checkOptionChange(String token,long optionId) throws SQLException {
        return targetContext(token,optionId,true);
    }

    public Map<String,Object> addQuestion(String token,long activityId,String text,Object points) throws SQLException {
        return transaction(() -> {
            var context=lockDraft(token,activityId);if (!ok(context)) { return context; }
            BigDecimal value=points(points);
            if (text==null || text.isBlank() || value==null) { return decision("INVALID","INVALID_QUESTION"); }
            try (var statement=connection.prepareStatement("INSERT INTO quiz_questions(activity_id,question_text,points) VALUES(?,?,?) RETURNING question_id")) {
                statement.setLong(1,activityId);statement.setString(2,text.strip());statement.setBigDecimal(3,value);
                try (var row=statement.executeQuery()) { row.next();return Map.of("status","OK","questionId",row.getLong(1)); }
            }
        });
    }

    public Map<String,Object> updateQuestion(String token,long questionId,String text,Object points) throws SQLException {
        return transaction(() -> {
            var context=targetContext(token,questionId,false);if (!ok(context)) { return context; }
            long activityId=((Number)context.get("activityId")).longValue();
            var access=lockDraft(token,activityId);if (!ok(access)) { return access; }
            BigDecimal value=points(points);
            if (text==null || text.isBlank() || value==null) { return decision("INVALID","INVALID_QUESTION"); }
            try (var statement=connection.prepareStatement("UPDATE quiz_questions SET question_text=?,points=? WHERE question_id=? AND activity_id=? RETURNING question_id")) {
                statement.setString(1,text.strip());statement.setBigDecimal(2,value);statement.setLong(3,questionId);statement.setLong(4,activityId);
                try (var row=statement.executeQuery()) { return row.next() ? Map.of("status","OK","questionId",questionId) : decision("NOT_FOUND","QUESTION_NOT_FOUND"); }
            }
        });
    }

    public Map<String,Object> deleteQuestion(String token,long questionId) throws SQLException {
        return transaction(() -> {
            var context=targetContext(token,questionId,false);if (!ok(context)) { return context; }
            long activityId=((Number)context.get("activityId")).longValue();
            var access=lockDraft(token,activityId);if (!ok(access)) { return access; }
            try (var statement=connection.prepareStatement("DELETE FROM quiz_questions WHERE question_id=? AND activity_id=? RETURNING question_id")) {
                statement.setLong(1,questionId);statement.setLong(2,activityId);
                try (var row=statement.executeQuery()) { return row.next() ? Map.of("status","OK","questionId",questionId) : decision("NOT_FOUND","QUESTION_NOT_FOUND"); }
            }
        });
    }

    public Map<String,Object> addOption(String token,long questionId,String text,Object correct) throws SQLException {
        return transaction(() -> {
            var context=targetContext(token,questionId,false);if (!ok(context)) { return context; }
            long activityId=((Number)context.get("activityId")).longValue();
            var access=lockDraft(token,activityId);if (!ok(access)) { return access; }
            if (text==null || text.isBlank() || !(correct instanceof Boolean)) { return decision("INVALID","INVALID_OPTION"); }
            try (var statement=connection.prepareStatement("""
                    INSERT INTO quiz_options(question_id,option_text,is_correct)
                    SELECT question_id,?,? FROM quiz_questions WHERE question_id=? AND activity_id=? RETURNING option_id
                    """)) {
                statement.setString(1,text.strip());statement.setBoolean(2,(Boolean)correct);statement.setLong(3,questionId);statement.setLong(4,activityId);
                try (var row=statement.executeQuery()) { return row.next() ? Map.of("status","OK","optionId",row.getLong(1)) : decision("NOT_FOUND","QUESTION_NOT_FOUND"); }
            }
        });
    }

    public Map<String,Object> updateOption(String token,long optionId,String text,Object correct) throws SQLException {
        return transaction(() -> {
            var context=targetContext(token,optionId,true);if (!ok(context)) { return context; }
            long activityId=((Number)context.get("activityId")).longValue();
            var access=lockDraft(token,activityId);if (!ok(access)) { return access; }
            if (text==null || text.isBlank() || !(correct instanceof Boolean)) { return decision("INVALID","INVALID_OPTION"); }
            try (var statement=connection.prepareStatement("""
                    UPDATE quiz_options o SET option_text=?,is_correct=? FROM quiz_questions q
                    WHERE o.option_id=? AND q.question_id=o.question_id AND q.activity_id=? RETURNING o.option_id
                    """)) {
                statement.setString(1,text.strip());statement.setBoolean(2,(Boolean)correct);statement.setLong(3,optionId);statement.setLong(4,activityId);
                try (var row=statement.executeQuery()) { return row.next() ? Map.of("status","OK","optionId",optionId) : decision("NOT_FOUND","OPTION_NOT_FOUND"); }
            }
        });
    }

    public Map<String,Object> deleteOption(String token,long optionId) throws SQLException {
        return transaction(() -> {
            var context=targetContext(token,optionId,true);if (!ok(context)) { return context; }
            long activityId=((Number)context.get("activityId")).longValue();
            var access=lockDraft(token,activityId);if (!ok(access)) { return access; }
            try (var statement=connection.prepareStatement("""
                    DELETE FROM quiz_options o USING quiz_questions q
                    WHERE o.option_id=? AND q.question_id=o.question_id AND q.activity_id=? RETURNING o.option_id
                    """)) {
                statement.setLong(1,optionId);statement.setLong(2,activityId);
                try (var row=statement.executeQuery()) { return row.next() ? Map.of("status","OK","optionId",optionId) : decision("NOT_FOUND","OPTION_NOT_FOUND"); }
            }
        });
    }

    public Map<String,Object> listAssignedQuizzes(String token) throws SQLException {
        var actor=auth.current(token);
        if (!ok(actor)) { return decision("DENIED","SESSION_INVALID"); }
        if (!"STUDENT".equals(actor.get("systemRole"))) { return decision("DENIED","STUDENT_REQUIRED"); }
        try (var statement=connection.prepareStatement("""
                SELECT a.activity_id,a.class_id,a.title,a.status,r.recipient_id
                FROM activities a JOIN activity_recipients r USING(activity_id) JOIN classes c USING(class_id)
                JOIN users u ON u.user_id=r.student_id
                JOIN class_members cm ON cm.class_id=a.class_id AND cm.user_id=r.student_id
                WHERE r.student_id=? AND u.system_role='STUDENT' AND u.status='ACTIVE' AND c.status='ACTIVE'
                  AND cm.status='ACTIVE' AND a.type='QUIZ' AND a.status IN ('PUBLISHED','CLOSED') ORDER BY a.activity_id
                """)) {
            statement.setLong(1,((Number)actor.get("userId")).longValue());
            try (var rows=statement.executeQuery()) {
                List<Map<String,Object>> quizzes=new ArrayList<>();
                while (rows.next()) { quizzes.add(Map.of("activityId",rows.getLong(1),"classId",rows.getLong(2),"title",rows.getString(3),"activityStatus",rows.getString(4),"recipientId",rows.getLong(5))); }
                return Map.of("status","OK","quizzes",List.copyOf(quizzes));
            }
        }
    }

    public Map<String,Object> viewQuiz(String token,long activityId) throws SQLException {
        var actor=auth.current(token);if (!ok(actor)) { return decision("DENIED","SESSION_INVALID"); }
        if (!List.of("TEACHER","STUDENT").contains(String.valueOf(actor.get("systemRole")))) { return decision("DENIED","QUIZ_VIEWER_REQUIRED"); }
        if (activityId<=0) { return decision("INVALID","INVALID_ID"); }
        // One snapshot; correct flags are masked by SQL itself for every non-Owner viewer.
        try (var statement=connection.prepareStatement("""
                SELECT a.class_id,a.title,a.description,a.type,a.deadline,a.max_score,a.status,c.status AS class_status,
                       (viewer.system_role='TEACHER' AND c.owner_id=viewer.user_id) AS is_owner,
                       (viewer.system_role='STUDENT' AND cm.status='ACTIVE' AND r.recipient_id IS NOT NULL
                         AND a.status IN ('PUBLISHED','CLOSED')) AS is_assigned_student,
                       q.question_id,q.question_text,q.points,o.option_id,o.option_text,
                       CASE WHEN viewer.system_role='TEACHER' AND c.owner_id=viewer.user_id THEN o.is_correct ELSE NULL END AS owner_correct
                FROM activities a JOIN classes c USING(class_id) JOIN users viewer ON viewer.user_id=? AND viewer.status='ACTIVE'
                LEFT JOIN class_members cm ON cm.class_id=a.class_id AND cm.user_id=viewer.user_id
                LEFT JOIN activity_recipients r ON r.activity_id=a.activity_id AND r.student_id=viewer.user_id
                LEFT JOIN quiz_questions q ON q.activity_id=a.activity_id
                LEFT JOIN quiz_options o ON o.question_id=q.question_id
                WHERE a.activity_id=? ORDER BY q.question_id,o.option_id
                """)) {
            statement.setLong(1,((Number)actor.get("userId")).longValue());statement.setLong(2,activityId);
            try (var rows=statement.executeQuery()) {
                if (!rows.next()) { return decision("NOT_FOUND","ACTIVITY_NOT_FOUND"); }
                boolean owner=rows.getBoolean("is_owner");
                if (!owner && !rows.getBoolean("is_assigned_student")) { return decision("DENIED","QUIZ_NOT_ASSIGNED_OR_NOT_OWNER"); }
                if (!"ACTIVE".equals(rows.getString("class_status"))) { return decision("DENIED","CLASS_DISABLED"); }
                if (!"QUIZ".equals(rows.getString("type"))) { return decision("INVALID","NOT_QUIZ"); }
                Map<String,Object> result=new LinkedHashMap<>();
                result.put("status","OK");result.put("activityId",activityId);result.put("classId",rows.getLong("class_id"));
                result.put("title",rows.getString("title"));result.put("description",rows.getString("description"));
                result.put("maxScore",rows.getBigDecimal("max_score"));result.put("activityStatus",rows.getString("status"));
                var due=rows.getObject("deadline",OffsetDateTime.class);result.put("deadline",due==null ? null : due.toString());
                Map<Long,Map<String,Object>> questions=new LinkedHashMap<>();Map<Long,List<Map<String,Object>>> options=new LinkedHashMap<>();
                do {
                    long questionId=rows.getLong("question_id");if (rows.wasNull()) { continue; }
                    if (!questions.containsKey(questionId)) {
                        Map<String,Object> q=new LinkedHashMap<>();q.put("questionId",questionId);q.put("questionText",rows.getString("question_text"));q.put("points",rows.getBigDecimal("points"));
                        questions.put(questionId,q);options.put(questionId,new ArrayList<>());
                    }
                    long optionId=rows.getLong("option_id");if (rows.wasNull()) { continue; }
                    Map<String,Object> option=new LinkedHashMap<>();option.put("optionId",optionId);option.put("optionText",rows.getString("option_text"));
                    if (owner) { option.put("isCorrect",rows.getBoolean("owner_correct")); }
                    options.get(questionId).add(Collections.unmodifiableMap(option));
                } while (rows.next());
                List<Map<String,Object>> items=new ArrayList<>();
                questions.forEach((id,q) -> { q.put("options",List.copyOf(options.get(id)));items.add(Collections.unmodifiableMap(q)); });
                result.put("questions",List.copyOf(items));return Collections.unmodifiableMap(result);
            }
        }
    }

    private Map<String,Object> teacher(String token) throws SQLException {
        var actor=auth.current(token);
        if (!ok(actor)) { return decision("DENIED","SESSION_INVALID"); }
        if (!"TEACHER".equals(actor.get("systemRole"))) { return decision("DENIED","OWNER_REQUIRED"); }
        return Map.of("status","OK","actorId",actor.get("userId"));
    }

    private Map<String,Object> targetContext(String token,long id,boolean option) throws SQLException {
        var actor=teacher(token);if (!ok(actor)) { return actor; }
        if (id<=0) { return decision("INVALID","INVALID_ID"); }
        String sql=option ? "SELECT q.activity_id FROM quiz_options o JOIN quiz_questions q USING(question_id) WHERE o.option_id=?"
                : "SELECT activity_id FROM quiz_questions WHERE question_id=?";
        try (var statement=connection.prepareStatement(sql)) {
            statement.setLong(1,id);
            try (var row=statement.executeQuery()) {
                return row.next() ? checkDraft(token,row.getLong(1)) : decision("NOT_FOUND",option ? "OPTION_NOT_FOUND" : "QUESTION_NOT_FOUND");
            }
        }
    }

    private Map<String,Object> lockDraft(String token,long activityId) throws SQLException {
        var context=checkDraft(token,activityId);if (!ok(context)) { return context; }
        try (var statement=connection.prepareStatement("""
                SELECT a.type,a.status FROM activities a JOIN classes c USING(class_id) JOIN users owner ON owner.user_id=c.owner_id
                WHERE a.activity_id=? AND c.owner_id=? AND c.status='ACTIVE' AND owner.status='ACTIVE' AND owner.system_role='TEACHER'
                FOR UPDATE OF a FOR SHARE OF c,owner
                """)) {
            statement.setLong(1,activityId);statement.setLong(2,((Number)context.get("actorId")).longValue());
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return decision("DENIED","ACCESS_CHANGED"); }
                if (!"QUIZ".equals(row.getString(1))) { return decision("INVALID","NOT_QUIZ"); }
                return "DRAFT".equals(row.getString(2)) ? context : decision("DENIED","NOT_DRAFT");
            }
        }
    }

    private static BigDecimal points(Object raw) {
        if (!(raw instanceof Number) && !(raw instanceof String)) { return null; }
        try {
            var value=new BigDecimal(raw.toString().strip()).setScale(2,RoundingMode.UNNECESSARY);
            return value.signum()>=0 && value.compareTo(new BigDecimal("99999999.99"))<=0 ? value : null;
        } catch (IllegalArgumentException | ArithmeticException error) { return null; }
    }

    @FunctionalInterface private interface Work { Map<String,Object> run() throws SQLException; }
    private Map<String,Object> transaction(Work work) throws SQLException {
        boolean own=connection.getAutoCommit();if (own) { connection.setAutoCommit(false); }
        Savepoint point=null;boolean finished=false;
        try {
            point=connection.setSavepoint();var result=work.run();
            if (!ok(result)) { connection.rollback(point); }
            connection.releaseSavepoint(point);point=null;
            if (own) { if (ok(result)) { connection.commit(); } else { connection.rollback(); }finished=true; }
            return result;
        } catch (SQLException | RuntimeException error) {
            try {
                if (own) { connection.rollback();finished=true; }
                else if (point!=null) { connection.rollback(point);connection.releaseSavepoint(point); }
            } catch (SQLException rollbackError) { error.addSuppressed(rollbackError); }
            throw error;
        } finally { if (own && finished) { connection.setAutoCommit(true); } }
    }
    private static boolean ok(Map<String,Object> value) { return "OK".equals(value.get("status")); }
    private static Map<String,Object> decision(String status,String reason) { return Map.of("status",status,"reason",reason); }
}
