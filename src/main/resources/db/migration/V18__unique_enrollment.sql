-- Audit issue 22: two enrol requests at the same moment could enrol a student twice.
-- Keep one row per student and course: the one with a review, then a completed one, then
-- one with a grade, then one in a group (SCRUM-30), otherwise the oldest.
delete from enrollments where enrollment_id in (
    select enrollment_id from (
        select enrollment_id,
               row_number() over (
                   partition by student_id, course_id
                   order by case when rating is not null then 0 else 1 end,
                            case when completion_status = 'COMPLETED' then 0 else 1 end,
                            case when average_grade is not null then 0 else 1 end,
                            case when group_id is not null then 0 else 1 end,
                            enrollment_id) as position_in_pair
        from enrollments) ranked
    where position_in_pair > 1);

alter table enrollments add constraint uk_enrollments_student_course unique (student_id, course_id);
