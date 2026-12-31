-- Allow only the assigned teacher to delete a practice report.
drop policy if exists "practice_reports_teacher_delete" on public.practice_reports;
create policy "practice_reports_teacher_delete"
on public.practice_reports
for delete
to authenticated
using (
  exists (
    select 1
    from public.students s
    where s.id = student_id
      and s.teacher_id = auth.uid()
  )
);

-- Allow the assigned teacher to remove files referenced by that report.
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
      join public.students s on s.id = r.student_id
      where r.audio_storage_path = storage.objects.name
        and s.teacher_id = auth.uid()
    )
    or exists (
      select 1
      from public.practice_report_frames f
      join public.practice_reports r on r.id = f.report_id
      join public.students s on s.id = r.student_id
      where f.storage_path = storage.objects.name
        and s.teacher_id = auth.uid()
    )
  )
);
