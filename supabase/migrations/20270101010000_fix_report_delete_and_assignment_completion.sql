-- Fix report deletion permissions and align completion upserts with the
-- original assignment_completions primary key (assignment_id).

drop policy if exists "practice_reports_teacher_delete" on public.practice_reports;
create policy "practice_reports_teacher_delete"
on public.practice_reports
for delete
to authenticated
using (public.is_teacher_of_student(student_id));

drop policy if exists "practice_report_storage_delete" on storage.objects;
create policy "practice_report_storage_delete"
on storage.objects
for delete
to authenticated
using (
  bucket_id = 'practice-videos'
  and (
    exists (
      select 1
      from public.practice_reports r
      where r.audio_storage_path = storage.objects.name
        and public.is_teacher_of_student(r.student_id)
    )
    or exists (
      select 1
      from public.practice_report_frames f
      join public.practice_reports r on r.id = f.report_id
      where f.storage_path = storage.objects.name
        and public.is_teacher_of_student(r.student_id)
    )
  )
);

grant delete on public.practice_reports to authenticated;
notify pgrst, 'reload schema';
