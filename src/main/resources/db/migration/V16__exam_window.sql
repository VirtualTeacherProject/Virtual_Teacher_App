-- SCRUM-17: when an entrance exam can be taken. Null means no limit on that side,
-- so exams that already exist stay open.
alter table exams add column opens_at timestamp(6);
alter table exams add column closes_at timestamp(6);
