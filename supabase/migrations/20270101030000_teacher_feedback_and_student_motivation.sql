-- Let the teacher leave a written response on each audio practice report.
alter table public.practice_reports
  add column if not exists teacher_comment text;

drop policy if exists "practice_reports_teacher_update" on public.practice_reports;
create policy "practice_reports_teacher_update"
on public.practice_reports
for update
to authenticated
using (public.is_teacher_of_student(student_id))
with check (public.is_teacher_of_student(student_id));

grant update (teacher_comment) on public.practice_reports to authenticated;
notify pgrst, 'reload schema';
