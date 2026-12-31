-- Allow the report MIME types while retaining the existing video types.
update storage.buckets
set allowed_mime_types = array['video/mp4', 'video/quicktime', 'video/webm', 'audio/mp4', 'image/jpeg']
where id = 'practice-videos';

-- Require each report's session to belong to the same student.
create unique index if not exists practice_sessions_id_student_idx
  on public.practice_sessions(id, student_id);

alter table public.practice_reports
  drop constraint if exists practice_reports_session_id_fkey;

alter table public.practice_reports
  add constraint practice_reports_session_student_fkey
  foreign key (session_id, student_id)
  references public.practice_sessions(id, student_id)
  on delete cascade;

-- Report objects remain private and readable only by the report's student or teacher.
drop policy if exists "practice_report_storage_read" on storage.objects;
create policy "practice_report_storage_read" on storage.objects
for select to authenticated using (
  bucket_id = 'practice-videos'
  and (
    exists (
      select 1
      from public.practice_reports r
      where r.audio_storage_path = storage.objects.name
        and storage.objects.name like r.student_id::text || '/reports/%'
        and public.can_access_student(r.student_id)
    )
    or exists (
      select 1
      from public.practice_report_frames f
      join public.practice_reports r on r.id = f.report_id
      where f.storage_path = storage.objects.name
        and storage.objects.name like r.student_id::text || '/reports/%'
        and public.can_access_student(r.student_id)
    )
  )
);
