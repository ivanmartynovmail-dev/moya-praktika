-- Store the student's own note with each audio practice report.
alter table public.practice_reports
  add column if not exists student_comment text;

notify pgrst, 'reload schema';
