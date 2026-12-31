import { createClient } from "npm:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, OPTIONS",
};

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "GET") return Response.json({ error: "Method not allowed" }, { status: 405, headers: cors });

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
  const { data: profile, error: profileError } = await admin.from("profiles").select("role").eq("id", user.id).maybeSingle();
  if (profileError) return Response.json({ error: profileError.message }, { status: 500, headers: cors });
  if (profile?.role !== "teacher") return Response.json({ error: "Only a teacher can view student accounts" }, { status: 403, headers: cors });

  const { data: students, error: studentsError } = await admin.from("students")
    .select("id,display_name,notes,user_id,is_active,created_at")
    .eq("teacher_id", user.id).eq("is_active", true).order("display_name");
  if (studentsError) return Response.json({ error: studentsError.message }, { status: 500, headers: cors });

  const results: Array<Record<string, unknown>> = [];
  for (const student of students ?? []) {
    if (!student.user_id) {
      results.push({ ...student, login: null });
      continue;
    }
    const { data: authUser, error } = await admin.auth.admin.getUserById(student.user_id);
    if (error) return Response.json({ error: `Could not load student login: ${error.message}` }, { status: 500, headers: cors });
    results.push({ ...student, login: authUser.user?.email ?? null });
  }
  return Response.json(results, { status: 200, headers: cors });
});
