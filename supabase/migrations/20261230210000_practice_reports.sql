-- Add student completion tracking without granting students write access to assignments.
create table if not exists public.assignment_completions (
  assignment_id uuid primary key references public.assignments(id) on delete cascade,
  student_id uuid not null references public.students(id) on delete cascade,
  completed_at timestamptz not null default now()
);

create index if not exists assignment_completions_student_idx
  on public.assignment_completions(student_id, completed_at desc);

alter table public.assignment_completions enable row level security;

create or replace function public.validate_video_storage_path()
returns trigger language plpgsql set search_path = public
as $$
begin
  if new.storage_path not like new.student_id::text || '/%' then
    raise exception 'Video storage path must be inside the student folder';
  end if;
  return new;
end;
$$;

drop trigger if exists validate_video_storage_path on public.video_assets;
create trigger validate_video_storage_path
before insert or update of student_id, storage_path on public.video_assets
for each row execute function public.validate_video_storage_path();

drop policy if exists "assignment_completions_access" on public.assignment_completions;
create policy "assignment_completions_access" on public.assignment_completions
for select to authenticated using (public.can_access_student(student_id));

drop policy if exists "assignment_completions_student_insert" on public.assignment_completions;
create policy "assignment_completions_student_insert" on public.assignment_completions
for insert to authenticated with check (
  exists (
    select 1
    from public.students s
    join public.assignments a on a.student_id = s.id
    where s.id = public.assignment_completions.student_id
      and s.user_id = auth.uid()
      and a.id = public.assignment_completions.assignment_id
      and a.student_id = public.assignment_completions.student_id
  )
);

drop policy if exists "assignment_completions_student_delete" on public.assignment_completions;
create policy "assignment_completions_student_delete" on public.assignment_completions
for delete to authenticated using (
  exists (
    select 1 from public.students s
    where s.id = public.assignment_completions.student_id
      and s.user_id = auth.uid()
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
) with check (
  bucket_id = 'practice-videos'
  and exists (
    select 1 from public.students s
    where s.user_id = auth.uid()
      and storage.objects.name like s.id::text || '/%'
  )
);

drop policy if exists "sessions_student_delete" on public.practice_sessions;
create policy "sessions_student_delete" on public.practice_sessions
for delete to authenticated using (
  exists (
    select 1 from public.students s
    where s.id = practice_sessions.student_id and s.user_id = auth.uid()
  )
);

drop policy if exists "sessions_student_insert" on public.practice_sessions;
create policy "sessions_student_insert" on public.practice_sessions
for insert to authenticated with check (
  exists (
    select 1 from public.students s
    where s.id = public.practice_sessions.student_id
      and s.user_id = auth.uid()
      and (
        public.practice_sessions.assignment_id is null
        or exists (
          select 1 from public.assignments a
          where a.id = public.practice_sessions.assignment_id
            and a.student_id = public.practice_sessions.student_id
        )
      )
  )
);

drop policy if exists "comments_insert_authorized" on public.video_comments;
create policy "comments_insert_teacher" on public.video_comments
for insert to authenticated with check (
  author_id = auth.uid()
  and exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'teacher')
  and public.can_access_video(video_id)
);

drop policy if exists "comments_author_update" on public.video_comments;
create policy "comments_teacher_update" on public.video_comments
for update to authenticated using (
  author_id = auth.uid()
  and exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'teacher')
) with check (
  author_id = auth.uid()
  and exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'teacher')
  and public.can_access_video(video_id)
);
