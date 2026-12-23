-- SCRUM-18: multiple-select (MSQ) and open (OEQ) questions; the new types are only
-- new values of exam_questions.question_type.
-- A teacher grades open answers: points and score stay null until that is done.
alter table exam_answers add column answer_text varchar(5000);
alter table exam_answers alter column points drop not null;
alter table exam_attempts alter column score drop not null;

-- The minimum grade when the exam was submitted, so changing it while an attempt
-- waits for grading does not change that attempt's result.
alter table exam_attempts add column minimum_grade double precision;
update exam_attempts set minimum_grade =
    (select e.minimum_grade from exams e where e.exam_id = exam_attempts.exam_id);
alter table exam_attempts alter column minimum_grade set not null;
