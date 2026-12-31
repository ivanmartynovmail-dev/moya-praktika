-- Lightweight practice reports: continuous audio plus optional timestamped snapshots.
create table if not exists public.practice_reports (
  id uuid primary key default gen_random_uuid(),
  session_id uuid not null references public.practice_sessions(id) on delete cascade,
  student_id uuid not null references public.students(id) on delete cascade,
  report_mode text not null check (report_mode in ('audio', 'audio_photos')),
  audio_storage_path text not null,
  duration_seconds integer not null default 0 check (duration_seconds >= 0),
  created_at timestamptz not null default now()
);

create table if not exists public.practice_report_frames (
  id uuid primary key default gen_random_uuid(),
  report_id uuid not null references public.practice_reports(id) on delete cascade,
  storage_path text not null,
  captured_at_seconds integer not null check (captured_at_seconds >= 0),
  created_at timestamptz not null default now()
);

create index if not exists practice_reports_student_created_idx
  on public.practice_reports(student_id, created_at desc);
create index if not exists practice_report_frames_report_time_idx
  on public.practice_report_frames(report_id, captured_at_seconds);

alter table public.practice_reports enable row level security;
alter table public.practice_report_frames enable row level security;

drop policy if exists "practice_reports_access" on public.practice_reports;
create policy "practice_reports_access" on public.practice_reports
for select to authenticated using (public.can_access_student(student_id));

drop policy if exists "practice_reports_student_insert" on public.practice_reports;
create policy "practice_reports_student_insert" on public.practice_reports
for insert to authenticated with check (
  exists (select 1 from public.students s
    where s.id = student_id and s.user_id = auth.uid())
);

drop policy if exists "practice_report_frames_access" on public.practice_report_frames;
create policy "practice_report_frames_access" on public.practice_report_frames
for select to authenticated using (
  exists (select 1 from public.practice_reports r
    where r.id = report_id and public.can_access_student(r.student_id))
);

drop policy if exists "practice_report_frames_student_insert" on public.practice_report_frames;
create policy "practice_report_frames_student_insert" on public.practice_report_frames
for insert to authenticated with check (
  exists (select 1 from public.practice_reports r
    join public.students s on s.id = r.student_id
    where r.id = report_id and s.user_id = auth.uid())
);

-- Keep report objects private and confined to the authenticated student's folder.
drop policy if exists "practice_report_storage_insert" on storage.objects;
create policy "practice_report_storage_insert" on storage.objects
for insert to authenticated with check (
  bucket_id = 'practice-videos'
  and exists (select 1 from public.students s
    where s.user_id = auth.uid()
      and storage.objects.name like s.id::text || '/reports/%')
);
