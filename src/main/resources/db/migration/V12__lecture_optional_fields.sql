-- SCRUM-54: a live lecture may have no video (the recording can be added later)
-- and whether a lecture has an assignment is the assignment_required flag (V8),
-- so the video URL and the assignment path become optional. The path also gets
-- the same length as the other links (it was varchar(50)).
alter table lectures alter column video_url drop not null;
alter table lectures alter column assignment_file_path drop not null;
alter table lectures alter column assignment_file_path set data type varchar(500);
