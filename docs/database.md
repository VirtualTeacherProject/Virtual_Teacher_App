# Database diagrams

The tables and their relationships, as built by the migrations in `src/main/resources/db/migration` (up to `V20`).
GitHub shows the diagrams as pictures; in IntelliJ IDEA they need the Mermaid plugin.

**How to read them.** A line goes from the table that is pointed at to the table with the foreign key, and is labelled with that foreign key column. `||--o{` means one to many, `||--o|` one to at most one, and `|o--o{` one to many where the foreign key may be empty. Tables without columns in a diagram are described in another section.

**Keep them up to date.** `DatabaseDiagramTest` compares this page with the migrated schema. After a new migration, change the diagram of the table and, for a new foreign key, also the overview.

## Overview

```mermaid
erDiagram
    lectures ||--o{ assignments : "lecture_id"
    users ||--o{ assignments : "student_id"
    courses ||--o{ course_groups : "course_id"
    courses ||--o{ course_prerequisites : "course_id"
    courses ||--o{ course_prerequisites : "required_course_id"
    courses ||--o{ course_resources : "course_id"
    users ||--o{ courses : "teacher_id"
    course_groups |o--o{ enrollments : "group_id"
    courses ||--o{ enrollments : "course_id"
    users ||--o{ enrollments : "student_id"
    exam_answers ||--o{ exam_answer_options : "answer_id"
    exam_question_options ||--o{ exam_answer_options : "option_id"
    exam_attempts ||--o{ exam_answers : "attempt_id"
    exam_questions ||--o{ exam_answers : "question_id"
    exams ||--o{ exam_attempts : "exam_id"
    users ||--o{ exam_attempts : "student_id"
    exam_questions ||--o{ exam_question_options : "question_id"
    exams ||--o{ exam_questions : "exam_id"
    courses ||--o| exams : "course_id"
    lectures ||--o{ lecture_attendance : "lecture_id"
    users ||--o{ lecture_attendance : "student_id"
    lectures ||--o{ lecture_comments : "lecture_id"
    users ||--o{ lecture_comments : "user_id"
    lectures ||--o{ lecture_notes : "lecture_id"
    users ||--o{ lecture_notes : "user_id"
    lectures ||--o{ lecture_progress : "lecture_id"
    users ||--o{ lecture_progress : "student_id"
    courses ||--o{ lectures : "course_id"
    users ||--o{ referrals : "inviter_id"
    users |o--o{ referrals : "joined_user_id"
    users |o--o{ resource_requests : "assignee_id"
    courses ||--o{ resource_requests : "course_id"
    users ||--o{ resource_requests : "student_id"
    users ||--o{ tutoring_slots : "teacher_id"
    users ||--o{ user_tokens : "user_id"
```

## Courses and lectures

A teacher owns courses, and a course has ordered lectures. `course_prerequisites` links two courses: `course_id` is the course with the prerequisite, `required_course_id` the course to take first. A pair can exist only once.

```mermaid
erDiagram
    courses ||--o{ course_prerequisites : "course_id"
    courses ||--o{ course_prerequisites : "required_course_id"
    courses ||--o{ course_resources : "course_id"
    users ||--o{ courses : "teacher_id"
    courses ||--o{ lectures : "course_id"
    courses {
        bigint course_id PK
        varchar title
        varchar topic
        varchar description "optional"
        double passing_grade "optional"
        timestamp start_date "optional"
        varchar status "DRAFT or PUBLISHED"
        bigint teacher_id FK
        boolean attendance_required
        boolean lectures_in_order
    }
    lectures {
        bigint lecture_id PK
        varchar title
        varchar description
        varchar video_url "optional"
        varchar assignment_file_path "optional"
        bigint course_id FK
        boolean live
        timestamp live_start "optional"
        varchar meeting_url "optional"
        integer lecture_order
        boolean assignment_required
    }
    course_prerequisites {
        bigint prerequisite_id PK
        bigint course_id FK
        bigint required_course_id FK
        boolean required
    }
    course_resources {
        bigint resource_id PK
        bigint course_id FK
        varchar title
        varchar url
        varchar description "optional"
        timestamp created_at
    }
```

## Enrolments, groups and resource requests

A student is enrolled in a course at most once (unique `student_id` and `course_id`). An enrolment also holds the student's completion status, average grade, review and group: a student has at most one group per course (`group_id`). `assistant` marks a student who may edit the course's lectures and resources. A resource request can be assigned to another student (`assignee_id`), who answers it.

```mermaid
erDiagram
    courses ||--o{ course_groups : "course_id"
    course_groups |o--o{ enrollments : "group_id"
    courses ||--o{ enrollments : "course_id"
    users ||--o{ enrollments : "student_id"
    users |o--o{ resource_requests : "assignee_id"
    courses ||--o{ resource_requests : "course_id"
    users ||--o{ resource_requests : "student_id"
    enrollments {
        bigint enrollment_id PK
        bigint student_id FK
        bigint course_id FK
        double average_grade "optional"
        varchar completion_status
        timestamp enrolled_at
        integer rating "1 to 5, optional"
        varchar review_text "optional"
        timestamp rated_at "optional"
        timestamp completed_at "optional"
        bigint group_id FK "optional"
        boolean assistant "assistant teacher of the course"
    }
    course_groups {
        bigint group_id PK
        bigint course_id FK
        varchar group_name "unique in the course"
    }
    resource_requests {
        bigint request_id PK
        bigint course_id FK
        bigint student_id FK
        varchar message
        varchar status
        timestamp created_at
        bigint assignee_id FK "optional"
        varchar response "optional"
        timestamp responded_at "optional"
    }
```

## Lecture activity

What users do in a lecture. Attendance, notes and progress exist at most once per lecture and user. `assignments` are submissions; the task itself belongs to the lecture.

```mermaid
erDiagram
    lectures ||--o{ assignments : "lecture_id"
    users ||--o{ assignments : "student_id"
    lectures ||--o{ lecture_attendance : "lecture_id"
    users ||--o{ lecture_attendance : "student_id"
    lectures ||--o{ lecture_comments : "lecture_id"
    users ||--o{ lecture_comments : "user_id"
    lectures ||--o{ lecture_notes : "lecture_id"
    users ||--o{ lecture_notes : "user_id"
    lectures ||--o{ lecture_progress : "lecture_id"
    users ||--o{ lecture_progress : "student_id"
    assignments {
        bigint assignment_id PK
        bigint student_id FK
        bigint lecture_id FK
        varchar submission_file_path
        double grade "optional"
        varchar comment "optional"
        varchar student_comment "optional"
        varchar teacher_comment "optional"
        timestamp submitted_at
    }
    lecture_progress {
        bigint progress_id PK
        bigint lecture_id FK
        bigint student_id FK
        timestamp finished_at
    }
    lecture_attendance {
        bigint attendance_id PK
        bigint lecture_id FK
        bigint student_id FK
        varchar status
        timestamp recorded_at
    }
    lecture_comments {
        bigint comment_id PK
        bigint lecture_id FK
        bigint user_id FK
        varchar comment
        timestamp created_at "optional"
    }
    lecture_notes {
        bigint note_id PK
        bigint lecture_id FK
        bigint user_id FK
        varchar content
        timestamp updated_at "optional"
    }
```

## Entrance exams

A course has at most one exam. All question types share `exam_questions`; only choice questions have options. Every attempt is kept, with one answer per question, and `exam_answer_options` holds the options chosen in an answer.

```mermaid
erDiagram
    exam_answers ||--o{ exam_answer_options : "answer_id"
    exam_question_options ||--o{ exam_answer_options : "option_id"
    exam_attempts ||--o{ exam_answers : "attempt_id"
    exam_questions ||--o{ exam_answers : "question_id"
    exams ||--o{ exam_attempts : "exam_id"
    users ||--o{ exam_attempts : "student_id"
    exam_questions ||--o{ exam_question_options : "question_id"
    exams ||--o{ exam_questions : "exam_id"
    courses ||--o| exams : "course_id"
    exams {
        bigint exam_id PK
        bigint course_id FK "unique, one exam per course"
        double minimum_grade
        boolean active
        timestamp opens_at "optional"
        timestamp closes_at "optional"
    }
    exam_questions {
        bigint question_id PK
        bigint exam_id FK
        varchar question_type "MCQ, MSQ or OEQ"
        varchar question_text
        integer points
        integer question_order
    }
    exam_question_options {
        bigint option_id PK
        bigint question_id FK
        varchar option_text
        boolean correct
        integer option_order
    }
    exam_attempts {
        bigint attempt_id PK
        bigint exam_id FK
        bigint student_id FK
        timestamp submitted_at
        double score "percent, empty while waiting for grading"
        boolean passed
        double minimum_grade "copied from the exam at submission"
    }
    exam_answers {
        bigint answer_id PK
        bigint attempt_id FK
        bigint question_id FK
        double points "empty while waiting for grading"
        varchar answer_text "optional"
    }
    exam_answer_options {
        bigint answer_id PK, FK
        bigint option_id PK, FK
    }
```

## Accounts

Everyone is a row in `users`. `user_tokens` holds one-time links sent by email. A referral belongs to the user who sent it; `joined_user_id` is filled in when the friend registers. `tutoring_slots` holds a teacher's weekly tutoring times; other users see them only while `tutoring_enabled` is true.

```mermaid
erDiagram
    users ||--o{ referrals : "inviter_id"
    users |o--o{ referrals : "joined_user_id"
    users ||--o{ tutoring_slots : "teacher_id"
    users ||--o{ user_tokens : "user_id"
    users {
        bigint user_id PK
        varchar email "unique"
        varchar password
        varchar first_name
        varchar last_name
        varchar profile_picture "optional"
        varchar role "STUDENT, TEACHER or ADMIN"
        varchar status "ACTIVE or PASSIVE"
        boolean teacher_approved
        boolean email_verified
        boolean tutoring_enabled
    }
    tutoring_slots {
        bigint slot_id PK
        bigint teacher_id FK
        varchar day_of_week "MONDAY to SUNDAY"
        time start_time "unique per teacher and day"
        time end_time
    }
    user_tokens {
        bigint token_id PK
        varchar token "unique"
        bigint user_id FK
        varchar purpose
        timestamp created_at
        timestamp expires_at
        timestamp used_at "optional"
    }
    referrals {
        bigint referral_id PK
        bigint inviter_id FK
        varchar invited_email
        varchar token "unique"
        varchar message "optional"
        timestamp created_at
        timestamp expires_at
        timestamp joined_at "optional"
        bigint joined_user_id FK "optional"
    }
```

## Rules the database does not enforce

- An enrolment's group belongs to the same course: checked in `CourseGroupServiceImpl.assignGroups`.
- Only a student is an assistant (`enrollments.assistant`): checked in `EnrollmentServiceImpl.setAssistant` and `CourseAccessServiceImpl.canEditCourseContent`.
- A teacher's tutoring times do not overlap, and the end is after the start: checked in `TutoringServiceImpl.addSlot`.
- Only `users.role` and `enrollments.completion_status` have a check constraint. Other fixed values, such as `courses.status` and `question_type`, are checked by the application.
- Nothing is deleted by cascade in the database; `ContentCleanupServiceImpl` and JPA remove dependent rows (SCRUM-15).
