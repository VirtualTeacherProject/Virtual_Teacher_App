-- SCRUM-37: a student who helps with the content of a course they are enrolled in. The flag
-- is a column of the enrolment, so it counts for that course only and ends with the enrolment.
alter table enrollments add column assistant boolean default false not null;
