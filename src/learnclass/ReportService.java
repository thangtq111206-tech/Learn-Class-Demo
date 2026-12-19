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
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/** Executes the versioned, read-only SQL catalogue; actor is always bound from session. */
public final class ReportService {
    public enum Scope { PERSONAL, STUDENT, CREATOR, CLASS_MANAGER, ACTIVITY_MANAGER, ACTIVITY_OWNER, CLASS_OWNER, CLASS_READER }
    public record Definition(int option,String name,String label,Scope scope) { }
    private static final List<Definition> DEFINITIONS=List.of(
            new Definition(1,"my_classes","My active classes",Scope.PERSONAL),
            new Definition(2,"class_members","Active class members (Owner/Co-owner)",Scope.CLASS_MANAGER),
            new Definition(3,"pending_members","Pending requests (Owner/Co-owner)",Scope.CLASS_MANAGER),
            new Definition(4,"class_activities","Class activities (Owner/Co-owner)",Scope.CLASS_MANAGER),
            new Definition(5,"activity_recipients","Activity recipients (Owner/Co-owner)",Scope.ACTIVITY_MANAGER),
            new Definition(6,"missing_submissions","Missing submissions (Owner/Co-owner)",Scope.ACTIVITY_MANAGER),
            new Definition(7,"late_submissions","Late submissions (Owner/Co-owner)",Scope.CLASS_MANAGER),
            new Definition(8,"submission_counts","Submission counts (Owner/Co-owner)",Scope.ACTIVITY_MANAGER),
            new Definition(9,"average_grade","Average grade: latest GRADED per recipient (Owner)",Scope.ACTIVITY_OWNER),
            new Definition(10,"latest_grades","Latest graded attempts (Owner)",Scope.ACTIVITY_OWNER),
            new Definition(11,"grade_distribution","Grade distribution (Owner)",Scope.ACTIVITY_OWNER),
            new Definition(12,"class_grade_summary","Class grade summary (Owner)",Scope.CLASS_OWNER),
            new Definition(13,"my_submission_history","My submitted attempts (Student)",Scope.STUDENT),
            new Definition(14,"my_latest_grades","My latest graded results (Student)",Scope.STUDENT),
            new Definition(15,"my_assigned_activities","My assigned activities (Student)",Scope.STUDENT),
            new Definition(16,"class_documents","Class documents (Owner/active Student member)",Scope.CLASS_READER),
            new Definition(17,"my_created_documents","My created documents (Owner/Co-owner)",Scope.CREATOR),
            new Definition(18,"frequent_document_creators","Creators with 2+ documents in class (Owner/Co-owner)",Scope.CLASS_MANAGER),
            new Definition(19,"activities_without_recipients","Activities with no recipients (Owner/Co-owner)",Scope.CLASS_MANAGER),
            new Definition(20,"daily_submission_counts","Daily submission counts, Vietnam time (Owner/Co-owner)",Scope.CLASS_MANAGER));
    private static final Pattern PARAMETER=Pattern.compile(":(actor_id|class_id|activity_id)\\b");
    private final Connection connection;
    private final AuthService auth;
    private final Map<String,String> catalogue;

    public ReportService(Connection connection,AuthService auth) throws IOException {
        this.connection=Objects.requireNonNull(connection);this.auth=Objects.requireNonNull(auth);
        catalogue=loadCatalogue(Path.of("sql","03_queries.sql"));
    }
    public List<Definition> definitions() { return DEFINITIONS; }
    public String scopeType(String name) { var definition=find(name);return definition==null ? "UNKNOWN" : definition.scope().name(); }

    public Map<String,Object> run(String token,String name,long scopeId) throws SQLException {
        var definition=find(name);if (definition==null) { return decision("INVALID","UNKNOWN_REPORT"); }
        var actor=auth.current(token);if (!ok(actor)) { return decision("DENIED","SESSION_INVALID"); }
        String role=String.valueOf(actor.get("systemRole"));
        if (!List.of("TEACHER","STUDENT").contains(role)) { return decision("DENIED","REPORT_VIEWER_REQUIRED"); }
        Scope scope=definition.scope();boolean activity=scope.name().startsWith("ACTIVITY"),classScope=scope.name().startsWith("CLASS");
        if (scope==Scope.STUDENT && !"STUDENT".equals(role)) { return decision("DENIED","STUDENT_REQUIRED"); }
        if ((scope==Scope.ACTIVITY_OWNER || scope==Scope.CLASS_OWNER) && !"TEACHER".equals(role)) { return decision("DENIED","OWNER_REQUIRED"); }
        long actorId=((Number)actor.get("userId")).longValue(),classId=0;
        if (scope==Scope.CREATOR) {
            var access=new DocumentService(connection,auth).checkCreateDocument(token);if (!ok(access)) { return access; }
        }
        if (activity || classScope) {
            if (scopeId<=0) { return decision("INVALID","INVALID_ID"); }
            var access=authorizeScope(actorId,scopeId,scope);if (!ok(access)) { return access; }
            classId=((Number)access.get("classId")).longValue();
        }
        var matcher=PARAMETER.matcher(catalogue.get(name));var sql=new StringBuffer();List<Long> parameters=new ArrayList<>();
        while (matcher.find()) {
            parameters.add(switch(matcher.group(1)) { case "actor_id" -> actorId;case "class_id" -> classId;default -> activity ? scopeId : 0L; });
            matcher.appendReplacement(sql,"?");
        }
        matcher.appendTail(sql);
        try (var statement=connection.prepareStatement(sql.toString())) {
            for (int i=0;i<parameters.size();i++) { statement.setLong(i+1,parameters.get(i)); }
            try (var result=statement.executeQuery()) {
                var metadata=result.getMetaData();List<String> columns=new ArrayList<>();List<Map<String,Object>> rows=new ArrayList<>();
                for (int i=1;i<=metadata.getColumnCount();i++) { columns.add(metadata.getColumnLabel(i)); }
                while (result.next()) {
                    Map<String,Object> row=new LinkedHashMap<>();
                    for (int i=1;i<=columns.size();i++) {
                        Object value=result.getObject(i);
                        if (value instanceof java.sql.Timestamp time) { value=time.toInstant().toString(); }
                        else if (value instanceof java.sql.Date date) { value=date.toLocalDate().toString(); }
                        row.put(columns.get(i-1),value);
                    }
                    rows.add(Collections.unmodifiableMap(row));
                }
                Map<String,Object> response=new LinkedHashMap<>();response.put("status","OK");response.put("name",name);
                response.put("sql",sql.toString());response.put("parameters",List.copyOf(parameters));
                response.put("columns",List.copyOf(columns));response.put("rows",List.copyOf(rows));response.put("rowCount",rows.size());
                String idColumn=switch(name) { case "missing_submissions" -> "student_id";case "late_submissions" -> "submission_id";
                    case "my_classes" -> "class_id";case "class_documents" -> "document_id";default -> null; };
                String idKey=switch(name) { case "missing_submissions" -> "studentIds";case "late_submissions" -> "submissionIds";
                    case "my_classes" -> "classIds";case "class_documents" -> "documentIds";default -> null; };
                if (idColumn!=null) { response.put(idKey,rows.stream().map(row -> ((Number)row.get(idColumn)).longValue()).toList()); }
                if ("average_grade".equals(name)) { response.put("average",rows.get(0).get("average"));response.put("gradedStudents",rows.get(0).get("graded_students")); }
                return Collections.unmodifiableMap(response);
            }
        }
    }

    private Map<String,Object> authorizeScope(long actorId,long id,Scope scope) throws SQLException {
        boolean activity=scope.name().startsWith("ACTIVITY");
        String source=activity ? "activities a JOIN classes c USING(class_id)" : "classes c";
        String query="SELECT c.class_id,c.owner_id,c.status AS class_status,u.system_role,cm.status AS member_status,cm.class_role"
                +(activity ? ",a.status AS activity_status" : "")+" FROM "+source
                +" JOIN users u ON u.user_id=? AND u.status='ACTIVE' LEFT JOIN class_members cm ON cm.class_id=c.class_id AND cm.user_id=u.user_id WHERE "
                +(activity ? "a.activity_id" : "c.class_id")+"=?";
        try (var statement=connection.prepareStatement(query)) {
            statement.setLong(1,actorId);statement.setLong(2,id);
            try (var row=statement.executeQuery()) {
                if (!row.next()) { return decision("NOT_FOUND",activity ? "ACTIVITY_NOT_FOUND" : "CLASS_NOT_FOUND"); }
                boolean owner="TEACHER".equals(row.getString("system_role")) && row.getLong("owner_id")==actorId;
                boolean member="STUDENT".equals(row.getString("system_role")) && "ACTIVE".equals(row.getString("member_status"));
                boolean allowed=switch(scope) {
                    case CLASS_OWNER,ACTIVITY_OWNER -> owner;
                    case CLASS_READER -> owner || member;
                    default -> owner || member && "CO_OWNER".equals(row.getString("class_role"));
                };
                if (!allowed) { return decision("DENIED",scope==Scope.CLASS_READER ? "NOT_CLASS_READER"
                        : scope==Scope.CLASS_OWNER || scope==Scope.ACTIVITY_OWNER ? "NOT_CLASS_OWNER" : "NOT_CLASS_MANAGER"); }
                if (!"ACTIVE".equals(row.getString("class_status"))) { return decision("DENIED","CLASS_DISABLED"); }
                if (activity && !List.of("PUBLISHED","CLOSED").contains(row.getString("activity_status"))) { return decision("DENIED","ACTIVITY_NOT_READY"); }
                return Map.of("status","OK","classId",row.getLong("class_id"));
            }
        }
    }

    private static Definition find(String name) { return DEFINITIONS.stream().filter(d -> d.name().equals(name)).findFirst().orElse(null); }
    private static Map<String,String> loadCatalogue(Path path) throws IOException {
        Map<String,String> queries=new LinkedHashMap<>();String name=null;StringBuilder body=new StringBuilder();
        for (String line:Files.readAllLines(path,StandardCharsets.UTF_8)) {
            if (line.startsWith("-- name: ")) {
                if (name!=null) { throw new IOException("Unclosed SQL report block"); }name=line.substring(9).strip();body.setLength(0);
            } else if (line.strip().equals("-- end")) {
                if (name==null) { throw new IOException("Unexpected SQL report terminator"); }
                String sql=body.toString().strip();if (sql.endsWith(";")) { sql=sql.substring(0,sql.length()-1); }
                if (!sql.matches("(?is)(SELECT|WITH)\\b.*") || queries.putIfAbsent(name,sql)!=null) { throw new IOException("Invalid/duplicate SQL report"); }name=null;
            } else if (name!=null) { body.append(line).append('\n'); }
        }
        if (name!=null || queries.size()!=DEFINITIONS.size() || !queries.keySet().containsAll(DEFINITIONS.stream().map(Definition::name).toList())) {
            throw new IOException("SQL report catalogue is incomplete");
        }
        return Collections.unmodifiableMap(queries);
    }
    private static boolean ok(Map<String,Object> value) { return "OK".equals(value.get("status")); }
    private static Map<String,Object> decision(String status,String reason) { return Map.of("status",status,"reason",reason); }
}
