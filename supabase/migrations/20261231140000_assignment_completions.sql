-- Track completion of an assignment by its assigned student.
-- Safe to apply more than once; does not modify existing assignments or reports.

create unique index if not exists assignments_id_student_id_uq
  on public.assignments (id, student_id);

create table if not exists public.assignment_completions (
  assignment_id uuid not null,
  student_id uuid not null references public.students(id) on delete cascade,
  completed_at timestamptz not null default now(),
  constraint assignment_completions_pkey primary key (assignment_id, student_id),
  constraint assignment_completions_assignment_student_fkey
    foreign key (assignment_id, student_id)
    references public.assignments (id, student_id)
    on delete cascade
);

create index if not exists assignment_completions_student_id_idx
  on public.assignment_completions (student_id);

alter table public.assignment_completions enable row level security;

drop policy if exists "assignment_completions_select_access" on public.assignment_completions;
create policy "assignment_completions_select_access"
on public.assignment_completions
for select to authenticated
using (public.can_access_student(student_id));

drop policy if exists "assignment_completions_student_insert" on public.assignment_completions;
create policy "assignment_completions_student_insert"
on public.assignment_completions
for insert to authenticated
with check (
  exists (
    select 1
    from public.students s
    where s.id = assignment_completions.student_id
      and s.user_id = auth.uid()
  )
  and exists (
    select 1
    from public.assignments a
    where a.id = assignment_completions.assignment_id
      and a.student_id = assignment_completions.student_id
      and a.is_active = true
  )
);

drop policy if exists "assignment_completions_student_delete" on public.assignment_completions;
create policy "assignment_completions_student_delete"
on public.assignment_completions
for delete to authenticated
using (
  exists (
    select 1
    from public.students s
    where s.id = assignment_completions.student_id
      and s.user_id = auth.uid()
  )
);

grant select, insert, delete on public.assignment_completions to authenticated;

notify pgrst, 'reload schema';
