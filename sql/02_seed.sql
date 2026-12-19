-- LearnClass T02: load once AFTER 01_schema.sql in an empty database.
-- Public demo credentials only; unique salts, PBKDF2-HMAC-SHA256, 210000 iterations.
-- Fixtures use 2030-01-15T12:00:00Z, never the workstation date.
BEGIN;
SET LOCAL search_path TO public, pg_catalog;
DO $$ BEGIN
 IF EXISTS (SELECT 1 FROM users) THEN
  RAISE EXCEPTION 'Seed requires an empty schema; no existing data was deleted';
 END IF;
END $$;
INSERT INTO users(user_id,full_name,email,password_hash,system_role,status) VALUES
(1, 'Demo Admin', 'admin@test.local', 'pbkdf2_sha256$210000$IbUsZVThsrtg0+5PEAhjLw==$hiFFLXj8XhASbKmB8X2iARCNBsluud+TTOoNTR7In4A=', 'ADMIN', 'ACTIVE'),
(2, 'Owner A', 'owner.a@test.local', 'pbkdf2_sha256$210000$9GTYl9Ps7QvwGmX9tV9kJA==$frxLBUQG9aYdJJ8HjdYlHf20Z5Dm+/48baHSYesnxfg=', 'TEACHER', 'ACTIVE'),
(3, 'Owner B', 'owner.b@test.local', 'pbkdf2_sha256$210000$s+H1hYuVFpluG6ov38QHFQ==$pkZ49NXjZ6uwvNpQCYEeuyZzXBDI2iTq/DpvKODINFE=', 'TEACHER', 'ACTIVE'),
(4, 'Student Member', 'member@test.local', 'pbkdf2_sha256$210000$LX8aTHL0RsydCCBxHXRScA==$wD5pmg/UHoOnKxKCmSM2rfkpovZvvL1U+MnCS9CE/EM=', 'STUDENT', 'ACTIVE'),
(5, 'Student Co-owner', 'coowner@test.local', 'pbkdf2_sha256$210000$fCO2z5nCl694xp4eT+zKdQ==$8fubHfCklwteDw7lJlOxTzkjsEbOyTCYUMa4Xg8BPZY=', 'STUDENT', 'ACTIVE'),
(6, 'Student Pending', 'pending@test.local', 'pbkdf2_sha256$210000$nN+qez3NYESFOHkM0Rcb7Q==$5EU3hYvJjUPgrsZvQplCJhDgkLiQ7+wJkyeS8naSB5I=', 'STUDENT', 'ACTIVE'),
(7, 'Student Blocked', 'blocked@test.local', 'pbkdf2_sha256$210000$D5hslinJ/iAQw2iKOVLsdA==$ARvjZK0p8iT9szeRkFOWZ94JjM6MOccBeYWI246KLTI=', 'STUDENT', 'BLOCKED'),
(8, 'Student Outsider', 'outsider@test.local', 'pbkdf2_sha256$210000$hEs4dBB7UopJ6cLQNz8apw==$nxhSdwcMyUuDJ6L2vb+3IX46zOIeokAm39h6xxemwKA=', 'STUDENT', 'ACTIVE');
INSERT INTO classes(class_id,owner_id,class_name,description,join_code,join_policy,status) VALUES
(101,2,'Class A','Owner A; scoped co-owner','A101','APPROVAL','ACTIVE'),
(102,3,'Class B','Owner B; ordinary membership for user 5','B102','APPROVAL','ACTIVE'),
(103,2,'Class OPEN','Immediate membership','OPEN103','OPEN','ACTIVE'),
(104,2,'Class OFF','Disabled class','OFF104','APPROVAL','DISABLED');
INSERT INTO class_members(class_id,user_id,class_role,status,requested_at,joined_at) VALUES
(101,4,'MEMBER','ACTIVE','2030-01-10T10:00:00Z','2030-01-10T11:00:00Z'),
(101,5,'CO_OWNER','ACTIVE','2030-01-10T10:00:00Z','2030-01-10T11:00:00Z'),
(102,5,'MEMBER','ACTIVE','2030-01-10T10:00:00Z','2030-01-10T11:00:00Z'),
(101,6,'MEMBER','PENDING','2030-01-15T10:00:00Z',NULL),
(101,7,'MEMBER','ACTIVE','2030-01-10T10:00:00Z','2030-01-10T11:00:00Z'),
(102,8,'MEMBER','ACTIVE','2030-01-10T10:00:00Z','2030-01-10T11:00:00Z');
INSERT INTO activities(activity_id,class_id,title,description,type,deadline,max_score,status) VALUES
(201,101,'Published assignment','Baseline assignment','ASSIGNMENT','2030-01-16T12:00:00Z',10,'PUBLISHED'),
(202,101,'Draft assignment','No recipients','ASSIGNMENT','2030-01-16T12:00:00Z',10,'DRAFT'),
(203,101,'Closed assignment','Late submission fixture','ASSIGNMENT','2030-01-14T12:00:00Z',10,'CLOSED'),
(204,101,'Valid quiz','Two questions','QUIZ','2030-01-16T12:00:00Z',10,'PUBLISHED'),
(205,101,'Invalid options quiz','Two correct options','QUIZ','2030-01-16T12:00:00Z',10,'DRAFT'),
(206,101,'Invalid sum quiz','Question points sum is 9','QUIZ','2030-01-16T12:00:00Z',10,'DRAFT');
INSERT INTO quiz_questions(question_id,activity_id,question_text,points) VALUES
(301,204,'Q1',4),(302,204,'Q2',6),(303,205,'Two correct options',10),(304,206,'Wrong sum',9);
INSERT INTO quiz_options(option_id,question_id,option_text,is_correct) VALUES
(401,301,'Correct Q1',TRUE),(402,301,'Wrong Q1',FALSE),
(501,302,'Correct Q2',TRUE),(502,302,'Wrong Q2',FALSE),
(601,303,'Correct A',TRUE),(602,303,'Correct B',TRUE),
(701,304,'Correct',TRUE),(702,304,'Wrong',FALSE);
INSERT INTO activity_recipients(recipient_id,activity_id,student_id,assigned_at) VALUES
(601,201,4,'2030-01-13T10:00:00Z'),(602,204,4,'2030-01-13T10:00:00Z'),
(603,201,5,'2030-01-13T10:00:00Z'),(604,204,5,'2030-01-13T10:00:00Z'),
(605,203,4,'2030-01-13T10:00:00Z');
INSERT INTO submissions(submission_id,recipient_id,attempt_number,content,started_at,submitted_at,score,feedback,status) VALUES
(701,603,1,'Baseline graded answer','2030-01-15T10:00:00Z','2030-01-15T11:00:00Z',8,'Baseline grade','GRADED'),
(702,605,1,'Baseline late answer','2030-01-14T12:30:00Z','2030-01-14T13:00:00Z',5,'Late answer','GRADED');
-- quiz_answers intentionally empty: no quiz submission exists in the baseline.
INSERT INTO documents(document_id,created_by,title,file_url,created_at) VALUES
(901,2,'Shared introduction','demo://introduction.pdf','2030-01-10T09:00:00Z');
INSERT INTO class_documents(class_id,document_id,shared_at) VALUES
(101,901,'2030-01-10T10:00:00Z'),(102,901,'2030-01-10T10:00:00Z');
-- Explicit fixture IDs must not collide with subsequent generated IDs.
DO $$
DECLARE t TEXT; c TEXT;
BEGIN
 FOR t,c IN SELECT * FROM (VALUES
 ('users','user_id'),('classes','class_id'),('activities','activity_id'),
 ('activity_recipients','recipient_id'),('submissions','submission_id'),
 ('quiz_questions','question_id'),('quiz_options','option_id'),
 ('quiz_answers','answer_id'),('documents','document_id')) AS ids(tbl,col)
 LOOP
  EXECUTE format('SELECT setval(pg_get_serial_sequence(%L,%L), COALESCE(MAX(%I),1), MAX(%I) IS NOT NULL) FROM %I',t,c,c,c,t);
 END LOOP;
END $$;
COMMIT;
