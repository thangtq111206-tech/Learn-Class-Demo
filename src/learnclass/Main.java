package learnclass;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

/** LearnClass console entry point. */
public final class Main {
    private Main() { }

    public static void main(String[] args) {
        if (args.length > 1 || (args.length == 1 && !"--test".equals(args[0]))) {
            System.err.println("Usage: learnclass.Main [--test]");
            System.exit(2);
        }
        try (var connection = args.length == 1 ? DatabaseConnection.getTestConnection() : DatabaseConnection.getConnection();
             var auth = new AuthService(connection)) {
            var input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
            var permissions = new PermissionService(connection, auth);
            var admin = new AdminService(connection, auth);
            var classes = new ClassService(connection, auth);
            var activities = new ActivityService(connection, auth);
            var submissions = new SubmissionService(connection, auth);
            var quizzes = new QuizService(connection, auth);
            var documents = new DocumentService(connection, auth);
            var reports = new ReportService(connection, auth);
            var dcl = new DclService(connection);
            String token = null;
            long selectedClassId = 0;
            System.out.println("LearnClass console");
            while (true) {
                System.out.println();
                System.out.println("Main menu");
                if (selectedClassId != 0) { System.out.println("Selected class ID: " + selectedClassId); }
                System.out.println("1 Login");
                System.out.println("2 Current session");
                System.out.println("3 Logout");
                System.out.println("4 Check permission (read-only)");
                if ("OK".equals(permissions.checkAdmin(token).get("status"))) { System.out.println("5 Admin menu"); }
                System.out.println("6 My classes / create / select");
                System.out.println("7 Assignments (Owner)");
                System.out.println("8 Assignment submissions (Student)");
                System.out.println("9 Assignment grading (Owner)");
                System.out.println("10 Results / submission status");
                System.out.println("11 Quizzes / questions");
                System.out.println("12 Class documents");
                System.out.println("13 Reports / SQL queries");
                System.out.println("14 PostgreSQL permissions demo (Admin)");
                System.out.println("0 Exit");
                String choice = read(input, "Choice: ");
                if (choice == null || "0".equals(choice)) { System.out.println("Goodbye"); return; }
                switch (choice) {
                    case "1" -> {
                        String email = read(input, "Email: ");
                        if (email == null) { return; }
                        String password;
                        if (System.console() != null) {
                            char[] secret = System.console().readPassword("Password: ");
                            if (secret == null) { return; }
                            password = new String(secret);
                            Arrays.fill(secret, '\0');
                        } else { password = read(input, "Password: "); }
                        if (password == null) { return; }
                        var result = auth.login(email, password);
                        if ("OK".equals(result.get("status"))) {
                            if (token != null) { auth.logout(token); }
                            token = (String) result.get("sessionToken");
                            selectedClassId = 0;
                            System.out.println("Login OK: userId=" + result.get("userId") + ", role=" + result.get("systemRole"));
                        } else { System.out.println("Login DENIED"); }
                    }
                    case "2" -> {
                        var result = auth.current(token);
                        System.out.println("OK".equals(result.get("status"))
                                ? "Current: userId=" + result.get("userId") + ", role=" + result.get("systemRole")
                                : "Current: DENIED");
                    }
                    case "3" -> { System.out.println("Logout: " + auth.logout(token).get("status")); token = null; selectedClassId = 0; }
                    case "4" -> {
                        String classInput = read(input, "Class ID: ");
                        if (classInput == null) { return; }
                        System.out.println("Actions:");
                        for (var action : PermissionService.Action.values()) { System.out.println(action); }
                        String action = read(input, "Action: ");
                        if (action == null) { return; }
                        try {
                            long classId = Long.parseLong(classInput.strip());
                            var result = permissions.check(token, action.strip(), classId);
                            System.out.println("Permission: " + action.strip() + " classId=" + classId + " -> " + result.get("status"));
                        } catch (NumberFormatException error) { System.out.println("Invalid class ID"); }
                    }
                    case "5" -> adminMenu(input, admin, permissions, token);
                    case "6" -> selectedClassId = classMenu(input, classes, auth, permissions, token, selectedClassId);
                    case "7" -> assignmentMenu(input, activities, auth, token);
                    case "8" -> submissionMenu(input, submissions, auth, token);
                    case "9" -> gradingMenu(input, submissions, auth, token);
                    case "10" -> resultsMenu(input, submissions, activities, auth, token);
                    case "11" -> quizMenu(input, quizzes, activities, submissions, auth, token);
                    case "12" -> documentMenu(input, documents, auth, token);
                    case "13" -> reportMenu(input, reports, auth, token);
                    case "14" -> dclMenu(input, dcl, permissions, token);
                    default -> System.out.println("Invalid choice");
                }
            }
        } catch (SQLException error) {
            System.err.println("Database operation failed; SQLState=" + error.getSQLState());
            System.exit(1);
        } catch (IllegalArgumentException error) {
            System.err.println("Configuration/input: "+error.getMessage());
            System.exit(1);
        } catch (IOException error) {
            System.err.println("Cannot start/read console. Check local configuration and input.");
            System.exit(1);
        }
    }

    private static String read(BufferedReader input, String prompt) throws IOException {
        if (System.console() != null) { return System.console().readLine("%s", prompt); }
        System.out.print(prompt);
        return input.readLine();
    }

    private static void adminMenu(BufferedReader input, AdminService admin, PermissionService permissions,
                                  String token) throws IOException, SQLException {
        while (true) {
            if (!"OK".equals(permissions.checkAdmin(token).get("status"))) {
                System.out.println("Admin: DENIED");
                return;
            }
            System.out.println("""

                    Admin menu
                    1 List users
                    2 Block user
                    3 Unblock user
                    4 Disable class
                    0 Back""");
            String choice = read(input, "Admin choice: ");
            if (choice == null || "0".equals(choice)) { return; }
            if ("1".equals(choice)) {
                var result = admin.listUsers(token);
                if ("OK".equals(result.get("status"))) {
                    System.out.println("Users: " + result.get("users"));
                } else { System.out.println("List users: " + result.get("status")); }
                continue;
            }
            if (!"2".equals(choice) && !"3".equals(choice) && !"4".equals(choice)) {
                System.out.println("Invalid admin choice");
                continue;
            }
            String idInput = read(input, "4".equals(choice) ? "Class ID: " : "User ID: ");
            if (idInput == null) { return; }
            try {
                long id = Long.parseLong(idInput.strip());
                var result = switch (choice) {
                    case "2" -> admin.blockUser(token, id);
                    case "3" -> admin.unblockUser(token, id);
                    default -> admin.disableClass(token, id);
                };
                String action = switch (choice) { case "2" -> "Block user"; case "3" -> "Unblock user"; default -> "Disable class"; };
                System.out.println(action + " " + id + ": " + result.get("status"));
            } catch (NumberFormatException error) { System.out.println("Invalid ID"); }
        }
    }

    private static long classMenu(BufferedReader input, ClassService classes, AuthService auth, PermissionService permissions,
                                   String token, long selected) throws IOException, SQLException {
        while (true) {
            var actor=auth.current(token);
            if (!"OK".equals(actor.get("status"))) { System.out.println("Classes: DENIED"); return 0; }
            System.out.println("""

                    Classes
                    1 Create (Teacher)
                    2 List mine
                    3 Select
                    4 Join by code (Student)
                    5 Pending requests (Owner/Co-owner)
                    6 Approve member (Owner/Co-owner)
                    7 Active members (Owner/Co-owner)
                    8 Promote Co-owner (Owner only)
                    9 Revoke Co-owner (Owner only)
                    0 Back""");
            String choice = read(input, "Class menu choice: ");
            if (choice == null || "0".equals(choice)) { return selected; }
            switch (choice) {
                case "1" -> {
                    if (!"TEACHER".equals(actor.get("systemRole"))) {
                        System.out.println("Create class: DENIED - Only a Teacher can create a class.");
                        continue;
                    }
                    String name = read(input, "Class name: ");
                    if (name == null) { return selected; }
                    String policy = readJoinPolicy(input);
                    if (policy == null) { return selected; }
                    String description = read(input, "Description (optional): ");
                    if (description == null) { return selected; }
                    var result = classes.createClass(token, name, policy, description);
                    System.out.println("Create class: " + result.get("status")
                            + (result.containsKey("classId") ? ", classId=" + result.get("classId") : "")
                            + (result.containsKey("joinCode") ? ", joinCode=" + result.get("joinCode") : ""));
                }
                case "2" -> {
                    var result = classes.listMyClasses(token);
                    System.out.println("OK".equals(result.get("status")) ? "My classes: " + result.get("classes") : "Classes: DENIED");
                }
                case "3" -> {
                    String id = read(input, "Class ID to select: ");
                    if (id == null) { return selected; }
                    try {
                        long candidate = Long.parseLong(id.strip());
                        var result = classes.selectClass(token, candidate);
                        if ("OK".equals(result.get("status"))) { selected = candidate; }
                        System.out.println("Select class " + candidate + ": " + result.get("status"));
                    } catch (NumberFormatException error) { System.out.println("Invalid class ID"); }
                }
                case "4" -> {
                    if (!"STUDENT".equals(actor.get("systemRole"))) {
                        System.out.println("Join class: DENIED - Only an active Student can join a class.");
                        continue;
                    }
                    String code = read(input, "Join code: ");
                    if (code == null) { return selected; }
                    var result = classes.joinClass(token, code);
                    String status = (String) result.get("status");
                    String detail = switch (status) {
                        case "OK" -> "classId=" + result.get("classId") + ", membership=" + result.get("membershipStatus")
                                + ("ACTIVE".equals(result.get("membershipStatus")) ? " (joined)" : " (waiting for approval)");
                        case "CONFLICT" -> "membership=" + result.get("membershipStatus") + "; membership/request already exists";
                        case "NOT_FOUND" -> "join code not found";
                        case "INVALID" -> "join code must contain 1-32 characters";
                        default -> "CLASS_DISABLED".equals(result.get("reason"))
                                ? "class is disabled; cannot join"
                                : "requires an active Student account and active class";
                    };
                    System.out.println("Join class: " + status + ", " + detail);
                }
                case "5", "6", "7", "8", "9" -> {
                    boolean ownerOnly="8".equals(choice) || "9".equals(choice);
                    if (ownerOnly && !"TEACHER".equals(actor.get("systemRole"))) {
                        System.out.println("Class role change: DENIED - Only the class Owner can promote/revoke Co-owner.");
                        continue;
                    }
                    String classInput = read(input, "Class ID: ");
                    if (classInput == null) { return selected; }
                    try {
                        long classId = Long.parseLong(classInput.strip());
                        if (classId<=0) { System.out.println("Class action: INVALID - Enter a positive Class ID."); continue; }
                        String action=ownerOnly ? "PROMOTE_CO_OWNER" : "APPROVE_MEMBER";
                        if (!"OK".equals(permissions.check(token,action,classId).get("status"))) {
                            System.out.println("Class action: DENIED - "+(ownerOnly ? "Owner" : "Owner/Co-owner")
                                    +" access to this active class is required.");
                            continue;
                        }
                        if ("6".equals(choice) || "8".equals(choice) || "9".equals(choice)) {
                            String userInput = read(input, "Student user ID: ");
                            if (userInput == null) { return selected; }
                            long userId = Long.parseLong(userInput.strip());
                            var result = switch (choice) {
                                case "8" -> classes.promoteCoOwner(token, classId, userId);
                                case "9" -> classes.revokeCoOwner(token, classId, userId);
                                default -> classes.approveMember(token, classId, userId);
                            };
                            String label = switch (choice) {
                                case "8" -> "Promote Co-owner";
                                case "9" -> "Revoke Co-owner";
                                default -> "Approve member";
                            };
                            System.out.println(label + " " + userId + " in class " + classId + ": " + result.get("status")
                                    + (result.containsKey("joinedAt") ? ", joinedAt=" + result.get("joinedAt") : "")
                                    + (result.containsKey("classRole") ? ", classRole=" + result.get("classRole") : "")
                                    + (result.containsKey("reason") ? ", reason=" + result.get("reason") : ""));
                        } else {
                            var result = "5".equals(choice) ? classes.listPending(token, classId) : classes.listMembers(token, classId);
                            String label = "5".equals(choice) ? "Pending requests" : "Active members";
                            System.out.println(label + " for class " + classId + ": " + result.get("status")
                                    + ("OK".equals(result.get("status")) ? " " + result.get("members") : ""));
                        }
                    } catch (NumberFormatException error) { System.out.println("Invalid class/user ID"); }
                }
                default -> System.out.println("Invalid class menu choice");
            }
        }
    }

    private static void assignmentMenu(BufferedReader input,ActivityService activities,AuthService auth,String token)
            throws IOException,SQLException {
        while (true) {
            var actor=auth.current(token);
            if (!"OK".equals(actor.get("status")) || !"TEACHER".equals(actor.get("systemRole"))) {
                System.out.println("Assignments: DENIED (requires an active Teacher owning the class)");
                return;
            }
            System.out.println("""

                    Assignments (Owner)
                    1 Create draft
                    2 View assignment
                    3 Edit draft
                    4 Delete draft
                    5 Assign and publish
                    0 Back""");
            String choice=read(input,"Assignment choice: ");
            if (choice==null || "0".equals(choice)) { return; }
            if (!java.util.Set.of("1","2","3","4","5").contains(choice)) {
                System.out.println("Invalid assignment choice");
                continue;
            }
            String idInput=read(input,"1".equals(choice) ? "Class ID: " : "Activity ID: ");
            if (idInput==null) { return; }
            try {
                long id=Long.parseLong(idInput.strip());
                if ("5".equals(choice)) {
                    var assignment=activities.getActivity(token,id);
                    if (!"OK".equals(assignment.get("status"))) {
                        System.out.println("Publish assignment "+id+": "+assignmentStatus(assignment));continue;
                    }
                    var eligible=activities.listAssignableStudents(token,id);
                    if (!"OK".equals(eligible.get("status"))) {
                        System.out.println("Publish assignment "+id+": "+publishStatus(eligible));
                        continue;
                    }
                    if (((java.util.List<?>)eligible.get("studentIds")).isEmpty()) {
                        System.out.println("Publish assignment "+id+": INVALID - No active Student members available.");
                        continue;
                    }
                    System.out.println("Eligible Students (active account and membership):");
                    for (var value:(java.util.List<?>)eligible.get("students")) {
                        var student=(Map<?,?>)value;
                        System.out.println(student.get("userId")+" "+student.get("fullName"));
                    }
                    System.out.println("0 Assign to all eligible Students shown above");
                    String selected=read(input,"Student user IDs (e.g. 4,5; 0=all eligible): ");
                    if (selected==null) { return; }
                    java.util.List<Long> ids;
                    try {
                        ids=parseStudentRecipients(selected,(java.util.List<?>)eligible.get("studentIds"));
                    } catch (NumberFormatException error) {
                        System.out.println("Invalid selection. Enter 0 alone for all eligible Students, or comma-separated positive IDs.");
                        continue;
                    }
                    if ("0".equals(selected.strip())) { System.out.println("Selected all eligible Students: "+ids); }
                    var result=activities.publishActivity(token,id,ids);
                    System.out.println("Publish assignment "+id+": "+publishStatus(result)
                            +("OK".equals(result.get("status")) ? ", activityStatus=PUBLISHED, recipients="+result.get("studentIds") : ""));
                } else if ("1".equals(choice)) {
                    var access=activities.checkCreateAssignment(token,id);
                    if (!"OK".equals(access.get("status"))) {
                        System.out.println("Create assignment: "+assignmentStatus(access));
                        continue;
                    }
                    var fields=readAssignmentFields(input,false);
                    if (fields==null) { return; }
                    var result=activities.createAssignment(token,id,fields);
                    System.out.println("Create assignment: "+assignmentStatus(result)
                            +(result.containsKey("activityId") ? ", activityId="+result.get("activityId")+", activityStatus=DRAFT" : ""));
                } else if ("2".equals(choice)) {
                    var result=activities.getActivity(token,id);
                    System.out.println("Assignment: "+assignmentStatus(result));
                    if ("OK".equals(result.get("status"))) {
                        result.forEach((key,value) -> { if (!"status".equals(key)) { System.out.println(key+": "+(value==null ? "(none)" : value)); } });
                    }
                } else if ("3".equals(choice)) {
                    var access=activities.checkDraftChange(token,id);
                    if (!"OK".equals(access.get("status"))) {
                        System.out.println("Update assignment "+id+": "+assignmentStatus(access));
                        continue;
                    }
                    var fields=readAssignmentFields(input,true);
                    if (fields==null) { return; }
                    var result=activities.updateDraft(token,id,fields);
                    System.out.println("Update assignment "+id+": "+assignmentStatus(result));
                } else {
                    var result=activities.deleteDraft(token,id);
                    System.out.println("Delete assignment "+id+": "+assignmentStatus(result));
                }
            } catch (NumberFormatException error) { System.out.println("Invalid class/activity ID"); }
            catch (DateTimeParseException error) { System.out.println("Invalid date. Use yyyy-MM-dd HH:mm (UTC+07) or ISO offset."); }
        }
    }

    private static void submissionMenu(BufferedReader input,SubmissionService submissions,AuthService auth,String token)
            throws IOException,SQLException {
        while (true) {
            var actor=auth.current(token);
            if (!"OK".equals(actor.get("status")) || !"STUDENT".equals(actor.get("systemRole"))) {
                System.out.println("Assignment submissions: DENIED - Sign in with an active Student account.");
                return;
            }
            System.out.println("""

                    Assignment submissions (Student)
                    1 List my assigned assignments
                    2 Submit assignment (new attempt)
                    0 Back""");
            String choice=read(input,"Submission choice: ");
            if (choice==null || "0".equals(choice)) { return; }
            if ("1".equals(choice)) {
                var result=submissions.listAssignedAssignments(token);
                if (!"OK".equals(result.get("status"))) {
                    System.out.println("Assigned assignments: "+submissionStatus(result));continue;
                }
                var assignments=(java.util.List<?>)result.get("assignments");
                if (assignments.isEmpty()) { System.out.println("No assigned assignments available."); }
                for (var value:assignments) {
                    var row=(Map<?,?>)value;
                    System.out.println("Recipient ID: "+row.get("recipientId")+", Activity ID: "+row.get("activityId")
                            +", Class ID: "+row.get("classId")+", "+row.get("title")+", status="+row.get("activityStatus")
                            +", deadline="+(row.get("deadline")==null ? "(none)" : row.get("deadline")));
                }
            } else if ("2".equals(choice)) {
                String idInput=read(input,"Recipient ID (from option 1, not Activity/Class ID): ");
                if (idInput==null) { return; }
                try {
                    long recipientId=Long.parseLong(idInput.strip());
                    var access=submissions.checkSubmitAssignment(token,recipientId);
                    if (!"OK".equals(access.get("status"))) {
                        System.out.println("Submit assignment: "+submissionStatus(access));continue;
                    }
                    String content=read(input,"Content (optional if URL supplied): ");
                    if (content==null) { return; }
                    String url=read(input,"File URL (optional demo URL; no upload): ");
                    if (url==null) { return; }
                    var result=submissions.submitAssignment(token,recipientId,content,url);
                    System.out.println("Submit assignment: "+submissionStatus(result));
                    if ("OK".equals(result.get("status"))) {
                        System.out.println("Submission ID: "+result.get("submissionId")+", attempt: "+result.get("attemptNumber")
                                +", status="+result.get("submissionStatus")+", submittedAt="+result.get("submittedAt")
                                +", late="+result.get("isLate"));
                    }
                } catch (NumberFormatException error) { System.out.println("Invalid recipient ID. Use the Recipient ID from option 1."); }
            } else { System.out.println("Invalid submission choice"); }
        }
    }

    private static void gradingMenu(BufferedReader input,SubmissionService submissions,AuthService auth,String token)
            throws IOException,SQLException {
        while (true) {
            var actor=auth.current(token);
            if (!"OK".equals(actor.get("status")) || !"TEACHER".equals(actor.get("systemRole"))) {
                System.out.println("Assignment grading: DENIED - Only an active class Owner (Teacher) can grade.");return;
            }
            System.out.println("""

                    Assignment grading (Owner)
                    1 List submissions for an assignment
                    2 View a submission
                    3 Grade / regrade a submission
                    0 Back""");
            String choice=read(input,"Grading choice: ");
            if (choice==null || "0".equals(choice)) { return; }
            if (!java.util.Set.of("1","2","3").contains(choice)) { System.out.println("Invalid grading choice");continue; }
            String idInput=read(input,"1".equals(choice) ? "Activity ID (e.g. 201, not Class ID): " : "Submission ID (from option 1): ");
            if (idInput==null) { return; }
            try {
                long id=Long.parseLong(idInput.strip());
                if ("1".equals(choice)) {
                    var result=submissions.listSubmissionsForGrading(token,id);
                    System.out.println("List submissions: "+gradingStatus(result));
                    if ("OK".equals(result.get("status"))) {
                        var rows=(java.util.List<?>)result.get("submissions");
                        if (rows.isEmpty()) { System.out.println("No submitted attempts for this assignment yet."); }
                        for (var value:rows) {
                            var row=(Map<?,?>)value;
                            System.out.println("Submission ID: "+row.get("submission_id")+", Recipient ID: "+row.get("recipient_id")
                                    +", Student ID: "+row.get("student_id")+" ("+row.get("full_name")+"), attempt="+row.get("attempt_number")
                                    +", status="+row.get("status")+", score="+(row.get("score")==null ? "(ungraded)" : row.get("score"))
                                    +"/"+row.get("max_score"));
                        }
                    }
                } else if ("2".equals(choice)) {
                    var result=submissions.getSubmissionForGrading(token,id);
                    System.out.println("View submission: "+gradingStatus(result));
                    if ("OK".equals(result.get("status"))) {
                        ((Map<?,?>)result.get("submission")).forEach((key,value) -> System.out.println(key+": "+(value==null ? "(none)" : value)));
                    }
                } else {
                    var access=submissions.checkGradeSubmission(token,id);
                    if (!"OK".equals(access.get("status"))) {
                        System.out.println("Grade submission: "+gradingStatus(access));continue;
                    }
                    String score=read(input,"Score (0.."+access.get("maxScore")+", up to 2 decimal places): ");
                    if (score==null) { return; }
                    String feedback=read(input,"Feedback (optional; blank=none, replaces previous feedback): ");
                    if (feedback==null) { return; }
                    var result=submissions.gradeSubmission(token,id,score,feedback);
                    System.out.println("Grade submission: "+gradingStatus(result));
                    if ("OK".equals(result.get("status"))) {
                        System.out.println("Submission ID: "+result.get("submissionId")+", status=GRADED, score="+result.get("score")
                                +", feedback="+(result.get("feedback")==null ? "(none)" : result.get("feedback")));
                    }
                }
            } catch (NumberFormatException error) { System.out.println("Invalid ID. Use Activity ID for list, Submission ID for view/grade."); }
        }
    }

    private static void resultsMenu(BufferedReader input,SubmissionService submissions,ActivityService activities,AuthService auth,String token)
            throws IOException,SQLException {
        while (true) {
            var actor=auth.current(token);
            if (!"OK".equals(actor.get("status")) || !java.util.Set.of("STUDENT","TEACHER").contains(String.valueOf(actor.get("systemRole")))) {
                System.out.println("Results: DENIED - Sign in as an active Student or Teacher.");return;
            }
            System.out.println("""

                    Results / submission status
                    1 My attempts and grades (Student)
                    2 View my submission (Student)
                    3 Class submission status (Owner / Co-owner)
                    0 Back""");
            String choice=read(input,"Results choice: ");
            if (choice==null || "0".equals(choice)) { return; }
            if (!java.util.Set.of("1","2","3").contains(choice)) { System.out.println("Invalid results choice");continue; }
            if (("1".equals(choice) || "2".equals(choice)) && !"STUDENT".equals(actor.get("systemRole"))) {
                System.out.println("My results: DENIED - This personal view requires a Student account.");continue;
            }
            if ("1".equals(choice)) {
                var result=submissions.getMyGrades(token);
                System.out.println("My attempts: "+resultsStatus(result));
                if ("OK".equals(result.get("status"))) {
                    var grades=(java.util.List<?>)result.get("grades");
                    if (grades.isEmpty()) { System.out.println("No submitted attempts available in your active classes."); }
                    for (var value:grades) {
                        var row=(Map<?,?>)value;
                        System.out.println("Submission ID: "+row.get("submission_id")+", Activity ID: "+row.get("activity_id")
                                +", Class ID: "+row.get("class_id")+", attempt="+row.get("attempt_number")+", status="+row.get("status")
                                +", score="+(row.get("score")==null ? "(ungraded)" : row.get("score"))+"/"+row.get("max_score")
                                +", late="+row.get("is_late"));
                        System.out.println("Feedback: "+(row.get("feedback")==null ? "(none)" : row.get("feedback")));
                    }
                }
                continue;
            }
            String idInput=read(input,"2".equals(choice) ? "Submission ID (from option 1): " : "Activity ID (e.g. 201, not Class ID): ");
            if (idInput==null) { return; }
            try {
                long id=Long.parseLong(idInput.strip());
                if ("2".equals(choice)) {
                    var result=submissions.getSubmission(token,id);
                    System.out.println("My submission: "+resultsStatus(result));
                    if ("OK".equals(result.get("status"))) {
                        ((Map<?,?>)result.get("submission")).forEach((key,value) -> System.out.println(key+": "+(value==null ? "(none)" : value)));
                    }
                } else {
                    var result=activities.getSubmissionStatus(token,id);
                    System.out.println("Class submission status: "+resultsStatus(result));
                    if ("OK".equals(result.get("status"))) {
                        System.out.println("Activity ID: "+id+", Class ID: "+result.get("classId")+", "+result.get("title"));
                        System.out.println("Submitted Student IDs: "+result.get("submittedStudentIds"));
                        System.out.println("Missing Student IDs: "+result.get("missingStudentIds"));
                        if (((java.util.List<?>)result.get("students")).isEmpty()) { System.out.println("No assigned recipients."); }
                        for (var value:(java.util.List<?>)result.get("students")) {
                            var row=(Map<?,?>)value;
                            System.out.println("Student ID: "+row.get("studentId")+" ("+row.get("fullName")+") -> "+row.get("submissionStatus"));
                        }
                    }
                }
            } catch (NumberFormatException error) { System.out.println("Invalid ID. Use Submission ID for personal detail, Activity ID for class status."); }
        }
    }

    private static void dclMenu(BufferedReader input,DclService dcl,PermissionService permissions,String token)
            throws IOException,SQLException {
        while (true) {
            if (!"OK".equals(permissions.checkAdmin(token).get("status"))) {
                System.out.println("PostgreSQL permissions demo: DENIED - Requires an active application Admin.");return;
            }
            System.out.println("""

                    PostgreSQL permissions demo (dedicated _test DB)
                    1 Inspect application DB role and public view columns
                    2 DB Student reads granted v_public_users
                    3 DB Student tries reading quiz_options answer keys
                    4 DB Student tries reading users.password_hash
                    5 DB Student tries UPDATE users (zero-row probe)
                    6 REVOKE DB Student SELECT on public users view
                    7 GRANT DB Student SELECT on public users view
                    0 Back""");
            String choice=read(input,"DCL choice: ");if (choice==null || "0".equals(choice)) { return; }
            try {
                if ("1".equals(choice)) {
                    var role=dcl.applicationRole();
                    System.out.println("Application DB user: "+role.get("username")+", superuser="+role.get("isSuperuser")+", createRole="+role.get("canCreateRoles"));
                    System.out.println("Public view columns: "+dcl.publicViewColumns());
                } else if ("6".equals(choice) || "7".equals(choice)) {
                    var result="6".equals(choice) ? dcl.revokePublicUsersSelect() : dcl.grantPublicUsersSelect();
                    System.out.println(("6".equals(choice) ? "REVOKE" : "GRANT")+": "+result.get("status")+" (only the dedicated DB Student view privilege)");
                } else if (java.util.Set.of("2","3","4","5").contains(choice)) {
                    String sql=switch(choice) {
                        case "2" -> "SELECT count(*) FROM v_public_users";
                        case "3" -> "SELECT is_correct FROM quiz_options";
                        case "4" -> "SELECT password_hash FROM users";
                        default -> "UPDATE users SET full_name=full_name WHERE false";
                    };
                    var result=dcl.executeAs("db_student_login",sql);
                    System.out.println("DB Student probe: "+result.get("status")+", SQLState="+result.get("sqlState")
                            +", stage="+result.get("stage")+", DB user="+result.get("username")
                            +(result.containsKey("value") ? ", count="+result.get("value") : ""));
                    if ("DENIED".equals(result.get("status"))) {
                        System.out.println("Reason: PostgreSQL has not granted this DB Student permission for the selected object/action.");
                    } else if ("ERROR".equals(result.get("status"))) {
                        System.out.println("Reason: DCL connection or object setup failed; this is not a successful permission-denial test.");
                    }
                } else { System.out.println("Invalid DCL choice"); }
            } catch(IllegalArgumentException error) {
                System.out.println("DCL setup/input: "+error.getMessage()+". Load the matching test/DCL environment; bootstrap only on a dedicated _test DB.");
            } catch(SQLException error) { System.out.println("DCL operation failed; SQLState="+error.getSQLState()+". Check dedicated role/view setup."); }
        }
    }

    private static void reportMenu(BufferedReader input,ReportService reports,AuthService auth,String token)
            throws IOException,SQLException {
        while (true) {
            var actor=auth.current(token);
            if (!"OK".equals(actor.get("status")) || !java.util.Set.of("TEACHER","STUDENT").contains(String.valueOf(actor.get("systemRole")))) {
                System.out.println("Reports: DENIED - Sign in as an active Teacher Owner or Student.");return;
            }
            System.out.println("\nReports / SQL queries");
            for (var definition:reports.definitions()) { System.out.println(definition.option()+" "+definition.label()); }
            System.out.println("0 Back");
            String choice=read(input,"Report choice: ");if (choice==null || "0".equals(choice)) { return; }
            ReportService.Definition selected=null;
            for (var definition:reports.definitions()) { if (String.valueOf(definition.option()).equals(choice)) { selected=definition;break; } }
            if (selected==null) { System.out.println("Invalid report choice");continue; }
            var scope=selected.scope();
            if ((scope==ReportService.Scope.ACTIVITY_OWNER || scope==ReportService.Scope.CLASS_OWNER) && !"TEACHER".equals(actor.get("systemRole"))) {
                System.out.println("Report: DENIED - Grade reports require the class Owner (Teacher); Co-owner cannot read other Students' grades.");continue;
            }
            if (scope==ReportService.Scope.STUDENT && !"STUDENT".equals(actor.get("systemRole"))) {
                System.out.println("Report: DENIED - This personal report requires a Student account.");continue;
            }
            long id=0;
            if (scope.name().startsWith("ACTIVITY") || scope.name().startsWith("CLASS")) {
                String inputId=read(input,scope.name().startsWith("ACTIVITY") ? "Activity ID (not Class ID): " : "Class ID: ");
                if (inputId==null) { return; }
                try { id=Long.parseLong(inputId.strip()); }
                catch (NumberFormatException error) { System.out.println("Invalid report ID. Use a positive Class/Activity ID matching the prompt.");continue; }
            }
            var result=reports.run(token,selected.name(),id);
            if ("OK".equals(result.get("status"))) {
                System.out.println("\nSQL query:");
                System.out.println(result.get("sql")+";");
                System.out.println("Parameters (in ? order): "+result.get("parameters"));
                System.out.println("\nResults:");
            }
            System.out.println("Report: "+reportStatus(result));
            if ("OK".equals(result.get("status"))) {
                if (result.containsKey("average")) {
                    System.out.println(result.get("average")==null ? "Average: (no graded submissions)"
                            : "Average: "+reportValue(result.get("average"))+", graded Students: "+result.get("gradedStudents"));
                }
                var rows=(java.util.List<?>)result.get("rows");
                if (rows.isEmpty()) { System.out.println("No matching rows."); }
                for (int i=0;i<rows.size();i++) {
                    var row=(Map<?,?>)rows.get(i);var fields=new java.util.ArrayList<String>();
                    row.forEach((key,value) -> fields.add(key+"="+reportValue(value)));
                    System.out.println("Row "+(i+1)+": "+String.join(", ",fields));
                }
            }
        }
    }

    private static String reportValue(Object value) {
        return value==null ? "(none)" : value instanceof java.math.BigDecimal decimal ? decimal.stripTrailingZeros().toPlainString() : value.toString();
    }

    private static String reportStatus(Map<String,Object> result) {
        String detail=switch(String.valueOf(result.get("reason"))) {
            case "SESSION_INVALID" -> "Sign in with an active account.";
            case "REPORT_VIEWER_REQUIRED" -> "Requires an active Teacher Owner or Student.";
            case "STUDENT_REQUIRED" -> "This report is personal to a Student account.";
            case "OWNER_REQUIRED", "NOT_CLASS_OWNER" -> "Only this class Owner (Teacher) can read class grade reports.";
            case "NOT_CLASS_MANAGER" -> "Only this class Owner or ACTIVE Co-owner can read its status reports.";
            case "NOT_CLASS_READER" -> "Requires this class Owner or ACTIVE Student membership.";
            case "DOCUMENT_MANAGER_REQUIRED" -> "Requires an active Owner/Co-owner role in at least one active class.";
            case "CLASS_DISABLED" -> "This class is disabled.";
            case "ACTIVITY_NOT_READY" -> "This report requires a PUBLISHED/CLOSED activity.";
            case "CLASS_NOT_FOUND" -> "Class not found.";
            case "ACTIVITY_NOT_FOUND" -> "Activity not found. Use Activity ID, not Class ID.";
            case "INVALID_ID" -> "Enter a positive Class/Activity ID.";
            case "UNKNOWN_REPORT" -> "Unknown report. Select a report from the menu.";
            default -> null;
        };
        return result.get("status")+(detail==null ? "" : " - "+detail);
    }

    private static void documentMenu(BufferedReader input,DocumentService documents,AuthService auth,String token)
            throws IOException,SQLException {
        while (true) {
            var actor=auth.current(token);
            if (!"OK".equals(actor.get("status")) || !java.util.Set.of("TEACHER","STUDENT").contains(String.valueOf(actor.get("systemRole")))) {
                System.out.println("Documents: DENIED - Sign in as an active class Owner or Student member.");return;
            }
            System.out.println("""

                    Class documents
                    1 Create document (Owner / Co-owner)
                    2 Share document with a class (Owner / Co-owner)
                    3 List class documents
                    4 Unshare document from a class (Owner / Co-owner)
                    5 My created documents (Owner / Co-owner)
                    0 Back""");
            String choice=read(input,"Document choice: ");
            if (choice==null || "0".equals(choice)) { return; }
            if ("1".equals(choice)) {
                var access=documents.checkCreateDocument(token);
                if (!"OK".equals(access.get("status"))) { System.out.println("Create document: "+documentStatus(access));continue; }
                String title=read(input,"Document title: ");if (title==null) { return; }
                String url=read(input,"Demo file URL (e.g. demo://notes.pdf; no upload/download): ");if (url==null) { return; }
                var result=documents.createDocument(token,title,url);
                System.out.println("Create document: "+documentStatus(result)+(result.containsKey("documentId") ? ", documentId="+result.get("documentId") : ""));
                if ("OK".equals(result.get("status"))) { System.out.println("Use option 2 to share this document with a class."); }
                continue;
            }
            if ("5".equals(choice)) {
                var result=documents.listMyDocuments(token);System.out.println("My documents: "+documentStatus(result));
                if ("OK".equals(result.get("status"))) { printDocuments((java.util.List<?>)result.get("documents")); }continue;
            }
            if (!java.util.Set.of("2","3","4").contains(choice)) { System.out.println("Invalid document choice");continue; }
            String classInput=read(input,"Class ID: ");if (classInput==null) { return; }
            try {
                long classId=Long.parseLong(classInput.strip());
                if ("3".equals(choice)) {
                    var result=documents.listClassDocuments(token,classId);
                    System.out.println("Class documents: "+documentStatus(result));
                    if ("OK".equals(result.get("status"))) { printDocuments((java.util.List<?>)result.get("documents")); }continue;
                }
                var access=documents.checkManageClass(token,classId);
                if (!"OK".equals(access.get("status"))) { System.out.println("Document sharing: "+documentStatus(access));continue; }
                if ("4".equals(choice)) {
                    var current=documents.listClassDocuments(token,classId);
                    if (!"OK".equals(current.get("status"))) { System.out.println("Document sharing: "+documentStatus(current));continue; }
                    var shared=(java.util.List<?>)current.get("documents");printDocuments(shared);
                    if (shared.isEmpty()) { continue; }
                }
                String documentInput=read(input,"Document ID (from Create / My created / class document lists): ");if (documentInput==null) { return; }
                long documentId=Long.parseLong(documentInput.strip());
                var result="2".equals(choice) ? documents.shareDocument(token,classId,documentId) : documents.unshareDocument(token,classId,documentId);
                System.out.println(("2".equals(choice) ? "Share document: " : "Unshare document: ")+documentStatus(result));
                if ("4".equals(choice) && "OK".equals(result.get("status"))) { System.out.println("Class link removed. Document and links in other classes were kept."); }
            } catch (NumberFormatException error) { System.out.println("Invalid ID. Use Class ID or Document ID matching the prompt."); }
        }
    }

    private static void printDocuments(java.util.List<?> items) {
        if (items.isEmpty()) { System.out.println("No documents available."); }
        for (var value:items) {
            var document=(Map<?,?>)value;
            System.out.println("Document ID: "+document.get("documentId")+", "+document.get("title")+", createdBy="+document.get("createdBy"));
            System.out.println("URL: "+document.get("fileUrl"));
        }
    }

    private static String documentStatus(Map<String,Object> result) {
        String detail=switch (String.valueOf(result.get("reason"))) {
            case "SESSION_INVALID" -> "Sign in with an active account.";
            case "DOCUMENT_MANAGER_REQUIRED" -> "Requires an active Owner/Co-owner role in at least one active class.";
            case "NOT_CLASS_MANAGER" -> "Only this class Owner or ACTIVE Co-owner can share/unshare documents.";
            case "NOT_CLASS_READER" -> "Requires this class Owner or ACTIVE Student membership.";
            case "CLASS_DISABLED" -> "This class is disabled.";
            case "CLASS_NOT_FOUND" -> "Class not found.";
            case "INVALID_ID" -> "Enter a positive ID.";
            case "INVALID_DOCUMENT" -> "Enter a nonempty title (up to 200 characters) and a nonempty demo URL.";
            case "DOCUMENT_NOT_FOUND" -> "Document not found.";
            case "DOCUMENT_NOT_ACCESSIBLE" -> "Share your own document or one visible in an active class you can read.";
            case "DOCUMENT_ALREADY_SHARED" -> "This document is already shared with the class; no duplicate link was added.";
            case "DOCUMENT_LINK_NOT_FOUND" -> "This document is not shared with this class.";
            case "ACCESS_CHANGED" -> "Your class/account permissions changed. Check access and try again.";
            default -> null;
        };
        return result.get("status")+(detail==null ? "" : " - "+detail);
    }

    private static void quizMenu(BufferedReader input,QuizService quizzes,ActivityService activities,SubmissionService submissions,AuthService auth,String token)
            throws IOException,SQLException {
        while (true) {
            var actor=auth.current(token);
            if (!"OK".equals(actor.get("status")) || !java.util.Set.of("TEACHER","STUDENT").contains(String.valueOf(actor.get("systemRole")))) {
                System.out.println("Quizzes: DENIED - Sign in as an active Teacher Owner or assigned Student.");return;
            }
            System.out.println("""

                    Quizzes / questions
                    1 Create quiz draft (Owner)
                    2 View quiz
                    3 Add question (Owner)
                    4 Edit question (Owner)
                    5 Delete question (Owner)
                    6 Add option (Owner)
                    7 Edit option (Owner)
                    8 Delete option (Owner)
                    9 Assign and publish (Owner)
                    10 My assigned quizzes (Student)
                    11 Take / submit quiz (Student)
                    0 Back""");
            String choice=read(input,"Quiz choice: ");
            if (choice==null || "0".equals(choice)) { return; }
            if (!java.util.Set.of("1","2","3","4","5","6","7","8","9","10","11").contains(choice)) { System.out.println("Invalid quiz choice");continue; }
            if ("11".equals(choice)) {
                if (!"STUDENT".equals(actor.get("systemRole"))) {
                    System.out.println("Take quiz: DENIED - Only an active assigned Student can submit a Quiz.");continue;
                }
                takeQuiz(input,quizzes,submissions,token);continue;
            }
            if ("10".equals(choice)) {
                var result=quizzes.listAssignedQuizzes(token);
                System.out.println("Assigned quizzes: "+quizStatus(result));
                if ("OK".equals(result.get("status"))) {
                    var list=(java.util.List<?>)result.get("quizzes");
                    if (list.isEmpty()) { System.out.println("No assigned quizzes available."); }
                    for (var value:list) {
                        var row=(Map<?,?>)value;
                        System.out.println("Activity ID: "+row.get("activityId")+", Class ID: "+row.get("classId")+", Recipient ID: "+row.get("recipientId")
                                +", "+row.get("title")+", status="+row.get("activityStatus"));
                    }
                }
                continue;
            }
            if (!"2".equals(choice) && !"TEACHER".equals(actor.get("systemRole"))) {
                System.out.println("Quiz authoring: DENIED - Only the class Owner (Teacher) can create/edit/publish; Co-owner cannot.");continue;
            }
            String prompt=switch (choice) {
                case "1" -> "Class ID: ";
                case "4","5","6" -> "Question ID (from View quiz): ";
                case "7","8" -> "Option ID (from View quiz): ";
                default -> "Activity ID (Quiz ID): ";
            };
            String idInput=read(input,prompt);if (idInput==null) { return; }
            try {
                long id=Long.parseLong(idInput.strip());
                if ("2".equals(choice)) {
                    var result=quizzes.viewQuiz(token,id);System.out.println("View quiz: "+quizStatus(result));
                    if ("OK".equals(result.get("status"))) {
                        System.out.println("Activity ID: "+id+", Class ID: "+result.get("classId")+", "+result.get("title")
                                +", status="+result.get("activityStatus")+", maxScore="+result.get("maxScore")+", deadline="+result.get("deadline"));
                        var questions=(java.util.List<?>)result.get("questions");
                        if (questions.isEmpty()) { System.out.println("No questions yet."); }
                        for (var value:questions) {
                            var q=(Map<?,?>)value;
                            System.out.println("Question ID: "+q.get("questionId")+", "+q.get("questionText")+", points="+q.get("points"));
                            for (var optionValue:(java.util.List<?>)q.get("options")) {
                                var option=(Map<?,?>)optionValue;
                                System.out.println("  Option ID: "+option.get("optionId")+", "+option.get("optionText")
                                        +(option.containsKey("isCorrect") ? ", correct="+option.get("isCorrect") : ""));
                            }
                        }
                    }
                    continue;
                }
                var access=switch (choice) {
                    case "1" -> activities.checkCreateAssignment(token,id);
                    case "3","9" -> quizzes.checkDraft(token,id);
                    case "4","5","6" -> quizzes.checkQuestionChange(token,id);
                    default -> quizzes.checkOptionChange(token,id);
                };
                if (!"OK".equals(access.get("status"))) { System.out.println("Quiz action: "+quizStatus(access));continue; }
                if ("1".equals(choice)) {
                    var fields=readAssignmentFields(input,false);if (fields==null) { return; }
                    var result=activities.createQuiz(token,id,fields);
                    System.out.println("Create quiz: "+quizStatus(result)
                            +("OK".equals(result.get("status")) ? ", activityId="+result.get("activityId")+", activityStatus=DRAFT" : ""));
                } else if ("3".equals(choice) || "4".equals(choice)) {
                    String text=read(input,"Question text (replacement when editing): ");if (text==null) { return; }
                    String points=read(input,"Points (>=0, up to 2 decimal places): ");if (points==null) { return; }
                    var result="3".equals(choice) ? quizzes.addQuestion(token,id,text,points) : quizzes.updateQuestion(token,id,text,points);
                    System.out.println("Save question: "+quizStatus(result)+(result.containsKey("questionId") ? ", questionId="+result.get("questionId") : ""));
                } else if ("5".equals(choice)) {
                    System.out.println("Delete question: "+quizStatus(quizzes.deleteQuestion(token,id)));
                } else if ("6".equals(choice) || "7".equals(choice)) {
                    String text=read(input,"Option text (replacement when editing): ");if (text==null) { return; }
                    Boolean correct=readCorrectOption(input);if (correct==null) { return; }
                    var result="6".equals(choice) ? quizzes.addOption(token,id,text,correct) : quizzes.updateOption(token,id,text,correct);
                    System.out.println("Save option: "+quizStatus(result)+(result.containsKey("optionId") ? ", optionId="+result.get("optionId") : ""));
                } else if ("8".equals(choice)) {
                    System.out.println("Delete option: "+quizStatus(quizzes.deleteOption(token,id)));
                } else {
                    var eligible=activities.listAssignableStudents(token,id);
                    if (!"OK".equals(eligible.get("status"))) { System.out.println("Publish quiz: "+quizStatus(eligible));continue; }
                    if (((java.util.List<?>)eligible.get("studentIds")).isEmpty()) { System.out.println("Publish quiz: INVALID - No active Student members available.");continue; }
                    System.out.println("Eligible Students:");
                    for (var value:(java.util.List<?>)eligible.get("students")) {
                        var student=(Map<?,?>)value;System.out.println(student.get("userId")+" "+student.get("fullName"));
                    }
                    System.out.println("0 Assign to all eligible Students shown above");
                    String selected=read(input,"Student user IDs (e.g. 4,5; 0=all eligible): ");if (selected==null) { return; }
                    java.util.List<Long> ids;
                    try { ids=parseStudentRecipients(selected,(java.util.List<?>)eligible.get("studentIds")); }
                    catch (NumberFormatException error) {
                        System.out.println("Invalid selection. Enter 0 alone for all eligible Students, or comma-separated positive IDs.");continue;
                    }
                    if ("0".equals(selected.strip())) { System.out.println("Selected all eligible Students: "+ids); }
                    var result=activities.publishActivity(token,id,ids);
                    System.out.println("Publish quiz: "+quizStatus(result)
                            +("OK".equals(result.get("status")) ? ", activityStatus=PUBLISHED, recipients="+result.get("studentIds") : ""));
                }
            } catch (NumberFormatException error) { System.out.println("Invalid ID. Use Class/Activity/Question/Option ID matching the prompt."); }
            catch (DateTimeParseException error) { System.out.println("Invalid date. Use yyyy-MM-dd HH:mm (UTC+07) or ISO offset."); }
        }
    }

    private static void takeQuiz(BufferedReader input,QuizService quizzes,SubmissionService submissions,String token)
            throws IOException,SQLException {
        String recipientInput=read(input,"Recipient ID (from option 10, not Activity ID): ");
        if (recipientInput==null) { return; }
        long recipientId;
        try { recipientId=Long.parseLong(recipientInput.strip()); }
        catch (NumberFormatException error) { System.out.println("Invalid Recipient ID. Use option 10 to find your assigned Quiz.");return; }
        var access=submissions.checkSubmitQuiz(token,recipientId);
        if (!"OK".equals(access.get("status"))) { System.out.println("Take quiz: "+quizSubmissionStatus(access));return; }
        var quiz=quizzes.viewQuiz(token,((Number)access.get("activityId")).longValue());
        if (!"OK".equals(quiz.get("status"))) { System.out.println("Take quiz: "+quizSubmissionStatus(quiz));return; }
        System.out.println("Quiz: "+quiz.get("title")+", maxScore="+quiz.get("maxScore"));
        var answers=new java.util.LinkedHashMap<Long,Long>();var questions=(java.util.List<?>)quiz.get("questions");
        for (var value:questions) {
            var question=(Map<?,?>)value;
            System.out.println("Question ID: "+question.get("questionId")+", "+question.get("questionText")+", points="+question.get("points"));
            var options=(java.util.List<?>)question.get("options");
            for (var optionValue:options) {
                var option=(Map<?,?>)optionValue;
                System.out.println("Option ID: "+option.get("optionId")+", "+option.get("optionText"));
            }
            while (true) {
                String selected=read(input,"Option ID (Enter/0=skip, q=cancel attempt): ");
                if (selected==null || "q".equalsIgnoreCase(selected.strip())) { System.out.println("Quiz attempt cancelled; no submission saved.");return; }
                if (selected.isBlank() || "0".equals(selected.strip())) { break; }
                try {
                    long optionId=Long.parseLong(selected.strip());
                    boolean present=options.stream().anyMatch(o -> ((Number)((Map<?,?>)o).get("optionId")).longValue()==optionId);
                    if (!present) { System.out.println("Invalid option for this question. Choose an Option ID shown above.");continue; }
                    answers.put(((Number)question.get("questionId")).longValue(),optionId);break;
                } catch (NumberFormatException error) { System.out.println("Invalid Option ID. Use an ID shown above, Enter/0 to skip or q to cancel."); }
            }
        }
        System.out.println("Answered "+answers.size()+"/"+questions.size()+" questions. Skipped questions score 0.");
        while (true) {
            System.out.println("1 Submit attempt\n0 Cancel");
            String choice=read(input,"Submit choice: ");
            if (choice==null || "0".equals(choice)) { System.out.println("Quiz attempt cancelled; no submission saved.");return; }
            if (!"1".equals(choice)) { System.out.println("Choose 1 to submit or 0 to cancel.");continue; }
            var result=submissions.submitQuiz(token,recipientId,answers);
            System.out.println("Submit quiz: "+quizSubmissionStatus(result));
            if ("OK".equals(result.get("status"))) {
                System.out.println("Submission ID: "+result.get("submissionId")+", attempt: "+result.get("attemptNumber")
                        +", status=GRADED, score="+result.get("score")+"/"+result.get("maxScore")
                        +", submittedAt="+result.get("submittedAt")+", late="+result.get("isLate"));
            }
            return;
        }
    }

    private static String quizSubmissionStatus(Map<String,Object> result) {
        String detail=switch (String.valueOf(result.get("reason"))) {
            case "NOT_YOUR_QUIZ" -> "This Quiz recipient belongs to another Student; Co-owner cannot submit for them.";
            case "INVALID_RECIPIENT_ID" -> "Use a positive Recipient ID from option 10.";
            case "RECIPIENT_NOT_FOUND" -> "Recipient not found. Use Recipient ID, not Activity ID.";
            case "ACTIVITY_CLOSED" -> "This Quiz is CLOSED and no longer accepts submissions.";
            case "NOT_PUBLISHED" -> "Only PUBLISHED quizzes accept submissions.";
            case "INVALID_ANSWERS", "INVALID_ANSWER_ID", "DUPLICATE_QUESTION" -> "Supply one valid option per answered question. No attempt was saved.";
            case "QUESTION_NOT_IN_QUIZ" -> "An answer belongs to another Quiz. The entire attempt was rolled back.";
            case "OPTION_NOT_IN_QUESTION" -> "An option does not belong to its question. The entire attempt was rolled back.";
            case "QUIZ_INVALID_STRUCTURE" -> "Quiz questions, correct options or point total are invalid. Ask the Owner to check the Quiz.";
            case "MEMBERSHIP_INACTIVE" -> "You need ACTIVE membership in this class.";
            case "ACCOUNT_INACTIVE" -> "Sign in again with an active Student account.";
            default -> null;
        };
        return detail==null ? quizStatus(result) : result.get("status")+" - "+detail;
    }

    private static java.util.List<Long> parseStudentRecipients(String selected,java.util.List<?> eligibleIds) {
        if ("0".equals(selected.strip())) {
            return eligibleIds.stream().map(value -> ((Number)value).longValue()).toList();
        }
        var ids=new java.util.ArrayList<Long>();
        for (String value:selected.split(",",-1)) {
            long id=Long.parseLong(value.strip());
            if (id<=0) { throw new NumberFormatException("Student IDs must be positive; 0 is a standalone shortcut"); }
            ids.add(id);
        }
        return ids;
    }

    private static Boolean readCorrectOption(BufferedReader input) throws IOException {
        while (true) {
            System.out.println("""
                    Is this option correct?
                    1 Yes
                    2 No
                    0 Cancel""");
            String choice=read(input,"Correct option choice: ");
            if (choice==null || "0".equals(choice)) { return null; }
            if ("1".equals(choice)) { return true; }
            if ("2".equals(choice)) { return false; }
            System.out.println("Choose 1 or 2.");
        }
    }

    private static String quizStatus(Map<String,Object> result) {
        String detail=switch (String.valueOf(result.get("reason"))) {
            case "SESSION_INVALID" -> "Sign in with an active account.";
            case "NOT_QUIZ" -> "This activity is not a Quiz.";
            case "NOT_DRAFT" -> "Only DRAFT quizzes can be edited or published. Published/closed questions and options are immutable.";
            case "QUESTION_NOT_FOUND" -> "Question not found. Use Question ID from View quiz.";
            case "OPTION_NOT_FOUND" -> "Option not found. Use Option ID from View quiz.";
            case "INVALID_QUESTION" -> "Enter nonempty question text and points >=0 with up to 2 decimal places.";
            case "INVALID_OPTION" -> "Enter nonempty option text and an explicit Yes/No choice.";
            case "QUIZ_EMPTY" -> "Add at least one question before publishing.";
            case "QUIZ_ONE_CORRECT_REQUIRED" -> "Every question must have exactly one correct option. No changes were saved.";
            case "QUIZ_POINTS_MISMATCH" -> "Question points total "+result.get("totalPoints")+" must equal maxScore "+result.get("maxScore")+". No changes were saved.";
            case "QUIZ_NOT_ASSIGNED_OR_NOT_OWNER" -> "Only the Owner or an assigned ACTIVE Student can view this quiz; Students cannot view drafts.";
            case "QUIZ_VIEWER_REQUIRED" -> "Requires a Teacher Owner or assigned Student.";
            case "STUDENT_REQUIRED" -> "This list requires an active Student account.";
            default -> null;
        };
        return detail==null ? publishStatus(result) : result.get("status")+" - "+detail;
    }

    private static String resultsStatus(Map<String,Object> result) {
        String detail=switch (String.valueOf(result.get("reason"))) {
            case "SESSION_INVALID", "ACCOUNT_INACTIVE" -> "Sign in again with an active account.";
            case "CLASS_MANAGER_REQUIRED", "NOT_CLASS_MANAGER" -> "Only the Owner or an ACTIVE Co-owner of this class can view its submission status.";
            case "NOT_YOUR_SUBMISSION" -> "You can only view your own submissions, including when you are a Co-owner.";
            case "SUBMISSION_NOT_FOUND" -> "Submission not found. Use Submission ID from your attempts list.";
            case "INVALID_SUBMISSION_ID", "INVALID_ID" -> "Enter a positive ID from the matching list.";
            case "ACTIVITY_NOT_FOUND" -> "Activity not found. Use Activity ID, not Class ID.";
            case "ACTIVITY_NOT_READY" -> "Results are available for PUBLISHED/CLOSED activities.";
            case "SUBMISSION_NOT_READY" -> "This attempt has not been submitted yet.";
            default -> null;
        };
        return detail==null ? submissionStatus(result) : result.get("status")+" - "+detail;
    }

    private static String gradingStatus(Map<String,Object> result) {
        String detail=switch (String.valueOf(result.get("reason"))) {
            case "SESSION_INVALID" -> "Sign in with an active Teacher account owning the class.";
            case "OWNER_REQUIRED" -> "Only the class Owner (Teacher) can grade; Co-owner/Admin cannot.";
            case "NOT_ASSIGNMENT" -> "Only Assignment submissions use this grading menu; this activity is a Quiz.";
            case "NOT_CLASS_OWNER" -> "You are not the Owner of this class.";
            case "INVALID_ACTIVITY_ID", "INVALID_SUBMISSION_ID" -> "Enter a positive ID from the matching list.";
            case "SUBMISSION_NOT_FOUND" -> "Submission not found. Use Submission ID, not Recipient/Activity ID.";
            case "ACTIVITY_NOT_FOUND" -> "Activity not found. Use Activity ID, not Class ID.";
            case "ACTIVITY_NOT_READY" -> "Only PUBLISHED/CLOSED assignments can be graded.";
            case "SUBMISSION_NOT_READY" -> "Only submitted attempts (SUBMITTED/GRADED with a submission time) can be graded.";
            case "INVALID_SCORE" -> "Enter a number with up to 2 decimal places. Previous grade was kept.";
            case "SCORE_OUT_OF_RANGE" -> "Score must be between 0 and the assignment maximum. Previous grade was kept.";
            default -> null;
        };
        return detail==null ? submissionStatus(result) : result.get("status")+" - "+detail;
    }

    private static String submissionStatus(Map<String,Object> result) {
        String detail=switch (String.valueOf(result.get("reason"))) {
            case "SESSION_INVALID", "ACCOUNT_INACTIVE", "STUDENT_REQUIRED" -> "Sign in with an active Student account.";
            case "INVALID_RECIPIENT_ID" -> "Enter a positive Recipient ID from option 1.";
            case "RECIPIENT_NOT_FOUND" -> "Recipient not found. Use Recipient ID, not Activity/Class ID.";
            case "NOT_YOUR_ASSIGNMENT" -> "This assignment was assigned to another Student.";
            case "CLASS_DISABLED" -> "This class is disabled.";
            case "MEMBERSHIP_INACTIVE" -> "You need ACTIVE membership in this class.";
            case "NOT_ASSIGNMENT" -> "This recipient belongs to a Quiz; use an Assignment recipient.";
            case "ACTIVITY_CLOSED" -> "This assignment is CLOSED and no longer accepts submissions.";
            case "NOT_PUBLISHED" -> "Only PUBLISHED assignments accept submissions.";
            case "EMPTY_SUBMISSION" -> "Enter content or a demo file URL. No submission was saved.";
            case "ACCESS_CHANGED" -> "Access changed. Check your account, class and assignment.";
            default -> null;
        };
        return result.get("status")+(detail==null ? "" : " - "+detail);
    }

    private static String assignmentStatus(Map<String,Object> result) {
        String reason=String.valueOf(result.get("reason"));
        String detail=switch (reason) {
            case "SESSION_INVALID" -> "Sign in with an active account.";
            case "OWNER_REQUIRED" -> "Only the class Owner (Teacher) can do this.";
            case "NOT_CLASS_OWNER" -> "You are not the Owner of this class.";
            case "CLASS_DISABLED" -> "This class is disabled.";
            case "NOT_DRAFT" -> "Only DRAFT assignments can be edited/deleted.";
            case "NOT_ASSIGNMENT" -> "This activity is not an Assignment.";
            case "ACTIVITY_NOT_FOUND" -> "Activity not found.";
            case "CLASS_NOT_FOUND" -> "Class not found.";
            case "INVALID_ID" -> "Enter a positive ID.";
            case "ACCESS_CHANGED" -> "Access is no longer available; check your account/class.";
            default -> "INVALID".equals(result.get("status")) ? "Check title, deadline and max score." : null;
        };
        return result.get("status")+(detail==null ? "" : " - "+detail);
    }

    private static String publishStatus(Map<String,Object> result) {
        String detail=switch (String.valueOf(result.get("reason"))) {
            case "NOT_DRAFT" -> "Only DRAFT assignments can be assigned/published.";
            case "NO_RECIPIENTS" -> "Select at least one Student.";
            case "INVALID_RECIPIENT" -> "Student IDs must be positive integers.";
            case "DUPLICATE_RECIPIENT" -> "Student IDs must not repeat. No changes were saved.";
            case "RECIPIENT_NOT_ACTIVE_MEMBER" -> "Student "+result.get("studentId")
                    +" needs an active Student account and ACTIVE membership in class "+result.get("classId")+". No changes were saved.";
            case "RECIPIENT_EXISTS" -> "Student "+result.get("studentId")+" is already assigned. No changes were saved.";
            default -> null;
        };
        return detail==null ? assignmentStatus(result) : result.get("status")+" - "+detail;
    }

    private static Map<String,Object> readAssignmentFields(BufferedReader input,boolean update) throws IOException {
        String title=read(input,update ? "Title (Enter=keep): " : "Title: ");
        if (title==null) { return null; }
        String description=read(input,update ? "Description (Enter=keep, -=clear): " : "Description (optional): ");
        if (description==null) { return null; }
        String due=read(input,update ? "Deadline (yyyy-MM-dd HH:mm UTC+07, Enter=keep, -=clear): "
                : "Deadline (yyyy-MM-dd HH:mm UTC+07, blank=none): ");
        if (due==null) { return null; }
        String score=read(input,update ? "Max score (Enter=keep): " : "Max score (>0, up to 2 decimal places): ");
        if (score==null) { return null; }
        Map<String,Object> fields=new HashMap<>();
        if (!update || !title.isEmpty()) { fields.put("title",title); }
        if (!update || !description.isEmpty()) { fields.put("description",description.isEmpty() || (update && "-".equals(description)) ? null : description); }
        if (!update || !due.isBlank()) {
            OffsetDateTime deadline=null;
            if (!due.isBlank() && !(update && "-".equals(due.strip()))) {
                String text=due.strip();
                try { deadline=OffsetDateTime.parse(text); }
                catch (DateTimeParseException error) {
                    deadline=LocalDateTime.parse(text,DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT))
                            .atOffset(ZoneOffset.ofHours(7));
                }
            }
            fields.put("deadline",deadline);
        }
        if (!update || !score.isBlank()) { fields.put("maxScore",score.strip()); }
        return fields;
    }

    private static String readJoinPolicy(BufferedReader input) throws IOException {
        while (true) {
            System.out.println("""
                    Join policy
                    1 Open (o) - join immediately
                    2 Approval (a) - requires approval""");
            String choice = read(input, "Policy choice: ");
            if (choice == null) { return null; }
            String policy = switch (choice.strip().toLowerCase(Locale.ROOT)) {
                case "1", "o", "open" -> "OPEN";
                case "2", "a", "approval" -> "APPROVAL";
                default -> null;
            };
            if (policy != null) { return policy; }
            System.out.println("Invalid policy. Choose 1/o or 2/a.");
        }
    }
}
