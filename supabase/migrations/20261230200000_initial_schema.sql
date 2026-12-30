-- МОЯ ПРАКТИКА: initial backend schema
-- Apply with Supabase CLI or SQL Editor. Never put service_role keys in the app.

create extension if not exists pgcrypto;

create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  role text not null check (role in ('teacher','student')),
  display_name text not null default '',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.students (
  id uuid primary key default gen_random_uuid(),
  teacher_id uuid not null references public.profiles(id) on delete cascade,
  user_id uuid unique references public.profiles(id) on delete set null,
  display_name text not null,
  notes text not null default '',
  is_active boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.assignments (
  id uuid primary key default gen_random_uuid(),
  teacher_id uuid not null references public.profiles(id) on delete cascade,
  student_id uuid not null references public.students(id) on delete cascade,
  title text not null,
  description text not null default '',
  due_date date,
  is_active boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.practice_sessions (
  id uuid primary key default gen_random_uuid(),
  student_id uuid not null references public.students(id) on delete cascade,
  assignment_id uuid references public.assignments(id) on delete set null,
  started_at timestamptz not null default now(),
  duration_seconds integer not null default 0 check (duration_seconds >= 0),
  note text not null default '',
  created_at timestamptz not null default now()
);

create table if not exists public.video_assets (
  id uuid primary key default gen_random_uuid(),
  session_id uuid not null references public.practice_sessions(id) on delete cascade,
  student_id uuid not null references public.students(id) on delete cascade,
  storage_path text not null unique,
  duration_seconds integer not null default 0 check (duration_seconds >= 0),
  upload_status text not null default 'uploaded'
    check (upload_status in ('queued','uploading','uploaded','failed')),
  created_at timestamptz not null default now()
);

create table if not exists public.video_comments (
  id uuid primary key default gen_random_uuid(),
  video_id uuid not null references public.video_assets(id) on delete cascade,
  author_id uuid not null references public.profiles(id) on delete cascade,
  body text not null,
  created_at timestamptz not null default now()
);

create index if not exists students_teacher_id_idx on public.students(teacher_id);
create index if not exists assignments_student_id_idx on public.assignments(student_id);
create index if not exists sessions_student_started_idx on public.practice_sessions(student_id, started_at desc);
create index if not exists videos_session_id_idx on public.video_assets(session_id);
create index if not exists comments_video_created_idx on public.video_comments(video_id, created_at);

create or replace function public.is_teacher_of_student(target_student uuid)
returns boolean language sql stable security definer set search_path = public
as $$
  select exists (
    select 1 from public.students s
    where s.id = target_student and s.teacher_id = auth.uid()
  );
$$;

create or replace function public.can_access_student(target_student uuid)
returns boolean language sql stable security definer set search_path = public
as $$
  select exists (
    select 1 from public.students s
    where s.id = target_student
      and (s.teacher_id = auth.uid() or s.user_id = auth.uid())
  );
$$;

create or replace function public.can_access_video(target_video uuid)
returns boolean language sql stable security definer set search_path = public
as $$
  select exists (
    select 1 from public.video_assets v
    where v.id = target_video and public.can_access_student(v.student_id)
  );
$$;

alter table public.profiles enable row level security;
alter table public.students enable row level security;
alter table public.assignments enable row level security;
alter table public.practice_sessions enable row level security;
alter table public.video_assets enable row level security;
alter table public.video_comments enable row level security;

drop policy if exists "profiles_select_self_or_teacher" on public.profiles;
create policy "profiles_select_self_or_teacher" on public.profiles
for select to authenticated using (
  id = auth.uid()
  or exists (select 1 from public.students s where s.user_id = profiles.id and s.teacher_id = auth.uid())
);

drop policy if exists "profiles_insert_self" on public.profiles;
-- Public self-registration may create student profiles only.
-- Teacher accounts must be provisioned by the project owner through a trusted admin process.
create policy "profiles_insert_self" on public.profiles
for insert to authenticated with check (id = auth.uid() and role = 'student');

drop policy if exists "profiles_update_self" on public.profiles;
create policy "profiles_update_self" on public.profiles
for update to authenticated using (id = auth.uid()) with check (id = auth.uid() and role = (select p.role from public.profiles p where p.id = auth.uid()));

drop policy if exists "students_teacher_or_linked_student" on public.students;
create policy "students_teacher_or_linked_student" on public.students
for select to authenticated using (teacher_id = auth.uid() or user_id = auth.uid());

drop policy if exists "students_teacher_insert" on public.students;
create policy "students_teacher_insert" on public.students
for insert to authenticated with check (
  teacher_id = auth.uid()
  and exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'teacher')
);

drop policy if exists "students_teacher_update" on public.students;
create policy "students_teacher_update" on public.students
for update to authenticated using (teacher_id = auth.uid()) with check (teacher_id = auth.uid());

drop policy if exists "students_teacher_delete" on public.students;
create policy "students_teacher_delete" on public.students
for delete to authenticated using (teacher_id = auth.uid());

drop policy if exists "assignments_access" on public.assignments;
create policy "assignments_access" on public.assignments
for select to authenticated using (teacher_id = auth.uid() or public.can_access_student(student_id));

drop policy if exists "assignments_teacher_insert" on public.assignments;
create policy "assignments_teacher_insert" on public.assignments
for insert to authenticated with check (teacher_id = auth.uid() and public.is_teacher_of_student(student_id));

drop policy if exists "assignments_teacher_update" on public.assignments;
create policy "assignments_teacher_update" on public.assignments
for update to authenticated using (teacher_id = auth.uid()) with check (teacher_id = auth.uid() and public.is_teacher_of_student(student_id));

drop policy if exists "assignments_teacher_delete" on public.assignments;
create policy "assignments_teacher_delete" on public.assignments
for delete to authenticated using (teacher_id = auth.uid());

drop policy if exists "sessions_access" on public.practice_sessions;
create policy "sessions_access" on public.practice_sessions
for select to authenticated using (public.can_access_student(student_id));

drop policy if exists "sessions_student_insert" on public.practice_sessions;
create policy "sessions_student_insert" on public.practice_sessions
for insert to authenticated with check (
  exists (select 1 from public.students s where s.id = student_id and s.user_id = auth.uid())
);

drop policy if exists "sessions_teacher_update" on public.practice_sessions;
create policy "sessions_teacher_update" on public.practice_sessions
for update to authenticated using (public.is_teacher_of_student(student_id))
with check (public.is_teacher_of_student(student_id));

drop policy if exists "videos_access" on public.video_assets;
create policy "videos_access" on public.video_assets
for select to authenticated using (public.can_access_student(student_id));

drop policy if exists "videos_student_insert" on public.video_assets;
create policy "videos_student_insert" on public.video_assets
for insert to authenticated with check (
  exists (select 1 from public.students s where s.id = student_id and s.user_id = auth.uid())
  and exists (select 1 from public.practice_sessions ps where ps.id = session_id and ps.student_id = student_id)
);

drop policy if exists "videos_teacher_update" on public.video_assets;
create policy "videos_teacher_update" on public.video_assets
for update to authenticated using (public.is_teacher_of_student(student_id))
with check (public.is_teacher_of_student(student_id));

drop policy if exists "comments_access" on public.video_comments;
create policy "comments_access" on public.video_comments
for select to authenticated using (public.can_access_video(video_id));

drop policy if exists "comments_insert_authorized" on public.video_comments;
create policy "comments_insert_authorized" on public.video_comments
for insert to authenticated with check (
  author_id = auth.uid() and public.can_access_video(video_id)
);

drop policy if exists "comments_author_update" on public.video_comments;
create policy "comments_author_update" on public.video_comments
for update to authenticated using (author_id = auth.uid())
with check (author_id = auth.uid() and public.can_access_video(video_id));

-- Private bucket: videos are never publicly readable.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('practice-videos', 'practice-videos', false, 524288000, array['video/mp4','video/quicktime','video/webm'])
on conflict (id) do update set public = false;

drop policy if exists "practice_video_read" on storage.objects;
create policy "practice_video_read" on storage.objects
for select to authenticated using (
  bucket_id = 'practice-videos'
  and exists (
    select 1 from public.video_assets v
    where v.storage_path = storage.objects.name
      and public.can_access_student(v.student_id)
  )
);

drop policy if exists "practice_video_upload" on storage.objects;
create policy "practice_video_upload" on storage.objects
for insert to authenticated with check (
  bucket_id = 'practice-videos'
  and exists (
    select 1 from public.students s
    where s.user_id = auth.uid()
      and storage.objects.name like s.id::text || '/%'
  )
);

drop policy if exists "practice_video_update" on storage.objects;
create policy "practice_video_update" on storage.objects
for update to authenticated using (
  bucket_id = 'practice-videos'
  and exists (
    select 1 from public.students s
    where s.user_id = auth.uid()
      and storage.objects.name like s.id::text || '/%'
  )
) with check (bucket_id = 'practice-videos');

drop policy if exists "practice_video_delete" on storage.objects;
create policy "practice_video_delete" on storage.objects
for delete to authenticated using (
  bucket_id = 'practice-videos'
  and exists (
    select 1 from public.students s
    where s.user_id = auth.uid()
      and storage.objects.name like s.id::text || '/%'
  )
);
