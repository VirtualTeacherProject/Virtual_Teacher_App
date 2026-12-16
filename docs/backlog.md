>Note: statuses were re-verified against git history and the code on `main` at `85c4c7c` (2026-11-18), plus SCRUM-22 (merged as 773407b), SCRUM-45 (a9b4c43), SCRUM-28 (60e28f7) SCRUM-51 (merged as 57d852f, ff5b798) SCRUM-52 (merged as ae6cf14, follow-up on 3e83cc9) SCRUM-29 with audit issue 11 (d4901ee) SCRUM-48 (78a141b) and its topic-suggestions follow-up (afe263b) SCRUM-43 (c66c3db), SCRUM-53 (267d3e4), SCRUM-46 (2359326), SCRUM-47 (f912e0d), SCRUM-54 (1b5acb8, merged as dc118cc), audit issue 14 (ace6612), SCRUM-44 (5d53cb7) audit issue 16 (46abacf, 2026-12-16: /api/lectures answers a LectureResponse record instead of the entity) and audit issue 17 (branch bug/audit-17-course-user-json-cycle, 2026-12-16: course and user JSON no longer include students/courses, which looped and exposed enrolments; follow-up audit issue 18, an owner-only GET /api/courses/{id}/students, is open); details are in docs/backlog-audit.md. Status is one of DONE / PARTIAL / NOT STARTED. Evidence is the commit that did the work (merge or PR in brackets) or, for NOT STARTED, what is missing.

## Completed — 36 tickets
# Ticket	Description	Status	Evidence	Notes
SCRUM-5	Proper exception handling and propagation	DONE	9d25b93, bf00898, 1c155bb	Global MVC/REST exception handlers and custom exceptions. A few paths still throw bare RuntimeException (see audit).
SCRUM-6	Approved teachers receive course administration and student-search functionality	DONE	0a7bd61 [merge eca7feb]	/students search page.
SCRUM-7	Swagger documentation	DONE	c1b3cad, 9a837b4	Springdoc/Swagger UI, Config/OpenApiConfig.
SCRUM-8	Service layer must have at least 80% unit-test coverage	DONE	ff69e34 [PR #11]	Measured 98.0% instruction / 93.9% branch on 2026-12-10 (676 tests). Not enforced in CI (no JaCoCo check goal).
SCRUM-9	Configure CI so tests run for commits to the main branch	DONE	9794fa0, b01c2a3 [PR #12 d2519ae]	.github/workflows/main.yml runs on push and PR to main.
SCRUM-10	Course videos are accessible only after enrollment	DONE	c300588 [PR #15 eb3664c]	Also closed the SCRUM-22 lecture-page gap, the unauthenticated submission download and the open REST write endpoints.
SCRUM-11	Administrators have all teacher functionality	DONE	64f6e3e [PR #14 2c3b95c]	
SCRUM-12	Admins can modify/delete courses and users and approve admins/teachers	DONE	d8bf3d1, c1759c8 [merge eca7feb]	Deletes work for rows with dependants, Deactivate/Activate on the user list, teacher select on the course edit page, dashboard teacher count fixed.
SCRUM-15	Decide how deletion works for entities connected through foreign keys	DONE	d8bf3d1, e695d8b [merge eca7feb]	Course -> lectures -> submissions/comments. Deleting a user removes only their own enrollments, submissions and comments, and is refused while they still teach courses. Deactivating is the normal way to remove a user.
SCRUM-19	Search users by first name, last name or email	DONE	cfe08f6 [merge eca7feb]	Admin user list search and GET /api/users filters.
SCRUM-20	Users can write plain-text notes for each lecture	DONE	a0d77bc [merge 1490a55]	One private note per user per lecture (max 5000 characters) for users with content access.
SCRUM-22	Courses can be drafts or published; students cannot see drafts	DONE	ff69e34, c300588, 773407b	Lecture pages fixed with SCRUM-10. GET /api/courses now returns the same visible list as /courses, and GET /api/courses/{id} answers 404 for a draft the caller cannot view (CourseRestController, CourseRestControllerTest).
SCRUM-23	Students can comment on lectures and ask questions	DONE	10e2b28 [PR #10 76dfd04]	Same implementation as SCRUM-42.
SCRUM-24	Add/edit a user’s lecture notes	DONE	a0d77bc [merge 1490a55]	Covered by SCRUM-20: saving again overwrites the note, saving an empty box deletes it.
SCRUM-25	Link to Swagger documentation	DONE	4ce7935 [PR #8 eaa762f]	Link is in README only.
SCRUM-27	Course completion/rating eligibility based on final grade, average and course passing grade	DONE	d99c93e, 14b382e [PR #9 aa93b41]	Git history files it under SCRUM-21.
SCRUM-28	Required attendance with a tracker for each lecture; teachers mark absent students	DONE	60e28f7, fixed in SCRUM-51 part A	Approved teachers and admins open /courses/{id}/lectures/{id}/attendance (Attendance button on the lecture page). Since SCRUM-51 the roll call is open only for live lectures of courses with attendanceRequired, once the session has started, and lists the students enrolled at the start time; the teacher ticks the absent ones, the rest are recorded present, saving again overwrites. Self-paced lectures have no attendance. Model/LectureAttendance (one row per lecture and student, PRESENT/ABSENT), AttendanceServiceImpl, AttendanceMvcController. Removed with its lecture, course or student (SCRUM-15). Migration V6. Student view is SCRUM-29.
SCRUM-29	Students can see only their own attendance records	DONE	d4901ee	An enrolled user sees a "Your attendance" card on the course page with only their own records: present/absent per lecture, live sessions still to come (Upcoming) and sessions held since they enrolled with no record yet (Not recorded yet), plus present/absent counts. Tested by hand on 2026-11-24 with two students: each sees only their own status, and a student who enrolled after a session started does not see it. Shown when the course requires attendance, or when the user has records from earlier. Sessions held before the user enrolled are left out. AttendanceService.getOwnAttendance(enrollment) reads only that student's records (LectureAttendanceRepository.findByStudent_UserIdAndLecture_Course_CourseId); no migration. Also fixed audit issue 11 (see SCRUM-52).
SCRUM-31	Students rate courses 1–5 with a mandatory comment of at least 75 characters	DONE	f540e6f [merge eca7feb]	Reviews and average shown on the course page.
SCRUM-34	Teachers provide additional resources accessible only after enrollment	DONE	c69e3f8 [merge 4a50276]	Links (title, URL, optional description); no file uploads. Migration V2.
SCRUM-35	Enrolled students request additional resources using at least 100 characters	DONE	750b2e2 [merge 508cff2]	100–2000 characters; students see only their own requests. Migration V3.
SCRUM-36	Teachers manage resource requests as resolved, irrelevant or in progress and can assign them to another student	DONE	caae73e [merge a3da031]	Statuses OPEN, IN_PROGRESS, RESOLVED, IRRELEVANT; assign to another enrolled student who answers it. Migration V4.
SCRUM-41	Plain-text notes per lecture (duplicate)	DONE	a0d77bc	Closed as a duplicate of SCRUM-20; no separate work.
SCRUM-42	Lecture/course comments	DONE	10e2b28, 0ecc6c3 [PR #10 76dfd04]	
SCRUM-43	Registration requires email verification before users can perform transactions	DONE	c66c3db	Decision 2026-12-08: unverified users can log in and browse, but every request that changes something (anything but GET/HEAD/OPTIONS: enrolling, submitting, commenting, notes, rating, resource requests, teacher actions, REST writes) is refused until they open the link in their email; web forms are redirected to /verify-email (with a "Send a new link" button), the API answers 403 JSON. One check in the security filter chain (Config/EmailVerificationFilter), so new routes are covered automatically. Accounts that existed before are verified (V10 default true), as is the seeded admin; new registrations (form and POST /api/users) start unverified and get the link. Links are one-time, random (32 bytes), valid 24 hours; a new link replaces the old one and can be requested once a minute. Admin fallback: "Mark email verified" on /admin/users (an "unverified" badge shows who is waiting). Banner on the home and course pages for unverified users. Mail: spring-boot-starter-mail; without spring.mail.host (the local default) the email is written to the log with its link; prod reads SPRING_MAIL_* and APP_BASE_URL. If sending fails the account is still created and the user can ask for a new link. Model/UserToken (user_tokens, purpose EMAIL_VERIFICATION; SCRUM-44 can add a referral purpose), User.emailVerified, migration V10. Tokens are deleted with their user (SCRUM-15). Not covered: an admin who changes a user's email on /admin/users/{id}/edit does not reset verification.
SCRUM-45	Some courses can require attendance	DONE	a9b4c43	Course.attendanceRequired (default false), set on the teacher add/edit forms and the admin course edit; shown as a badge on the course list and an Attendance field on the course page. Migration V5. The tracker itself is SCRUM-28; attendance is taken only for its live lectures (SCRUM-51).
SCRUM-49	Add a pull request template	DONE	4ba7128 [PR #13 5937900]	.github/pull_request_template.md. Was missing from this backlog.
SCRUM-48	Courses can require completion of prerequisite courses on the same topic	DONE	78a141b, follow-up afe263b	Hybrid model (decided 2026-11-24 after comparing Udemy/Coursera, which only advise, with Open edX/Moodle/universities, which enforce): the course's own teacher or an admin adds prerequisite courses on the course page, each marked Required or Recommended. Required: a published course with the same topic (case and spaces ignored); the student cannot enroll until their enrollment in it is COMPLETED (whatever the grade). Recommended: any published course, any topic; only shown. Refused: the course itself, drafts, duplicates, a required course with another topic, and required links that would make courses require each other (also through a chain). The course page lists both kinds with Completed / Not completed for the viewer and a disabled Enroll button while required courses are missing; POST /courses/{id}/enroll refuses with a message. Students already enrolled are not affected when prerequisites are added later. Model/CoursePrerequisite, CoursePrerequisiteServiceImpl, migration V9. CoursePrerequisiteService.ensurePrerequisitesMet, called from EnrollmentServiceImpl.enroll, is the eligibility hook for SCRUM-16 (entrance exam). Links go with a deleted course on either side (SCRUM-15). Follow-up done (afe263b, 2026-12-08): the Topic box on the add, edit and admin course forms suggests topics already in use, and topics are saved trimmed with single spaces; see section 7.
SCRUM-50	Adopt Flyway and switch ddl-auto to validate	DONE	eac9a74 [7e46e27]	V1 baseline in src/main/resources/db/migration; both profiles validate. Not fixed: courses.teacher_id is still nullable in databases created before Flyway.
SCRUM-51	Live lecture sessions with attendance, and self-paced lecture progression	DONE	57d852f (part A), ff5b798 (part B)	Number is a placeholder until the ticket exists in Jira. Part A: Lecture.live, liveStart, meetingUrl (V7); the SCRUM-28 roll call opens only for live lectures that have started and lists the students enrolled at the start. Part B: students mark lectures as finished (Model/LectureProgress, V8); a lecture with an assignment (Lecture.assignmentRequired) needs a submission before it can be marked and counts as completed once graded; the course is COMPLETED when every lecture is completed. Course.lecturesInOrder: a lecture opens only after every earlier one is finished (managers bypass). Lecture order (Lecture.lectureOrder) with up/down buttons for managers; /courses/{id}/progress shows each student's progress. Courses without assignments can be rated once completed. CourseAccessService.ensureCanManageCourse is the single place the course-ownership ticket will tighten.
SCRUM-52	Course ownership: only the course's own teacher (and admins) can manage a course	DONE	ae6cf14, follow-up 3e83cc9	The course list and course page show each course's teacher, with a "Your course" badge for the owner; the Edit button on course cards appears only on courses the teacher manages. Placeholder number until the ticket exists in Jira. CourseAccessService.canManageCourse / ensureCanManageCourse: an admin, or the approved teacher in Course.teacher. Enforced on course edit/publish and the enrolled-students list, lecture add/edit/move, submission list (all submissions), download and grading, attendance, the progress page, course resources, resource-request list/status/assign, and the REST course PUT/DELETE and lecture POST/PUT/DELETE (403 JSON). Per-course buttons use a canManageCourse model attribute, so other teachers no longer see them. Creating courses and student search stay open to every approved teacher. Related: closes the ownership gap of SCRUM-13; is probably what SCRUM-14 asks for (confirm in Jira); is the prerequisite for SCRUM-37 (assistant teachers would extend canManageCourse). Follow-ups: (1) decision 2026-11-21: viewing stays open, so any approved teacher can still open other teachers' drafts and protected content and bypasses in-order locks; to make it owner-only, switch canViewCourse, canAccessCourseContent and the lock bypass in LectureProgressServiceImpl to canManageCourse. (2) Fixed with SCRUM-29 (audit issue 11): POST /api/courses now makes the caller the course's teacher (CourseService.createCourseAs); only an admin may name another teacher, who must be an active admin or approved teacher, and teachers awaiting approval get 403.

SCRUM-53	Requests can only set the fields a user may change (mass assignment, CWE-915 / OWASP API3)	DONE	267d3e4	Placeholder number until the ticket exists in Jira. Part A, public registration: new UserService.registerUser, used by POST /register and POST /api/users, always creates: it refuses a userId and any role but STUDENT/TEACHER (400 on the API, form error on /register) and sets status ACTIVE, teacherApproved (false for teachers) and emailVerified=false itself, then sends the SCRUM-43 link. @InitBinder allow-list on UserMvcController (email, password, firstName, lastName, profilePicture, role). POST /api/users takes Model/RegisterUserRequest (record) instead of the entity, so API registration works again (the password was dropped by @JsonIgnore) and unknown fields such as userId are ignored. register.html now shows form-level errors. saveUser is no longer called by any public endpoint. Part B, create endpoints: CourseService.createCourse/createCourseAs and LectureService.createLectures clear the id, so a create can no longer overwrite another teacher's course or take over their lecture; @InitBinder allow-lists on the course forms (EnrollmentMvcController) and lecture forms (LectureMvcController). Tests: UserServiceImplTest (+7), CourseServiceImplTest (+2), LectureServiceImplTest (+1), UserMvcControllerTest (+2), UserRestControllerTest (+2); mvn -B clean verify: 676 tests, 0 failures. Checked live on 2026-12-10: anonymous POST /register with role=ADMIN is refused with a message and creates nothing; userId=<admin1 id> with other credentials created a new student and left admin1 unchanged (old password still works); POST /api/users with ADMIN answered 400, with a userId created a new pending teacher; test accounts deleted. No migration.
SCRUM-46	Send an enrollment-confirmation email containing essential course information	DONE	2359326	Decisions 2026-12-11: the email is sent only after the enrollment is saved (after commit) and in the background (@Async), so enrolling never waits for mail; if sending fails it is logged and the enrollment stays. Every enrollment gets one (students, teachers, admins, and enrolling again after unenrolling); the teacher is not notified. Content: course title, topic, teacher, start date, link to the course page; passing grade (50 when unset), whether lectures must be completed in order, whether attendance is required; the lectures in course order (live ones with their start time, no meeting links). EnrollmentServiceImpl.enroll publishes EnrollmentCreatedEvent; Service/EnrollmentConfirmationMailer (@TransactionalEventListener AFTER_COMMIT) builds and sends it through MailService; Config/AsyncConfig enables @Async. Without spring.mail.host the email is written to the log. Tests: EnrollmentConfirmationMailerTest (7), EnrollmentServiceImplTest; mvn -B clean verify: 683 tests, 0 failures. Checked live on 2026-12-11: enrolling a new student logged the email from a background thread; re-enrolling sent another; test account deleted. No migration.
SCRUM-47	Students can download and/or receive a PDF certificate after completing a course	DONE	f912e0d	PDF certificate for a student who completed and passed a course (same rule as rating: COMPLETED, and average grade >= passing grade, 50 when unset; no grade needed for a course without assignments). Download: GET /courses/{id}/certificate (logged-in, own enrollment only; others get a redirect with an error) from a button on the course page and a link on My Courses. Receive: EnrollmentServiceImpl.recalculateProgress publishes CourseCompletedEvent the first time the enrollment becomes eligible; Service/CertificateMailer (@Async, AFTER_COMMIT) emails the PDF as an attachment through the new MailService.sendWithAttachment (logged without spring.mail.host). Service/CertificateServiceImpl renders A4 landscape with Apache PDFBox 3.0.3 (student, course, topic, final grade, completion date, teacher, certificate no. VT-<course>-<enrollment>); characters outside the standard PDF fonts are stripped of accents or replaced by '?'. V11 adds enrollments.completed_at (set on first completion, cleared if the course is no longer complete). Tests: CertificateServiceImplTest (13), CertificateMailerTest (6), CourseCertificateMvcTest (5), MailServiceImplTest (+3), EnrollmentServiceImplTest (+4); mvn -B clean verify: 714 tests, 0 failures; service coverage 98.2% / 93.2%. Checked live on 2026-12-13: admin created, published and finished a one-lecture course (id 138); the certificate email with attachment was logged, the course page and My Courses showed the link, the download returned a valid PDF, anonymous access redirected to /login.
SCRUM-54	Saving a lecture with a missing video URL or assignment path answers 500; a live lecture should not need a video	DONE	1b5acb8 [merge dc118cc]	Found in the SCRUM-47 live check (audit issue 15). Decision 2026-12-13: a live lecture may have no video URL (the recording is added later in the same field); a self-paced lecture still needs one; the assignment path is optional (assignmentRequired decides). V12 makes lectures.video_url and assignment_file_path nullable and widens the path to varchar(500). Model/Lecture: @NotBlank title, @Size(500) path. LectureServiceImpl stores blank video/path as null, keeps description NOT NULL (null -> ""), and refuses a self-paced lecture without a video (VIDEO_URL_REQUIRED); LectureMvcController shows it as a field error on add and edit. REST: @Valid on POST/PUT /api/lectures and the try/catch that turned every error into a 500 removed; GlobalRestExceptionHandler maps MethodArgumentNotValidException and DataIntegrityViolationException to 400, GlobalMvcExceptionHandler maps DataIntegrityViolationException to errors/400. Forms: video field required only while 'Live session' is unticked (small script), help text about recordings, field errors for video and path. Tests: LectureServiceImplTest (+4, 3 fixtures given a video), LectureMvcControllerTest (+5), LecturesRestControllerTest (+3); mvn -B clean verify: 726 tests, 0 failures; service coverage 98.2% / 93.4%; PostgresMigrationTest runs V12. Checked live on 2026-12-13 (course 138): self-paced without video -> form error; live without video or path -> saved; 300-char path saved, 501-char -> form error; REST without video or with blank title -> 400 JSON; a live lecture got its recording via edit and then showed both the live box and the video; test lectures deleted.
SCRUM-44	Refer a Friend through an emailed registration link	DONE	5d53cb7	Decisions 2026-12-14: any verified user can invite (unverified users see the page but cannot send; the email filter blocks the POST too); registering with the invited address counts as email verification (registering through the link with another address is verified the normal way); the inviter sees a status list (Sent / Joined / Expired) and gets an email when the friend joins; links are valid 7 days; at most 10 invitations per 24 hours, and the same address can be invited again only after 24 hours (the earlier invitation is reused with a new link). Refused: invalid address, own address, an address that already has an account, a message over 500 characters. Page /referrals (logged-in; "Invite a friend" in the home dropdown and Quick Start): form (friend's email, optional message), invitations left today, list with status. The email to the friend has the inviter's name and address, the message, the link app.base-url/register?ref=<token> and its expiry date. /register?ref=<token> shows who invited you and fills in the email; an expired, used or unknown link shows a note and registration works as usual. Own table referrals (V13) rather than user_tokens, because the friend has no account yet (user_tokens.user_id is NOT NULL): inviter, invited_email, token (32 random bytes, unique), message, created_at, expires_at, joined_at, joined_user_id. Model/Referral, ReferralStatus, ReferralRepository, Service/ReferralServiceImpl (depends only on repositories and the event publisher, so no cycle with UserService), UserService.registerUser(user, referralToken), Controller/ReferralMvcController, templates/referrals.html. Mail: ReferralInvitedEvent / ReferralJoinedEvent handled by Service/ReferralMailer (@Async, AFTER_COMMIT, same pattern as SCRUM-46); a failed send is only logged. Deleting a user (SCRUM-15) deletes the invitations they sent and clears joined_user_id on the one they joined through. Tests: ReferralServiceImplTest (21), ReferralMailerTest (9), ReferralMvcControllerTest (6), UserServiceImplTest (+4), UserMvcControllerTest (+5), ContentCleanupServiceImplTest (+1), DeletionPolicyIntegrationTest (+1), SecurityRulesTest (+2), FlywayMigrationTest and PostgresMigrationTest run V13; mvn -B clean verify on 2026-12-15 (with SCRUM-54 merged, against the local H2 file): 780 tests, 0 failures; service coverage 98.2% / 93.4%, ReferralServiceImpl 100% / 100%, ReferralMailer 96.9% / 85.0%. Checked live on 2026-12-14 (in-memory database): the admin invited a new address and the email with the link was logged; inviting it again and inviting the admin's own address were refused; the register page showed the inviter and the email; ?ref=bogus showed the note; the friend registered, was verified at once (no verification email) and could post; the admin got the "joined" email and the list showed Joined; the used link no longer worked; inviting the friend again answered "already has an account"; the friend could invite in turn.

## Partially done
# Ticket	Description	Status	Evidence	What is missing
SCRUM-13	Teachers can create courses and upload video lectures	PARTIAL	Controller/EnrollmentMvcController, Controller/LectureMvcController	Video is a URL (Model/Lecture.videoUrl), not an upload — decide which is intended. Course ownership is enforced since SCRUM-52.
SCRUM-40	Git history should clearly communicate development order, features and contributors	PARTIAL	git log	42 of 171 non-merge commits on main start with a ticket key (recounted 2026-12-15; all ticket work since c300588 does; docs-only commits use "docs:", audit fixes "Audit issue <n>:"); contributors appear under four author names. Ongoing convention; history must not be rewritten.


## Remaining — grouped by feature, in proposed order
All tickets below are NOT STARTED unless marked otherwise: no code, entity, dependency or commit for them exists on main (checked 2026-11-18; SCRUM-53 added 2026-12-08 and done 2026-12-10; rechecked 2026-12-15 after SCRUM-44: 11 NOT STARTED, 2 PARTIAL).

### 0. Security — done (SCRUM-53)
# Ticket	Description	Status	Evidence / notes
SCRUM-53	Requests can only set the fields a user may change (mass assignment)	DONE	See "Completed". Found 2026-12-08 (anonymous POST /register with role=ADMIN created an admin; userId=<n> overwrote account n).
Follow-up idea (not in this ticket): replace entity binding with small form/request objects everywhere.

### 1. Access to course content (shared enrollment guard)
# Ticket	Description	Status	Evidence / notes
SCRUM-38	Course Lessons Availability — full requirements unavailable	NOT STARTED	Blocked on requirements. If it means scheduled release of lectures, it belongs to Service/CourseAccessServiceImpl.
New entities must follow the SCRUM-15 deletion policy (ContentCleanupService) and come with a Flyway migration (SCRUM-50).

### 2. User search — done (SCRUM-19, SCRUM-6)

### 3. Ratings — done (SCRUM-31)

### 4. Deletion policy — done (SCRUM-15)

### 5. Lecture notes — done (SCRUM-20, SCRUM-24; SCRUM-41 duplicate)

### 6. Attendance
# Ticket	Description	Status	Evidence / notes
SCRUM-29	Students can see only their own attendance records	DONE	See "Completed".
Order: SCRUM-45 (done) -> 28 (done) -> 51 (done) -> 29 (done). The attendance group is finished.

Design note (SCRUM-51, from the 2026-11-20 discussion after SCRUM-28, updated 2026-11-21; both parts are done):
The SCRUM-28 roll call had no basis: lectures had no date or time, so a teacher could
not know who was absent, and saving marked everyone present. Enrolment is not attendance.
Decision: attendance belongs only to live sessions. Self-paced courses have no
attendance; what matters there is completing the lectures, optionally in order.
- Part A, live sessions (DONE). A lecture can be marked live with a start time and an
  optional meeting link (V7). The roll call opens only when the course requires
  attendance (SCRUM-45 flag, kept as a manual setting), the lecture is live and the
  session has started; it lists the students enrolled at the start time, so later
  enrolments are not recorded as present. Later option: a check-in code students enter
  during the session.
- Part B, self-paced progression (DONE). Decisions of 2026-11-21: "watched" is a
  "Mark as finished" button (YouTube videos are placeholders, so the end of a video is
  not detected); a lecture with an assignment is completed only once it is graded, but in
  an in-order course the next lecture already opens once the assignment is submitted and
  the lecture marked, so slow grading does not block students; lecture order is a
  per-course setting (off by default); teachers and admins are never locked out. A live
  lecture is finished the same way as any other.
- Existing data (V8): lectures are numbered in id order, a lecture whose
  assignment_file_path is not blank has an assignment, and every lecture with a graded
  submission counts as finished, so students who had completed a course stay completed.
- Related: may overlap with SCRUM-38 (Course Lessons Availability) if that means lecture
  unlocking or scheduled release.

### 7. Enrollment preconditions (shared eligibility check before enrolling)
# Ticket	Description	Status	Evidence / notes
SCRUM-48	Courses can require completion of prerequisite courses on the same topic	DONE	See "Completed". The eligibility hook is CoursePrerequisiteService.ensurePrerequisitesMet.
Known limit (found while testing SCRUM-48, 2026-11-24): a required prerequisite needs the same topic,
but Course.topic is a free-text box on the add, edit and admin course forms, and
CoursePrerequisiteServiceImpl.sameTopic compares the whole text, ignoring only case and
leading/trailing spaces. "Java" and "Java Programming" are different topics, so the required
link is refused. Titles are not compared ("Java Fundamentals" and "Java Advanced" with topic
"Java" work).
- SCRUM-48 follow-up: topic suggestions	DONE	afe263b (2026-12-08). No migration.
  1. The Topic box on the add, edit and admin course forms (templates/add-course.html,
     edit-course.html, admin/course-edit.html) has an HTML <datalist> of the topics already in use
     (CourseRepository.findDistinctTopics, CourseService.getTopicSuggestions: normalised, blanks
     and case duplicates dropped, sorted ignoring case). Still free text, so a new topic can be typed.
     Also filled when a form is shown again after an error.
  2. Course.setTopic normalises (trims, collapses repeated whitespace), so every save path (teacher
     forms, admin form, REST JSON) stores "Java Basics" for "  Java   Basics ". sameTopic compares
     normalised topics ignoring case, which also covers rows saved before this change.
  Tests: CourseServiceImplTest (+5), CoursePrerequisiteServiceImplTest (+2),
  CourseTopicSuggestionsMvcTest (5, new), AdminCourseControllerTest (+2). mvn -B clean verify:
  621 tests, 0 failures. Checked live on 2026-12-08 (all three forms show the list; a course saved
  with "   Zz   Topic    Check  " was stored as "Zz Topic Check", then deleted).
  Still a limit: different words ("Java" vs "Java Programming") are different topics; the
  suggestions only make reusing the same one easy. Many existing topics in the local database
  are description-like sentences, so the suggestion list shows them as they are.
- Possible later: managed topic list (M), only if the suggestions are not enough, i.e.
  teachers still create near-duplicate topics or required links keep being refused.
  Outline: a topics table and Model/Topic (unique name); an admin page /admin/topics to add,
  rename and merge topics; courses.topic_id foreign key. A new migration creates the topics
  from the distinct normalised existing values and fills topic_id (keep the old topic column
  until stable; never edit an applied migration). Course forms use a select; sameTopic
  compares ids; the REST Course JSON keeps a topic name for compatibility.
  To decide then: who may create topics (admins only, or teachers too).
SCRUM-16	Courses can require an entrance exam with a minimum enrollment grade; teachers create the quiz	NOT STARTED	No exam, quiz or question entity.
SCRUM-17	Teachers set entrance-exam start and end times	NOT STARTED	Part of SCRUM-16.
SCRUM-18	Entrance exams support MCQ, MSQ and teacher-graded OEQ questions	NOT STARTED	Part of SCRUM-16.
SCRUM-33	Entrance exam closes automatically when its time expires	NOT STARTED	A small rule on top of SCRUM-17.
Design note (SCRUM-16/17/18/33): design question types to be extensible
(future: coding questions, AI-graded open-ended answers). Don't implement
those now — just don't block them.
Order: SCRUM-48 and its follow-up (done) first; the exam tickets (16/17/18/33) are one large epic; the email group is finished (2026-12-15), so they are the next large piece of work.

### 8. Email (needs an email provider)
# Ticket	Description	Status	Evidence / notes
SCRUM-43	Registration requires email verification before users can perform transactions	DONE	See "Completed". Mail setup: Service/MailServiceImpl (logs when no SMTP server is set); tokens: Model/UserToken with a purpose.
SCRUM-46	Send an enrollment-confirmation email containing essential course information	DONE	See "Completed". Service/EnrollmentConfirmationMailer, sent after commit in the background.
SCRUM-44	Refer a Friend through an emailed registration link	DONE	See "Completed". Page /referrals; own referrals table (V13); Service/ReferralMailer emails the friend and, when they join, the inviter.
SCRUM-47	Students can download and/or receive a PDF certificate after completing a course	DONE	See "Completed". Download from the course page / My Courses; emailed on completion.
Order: SCRUM-43 (done) -> 46 (done) -> 47 (done) -> 44 (done). The email group is finished.

### 9. Course permissions (ownership done in SCRUM-52)
# Ticket	Description	Status	Evidence / notes
SCRUM-14	Teacher access should be limited to the administrative part of sessions	NOT STARTED	Blocked on acceptance criteria. If it means "a teacher manages only their own courses", SCRUM-52 has done it and this can be closed; confirm in Jira.
SCRUM-37	A student can become an assistant teacher and edit a teacher’s course content	NOT STARTED	Single role per user (Model/UserRole), no per-course permission. Course ownership exists since SCRUM-52: an assistant would be an extra per-course permission checked in CourseAccessService.canManageCourse.

### 10. Teacher and course tools (independent)
# Ticket	Description	Status	Evidence / notes
SCRUM-30	Courses can contain groups of enrolled students	NOT STARTED	No group entity.
SCRUM-32	Teachers show tutoring availability and available times on their profiles	NOT STARTED	No public teacher profile; ProfileMvcController edits only names, picture and status.

### 11. Technical debt — done (SCRUM-50)
Known gap (SCRUM-51): a lecture saved without LectureServiceImpl.createLectures (e.g. the unused saveLecture) gets lectureOrder 0 and sorts first instead of last; nothing in the app does this today. Fix and reasoning in docs/backlog-audit.md, "Issues found outside the ticket list", issue 9.

### 12. Documentation and engagement (any time)
# Ticket	Description	Status	Evidence / notes
SCRUM-26	Add images/diagrams of database relationships	NOT STARTED	No diagram in README.md or docs/. Can be drawn now that SCRUM-15 and SCRUM-50 are done.
SCRUM-39	Add creative Easter eggs	NOT STARTED	
SCRUM-40	Git history should clearly communicate development order, features and contributors	PARTIAL	See "Partially done".
