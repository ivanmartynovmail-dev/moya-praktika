import { createClient } from "npm:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return Response.json({ error: "Method not allowed" }, { status: 405, headers: cors });

  const url = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !anonKey || !serviceKey) return Response.json({ error: "Server is not configured" }, { status: 500, headers: cors });

  const authHeader = req.headers.get("Authorization");
  if (!authHeader) return Response.json({ error: "Unauthorized" }, { status: 401, headers: cors });
  const userClient = createClient(url, anonKey, { global: { headers: { Authorization: authHeader } } });
  const { data: { user }, error: authError } = await userClient.auth.getUser();
  if (authError || !user) return Response.json({ error: "Unauthorized" }, { status: 401, headers: cors });

  const admin = createClient(url, serviceKey, { auth: { autoRefreshToken: false, persistSession: false } });
  const { data: profile } = await admin.from("profiles").select("role").eq("id", user.id).maybeSingle();
  if (profile?.role !== "teacher") return Response.json({ error: "Only a teacher can delete students" }, { status: 403, headers: cors });

  let body: { student_id?: string };
  try { body = await req.json(); } catch { return Response.json({ error: "Invalid JSON" }, { status: 400, headers: cors }); }
  const studentId = (body.student_id ?? "").trim();
  if (!studentId) return Response.json({ error: "Student ID is required" }, { status: 400, headers: cors });

  const { data: student, error: findError } = await admin.from("students")
    .select("id,user_id").eq("id", studentId).eq("teacher_id", user.id).maybeSingle();
  if (findError || !student) return Response.json({ error: "Student not found" }, { status: 404, headers: cors });

  const storage = admin.storage.from("practice-videos");
  const paths: string[] = [];
  const prefixes = [studentId];
  while (prefixes.length > 0) {
    const prefix = prefixes.pop()!;
    for (let offset = 0; ; offset += 100) {
      const { data: files, error: filesError } = await storage.list(prefix, { limit: 100, offset });
      if (filesError) return Response.json({ error: `Could not list student files: ${filesError.message}` }, { status: 500, headers: cors });
      for (const file of files ?? []) {
        if (file.id) paths.push(`${prefix}/${file.name}`);
        else prefixes.push(`${prefix}/${file.name}`);
      }
      if ((files?.length ?? 0) < 100) break;
    }
  }
  for (let start = 0; start < paths.length; start += 100) {
    const { error: storageDeleteError } = await storage.remove(paths.slice(start, start + 100));
    if (storageDeleteError) return Response.json({ error: `Could not delete student files: ${storageDeleteError.message}` }, { status: 500, headers: cors });
  }

  if (student.user_id) {
    const { error: authDeleteError } = await admin.auth.admin.deleteUser(student.user_id);
    if (authDeleteError) return Response.json({ error: authDeleteError.message }, { status: 500, headers: cors });
  }
  const { error: deleteError } = await admin.from("students").delete().eq("id", studentId).eq("teacher_id", user.id);
  if (deleteError) return Response.json({ error: deleteError.message }, { status: 500, headers: cors });
  return Response.json({ success: true }, { headers: cors });
});
