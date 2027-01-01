# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Commands

Spring Boot 3.1.4 / Java 17 / Maven. The wrapper is script-only (`./mvnw` downloads Maven 3.9.9); CI uses plain `mvn`.

```bash
./mvnw spring-boot:run                                  # run on :8080 with the default (H2 file) profile
./mvnw spring-boot:run -Dspring-boot.run.profiles=prod  # run against PostgreSQL (PG* env vars)
./mvnw test                                             # all tests
./mvnw test -Dtest=CourseServiceImplTest                # one test class
./mvnw test -Dtest=CourseServiceImplTest#methodName     # one test method
./mvnw -B clean verify                                  # what CI runs (.github/workflows/main.yml): tests, JaCoCo report
                                                        # (target/site/jacoco) and the coverage check (Service package >= 80%
                                                        # instruction and branch, else the build fails)
```

## Rules
- Java 17, Spring Boot. Keep service-layer test coverage ≥80% (SCRUM-8).
- Never delete or reset data/virtual_teacher_db.mv.db.
- One branch per ticket: feature/SCRUM-<id>-<short-name>.
- Commit messages start with the ticket id: "SCRUM-41: add lecture notes entity".
- Never rewrite git history or force-push (shared repo).
- Work on a feature branch per ticket; I merge into main myself. Never force-push.
- After finishing a ticket, before committing: update its status in
  docs/backlog.md and docs/backlog-audit.md (DONE/PARTIAL + short evidence),
  and include those doc changes in the ticket's commit.
- `./mvnw` works (it is executable since audit issue 6 and downloads Maven 3.9.9 on first use); plain `mvn` works too and is what CI uses.

There is no linter or formatter configured.

Local URLs: app `http://localhost:8080/`, Swagger `/swagger-ui/index.html`, H2 console `/h2-console` (JDBC URL `jdbc:h2:file:./data/virtual_teacher_db`, user `sa`, password `password`).

`Config/AdminSeeder` creates the first admin at startup if it does not exist yet (skipped under the `test` profile). Locally that is `admin1@example.com` / `Admin12345` (`Config/DefaultAdmin`). Under `prod` it comes from `ADMIN_EMAIL` and `ADMIN_PASSWORD`; without them no admin is created, and the local account cannot log in there while it has that public password (audit issue 24). Never put production values in the repository.

## The README is out of date

`README.md` describes JWT auth, `/api/auth/*` endpoints, and a PostgreSQL-only setup. None of that matches the code: auth is session-based form login, there are no `/api/auth` endpoints, and the default database is H2. Trust the code, not the README.

## Architecture

Server-rendered Thymeleaf MVC app with a small secondary REST API, under `src/main/java/com/MarianFinweFeanor/Virtual_Teacher/`. Layering is `Controller` → `Service/Interfaces` (+ `*ServiceImpl`) → `Repositories` (Spring Data JPA) → `Model` (JPA entities). Package names are capitalised (`Controller`, `Model`, `Service`, `Config`, `Repositories`) — match the existing casing.

### Two controller families

- **MVC controllers** (`Controller/*MvcController`, `Admin*Controller`) return template names from `src/main/resources/templates` and are the primary UI. Errors are handled by `GlobalMvcExceptionHandler`, which renders `errors/400|404|500` and turns `AccessDeniedException` into a redirect to `/courses` with a flash `error`.
- **REST controllers** (`Controller/RestController/*`, under `/api/**`) are handled by `GlobalRestExceptionHandler`, which is scoped to `@RestController` classes and returns `ApiErrorResponse` JSON.

Services signal failures with the custom `exceptions.EntityNotFoundException` / `EntityDuplicateException` (not the JPA ones); use those so both handlers map them correctly.

Note that `EnrollmentMvcController` is mapped to `/courses` and is effectively the main course controller (list, search, add/edit, detail, publish, enroll/unenroll, my-courses), not just enrollment. Lectures nest under `/courses/{courseId}/lectures`, assignments under `/courses/{courseId}/lectures/{lectureId}/assignments`.

### Security and roles

`Config/SecurityConfig` defines a single filter chain: form login at `/login` (username is the user's **email**), CSRF on, method security enabled. Authorisation is enforced in three layers that must be kept in sync when adding a route:

1. URL matchers in `SecurityConfig` (order matters — `GET /courses/**` is `permitAll` early in the chain).
2. `@PreAuthorize("hasAnyRole(...)")` on controller methods.
3. An explicit `userService.ensureApprovedTeacher(principal.getName())` call inside teacher-only handlers.

Layer 3 exists because `ROLE_TEACHER` alone is not sufficient: users who register as teachers get `teacherApproved = false` and must be approved by an admin (`/admin/users/pending-teachers`). Admins always pass `ensureApprovedTeacher` and can use all teacher functionality. This includes read-only and `/api` handlers (audit issue 23): `UnapprovedTeacherAccessTest` calls every route as an unapproved teacher and as a student, and fails if the teacher gets further. If it reports a 400 for a new route, add the route's parameters to `PARAMS` there.

**Role and status are read on every request (audit issue 25).** `Config/CurrentAccountFilter`, added to the chain before authorisation, loads the logged-in account from the database each time: a changed role counts at once, and a deactivated, locked or deleted account is logged out (web → `/login?ended`, `/api/**` → 401 JSON). So in `@SpringBootTest`s with security filters, `@WithMockUser` / `user(...)` needs a stored account with that email and role. Admins cannot change their own role. Sessions from before a password change end the same way (audit issue 26); passwords are changed only through `UserService.changePassword`.

Course management additionally goes through `CourseAccessService.ensureCanManageCourse` (SCRUM-52): only the course's own teacher or an admin.

**Assistant teachers (SCRUM-37).** An enrolled student with `Enrollment.assistant` may add, edit and reorder that course's lectures and manage its resources, while the course is published. Those handlers use `CourseAccessService.ensureCanEditCourseContent` instead of layer 3, and their URL rule and `@PreAuthorize` also admit `STUDENT`, so that check is the only thing that stops other students: never leave it out. Everything else keeps `ensureCanManageCourse`; add new teacher routes to `AssistantTeacherFlowTest`. An assistant is also a student of the course, so do not let them change what decides completion or grades (`assignmentRequired` of an existing lecture stays as it was).

**CSRF (audit issue 5).** Every web form needs the token: write forms with `th:action` (Thymeleaf then adds the hidden `_csrf` field) and use a POST form, never a link, for logout. `/api/**` and `/h2-console/**` are exempt; the `/api` exemption is safe only while every `/api` write takes a JSON body or is a PUT/DELETE and there is no CORS (see docs/backlog-audit.md, issue 5). MockMvc tests that run the security filters must send `.with(csrf())` on web POSTs.

**Email verification (SCRUM-43).** New accounts start with `User.emailVerified = false` and get a one-time link (`/verify-email?token=…`, 24 h, table `user_tokens`). `Config/EmailVerificationFilter`, added to the chain after authorisation, refuses every non-GET/HEAD/OPTIONS request from an unverified user (web → redirect to `/verify-email?required`, `/api/**` → 403 JSON), so new write routes are covered automatically. Mail goes through `MailService`; without `spring.mail.host` (the local default) the email and its link are written to the log, so copy the link from the console when testing. Pre-existing accounts and the seeded admin are verified.

**Enrolment confirmation (SCRUM-46).** `EnrollmentServiceImpl.enroll` publishes an `EnrollmentCreatedEvent`; `Service/EnrollmentConfirmationMailer` handles it `@Async` after the transaction commits (`@TransactionalEventListener`, `@EnableAsync` in `Config/AsyncConfig`) and emails the course details. Mail failures are only logged and never undo the enrolment. Use the same event-after-commit pattern for future notification emails.

**Request binding (SCRUM-53).** Public sign-up goes through `UserService.registerUser` (create-only, STUDENT/TEACHER only). The register, course and lecture forms use `@InitBinder` allow-lists, and `POST /api/users` takes `RegisterUserRequest`. Create services clear incoming ids. When you add a form or create endpoint, add an allow-list or a request object, and never trust ids or roles from the request.

`CustomUserDetailsService` maps `UserRole` to a single `ROLE_<role>` authority and disables accounts whose `status` is not `ACTIVE`.

`Config/GlobalModelAttributes` injects `currentUserData` (email, names, role, `teacherApproved`, `canManageCourses`, `emailVerified`) into every Thymeleaf model; templates and `fragments/navbar.html` rely on it rather than on per-controller attributes.

Passwords use a `DelegatingPasswordEncoder` (bcrypt default, `{noop}` accepted for legacy rows — see `db/update_passwords_noop.sql`).

### Domain rules that span files

- **Course visibility**: `Course.status` is a plain string, `"DRAFT"` or `"PUBLISHED"` (the `CourseDraft` enum exists but the services compare strings). `CourseService.getVisibleCourses` / `searchVisibleCoursesByTitle` return published courses plus, for users who can manage courses, their own drafts. Enrolment is refused for unpublished courses.
- **Enrolment** is the `Enrollment` entity (student + course + `CompletionStatus` + `averageGrade` + rating fields). `User.getCourses()` is a convenience derived from the user's enrolments, not a separate join table. A student has at most one enrolment per course (unique constraint, V18); when two requests race, `enroll` throws `EntityDuplicateException` for the slower one (audit issue 22).
- **Entrance exam (SCRUM-16, 17, 18, 33)**: a course has at most one `Exam`; while it is `active`, `EnrollmentServiceImpl.enroll` needs a passed `ExamAttempt` (`ExamService.ensureExamPassed`). Question types are `ExamQuestion` subclasses in one table, graded by the `QuestionGrader` bean that supports them; a new type needs a subclass, a grader, a `QuestionType` value and its markup in `exam.html` / `exam-manage.html`. A grader that returns empty leaves the answer to the teacher (`/exam/manage/grading`): until then the attempt's `score` is null and the student can neither enrol nor retake. An exam can be taken only between its optional start and end time (`Exam.getWindow`); passing stays valid after the end. The script in `exam.html` submits the answers at the end, so `ExamServiceImpl.submit` accepts them for 30 more seconds (`GRACE`). Questions can change only while the exam is off and has no attempts. Never render `QuestionOption.correct` to students.
- **Student groups (SCRUM-30)**: `CourseGroup` belongs to a course; membership is `Enrollment.courseGroup` (nullable), so a student has at most one group per course and unenrolling leaves it. Managed on `/courses/{id}/groups` through `CourseGroupService`; students see only their own group, with names but no email addresses. Clear the enrolments' group before deleting a group.
- **Teacher pages and tutoring (SCRUM-32)**: `/teachers/{id}` is open to every logged-in user, so never show the email address there. Only users for whom `User.hasTeacherProfile()` is true (active, approved, role TEACHER; not admins) have one; use that method before linking to it. The weekly `TutoringSlot`s are managed on `/profile/tutoring` through `TutoringService`; `getPublicSlots` returns nothing while `User.tutoringEnabled` is false.
- **Grading → progress → rating**: `AssignmentServiceImpl.gradeAssignment` calls `EnrollmentService.recalculateProgress`, which recomputes the enrolment's average grade and marks it `COMPLETED` once every lecture in the course has a graded submission. `ensureCanRateCourse` then only allows a rating when the enrolment is completed and the average is at least the course's `passingGrade` (default 50). Ratings are stored on the `Enrollment`; `Model/Rating` is not an entity.
- **Assignment uploads** are written to `app.upload.dir` (`./uploads`) as `<UUID>_<original filename>`; submitting requires being enrolled in the lecture's course.
- **Wikipedia search** (`/api/wiki/search`, `WikiServiceImpl`) calls the MediaWiki API through the `RestTemplate` bean from `RestTemplateConfig`.

### Persistence and profiles

- Default profile: H2 file database at `./data/virtual_teacher_db`, SQL logging on. `src/main/resources/db/database.sql` is a stale MySQL-dialect reference and is not executed (`insert.sql` is a no-op `SELECT 1`).
- **Schema is owned by Flyway (SCRUM-50)**, in `src/main/resources/db/migration`; both profiles use `ddl-auto=validate`. Any entity change that touches the schema needs a new `V<n>__description.sql` that runs on both H2 and PostgreSQL — never edit a migration that has already been applied. Update the diagrams in `docs/database.md` with it: `DatabaseDiagramTest` compares them with the migrated schema (SCRUM-26). Databases from before Flyway are baselined at version 0, so `V1` (all `if not exists`) also runs on them. `PostgresMigrationTest` runs the migrations on an embedded PostgreSQL.
- `prod` profile (`application-prod.properties`): PostgreSQL configured from `PORT`, `PGHOST`, `PGPORT`, `PGDATABASE`, `PGUSER`, `PGPASSWORD`; the first admin from `ADMIN_EMAIL`, `ADMIN_PASSWORD`.
- `data/` and `uploads/` hold local runtime state and are gitignored. `data/` is fully untracked (audit issue 21); older files in `uploads/` are still tracked — don't commit new ones.
- H2 is 2.3.232 (audit issue 21). A database file written by H2 2.1 cannot be opened by it; convert it once with the export/import commands in docs/backlog-audit.md, issue 21. A fresh clone gets an empty database that Flyway builds.

## Tests

- `src/test/.../Service/*ServiceImplTest` are pure Mockito unit tests (`@ExtendWith(MockitoExtension.class)`) and make up most of the suite.
- `UserMvcControllerTest` / `UserRestControllerTest` are `@WebMvcTest` slices with `@ActiveProfiles("test")` and security filters disabled.
- `SmokeTest`, `HttpRequestTest`, and `VirtualTeacherApplicationTests` are full `@SpringBootTest`s with no test profile or test `application.properties`, so they boot against the real H2 file DB in `./data` (and run the admin seeder). They will fail if the app is already running locally and holding the H2 file lock.

## Workflow conventions

- Work is tracked in Jira as `SCRUM-<n>`; branches are named `feature/SCRUM-<n>-short-description` and commit messages start with the ticket key (e.g. `SCRUM-11 allow administrators to use teacher functionality`).
- PRs target `main` and use `.github/pull_request_template.md` (summary, related `SCRUM-XX` issue, type of change, testing, database changes).
