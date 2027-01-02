-- Preserve practice history while allowing the teacher to reset the visible statistics baseline per student.
create table if not exists public.practice_statistics_resets (
  student_id uuid primary key references public.students(id) on delete cascade,
  reset_at timestamptz not null default now(),
  reset_by uuid not null references public.profiles(id)
);

alter table public.practice_statistics_resets enable row level security;

drop policy if exists "practice_statistics_resets_read" on public.practice_statistics_resets;
create policy "practice_statistics_resets_read"
on public.practice_statistics_resets
for select to authenticated
using (public.can_access_student(student_id));

drop policy if exists "practice_statistics_resets_teacher_insert" on public.practice_statistics_resets;
create policy "practice_statistics_resets_teacher_insert"
on public.practice_statistics_resets
for insert to authenticated
with check (public.is_teacher_of_student(student_id) and reset_by = auth.uid());

drop policy if exists "practice_statistics_resets_teacher_update" on public.practice_statistics_resets;
create policy "practice_statistics_resets_teacher_update"
on public.practice_statistics_resets
for update to authenticated
using (public.is_teacher_of_student(student_id))
with check (public.is_teacher_of_student(student_id) and reset_by = auth.uid());

grant select, insert, update on public.practice_statistics_resets to authenticated;
