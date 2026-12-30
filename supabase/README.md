# Supabase backend — МОЯ ПРАКТИКА

Supabase project: `frmgkchcqywywrexnhmo`
Supabase project directory: `supabase/`

## Included
- Initial PostgreSQL schema for profiles, students, assignments, practice sessions, video metadata and comments.
- Row Level Security policies separating teacher and student access.
- Private Storage bucket `practice-videos` (not publicly readable).
- 500 MiB maximum object size; MP4, MOV and WebM MIME types.

## Apply the migration
The migration is in `supabase/migrations/`. It is source-controlled but is **not confirmed deployed** just because it exists in GitHub.

Use the Supabase GitHub integration's database-migration deployment flow if enabled, or apply the SQL in the Supabase Dashboard SQL Editor. Confirm the migration completed successfully before connecting the Android app.

## Account provisioning
Self-registration policies allow creation of student profiles only. Teacher profiles must be created by the project owner through a trusted administrative process. Do not let a public client assign itself the teacher role.

## Android configuration
Use the project URL and publishable key in the Android client. Never embed the database password, service_role key, or any secret key in the APK or Git repository.

## Important
This is the initial backend foundation. The Android app is not yet connected to these tables or Storage. Authentication, student invitation/account linking, upload queue, playback and teacher UI still need implementation and end-to-end testing.
