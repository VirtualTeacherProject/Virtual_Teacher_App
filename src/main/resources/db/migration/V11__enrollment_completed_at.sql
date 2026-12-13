-- SCRUM-47: the date a course was completed, printed on the PDF certificate.
alter table enrollments add column completed_at timestamp(6);
