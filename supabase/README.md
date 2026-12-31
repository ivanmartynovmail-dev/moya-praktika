# Supabase backend — МОЯ ПРАКТИКА

Supabase project: `frmgkchcqywywrexnhmo`
Supabase project directory: `supabase/`

## Included
- PostgreSQL schema for profiles, students, assignments, practice sessions, video metadata and comments.
- Row Level Security policies separating teacher and student access, including assignment completion and teacher-only video comments.
- Private Storage bucket `practice-videos` (not publicly readable), with a 500 MiB object limit and MP4, MOV and WebM MIME types.
- Edge Functions for teacher bootstrap and student account creation, listing, update and deletion.

## Apply the migration
The migration is in `supabase/migrations/`. It is source-controlled but is **not confirmed deployed** just because it exists in GitHub.

Use the Supabase GitHub integration's database-migration deployment flow if enabled, or apply the SQL in the Supabase Dashboard SQL Editor. Confirm the migration completed successfully before connecting the Android app.

## Account provisioning
Self-registration policies allow creation of student profiles only. Teacher profiles must be created by the project owner through a trusted administrative process. Do not let a public client assign itself the teacher role.

The optional `bootstrap-teacher` function additionally requires the authenticated user's UUID to match the server-side `SUPABASE_BOOTSTRAP_TEACHER_ID` Function Secret. It is no longer authorized by a hard-coded email address.

## Android configuration
Use the project URL and publishable key in the Android client. Never embed the database password, service_role key, or any secret key in the APK or Git repository.

## Android integration and limitations
The Android app uses the authenticated user's access token for assignment queries, video upload, signed playback URLs and teacher feedback. Video objects are stored under the linked student's UUID folder; database RLS and a storage-path trigger tie metadata to that folder.

The current upload is a single HTTP request, not a resumable queue. Password recovery, token refresh, parental consent and retention/deletion policy still need product-owner decisions. Apply and verify the migrations and deploy the functions before testing the app; repository state alone does not prove the remote Supabase project is configured.
