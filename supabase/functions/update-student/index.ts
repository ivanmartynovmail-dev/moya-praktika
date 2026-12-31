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
  if (profile?.role !== "teacher") return Response.json({ error: "Only a teacher can edit students" }, { status: 403, headers: cors });
  let body: { student_id?: string; display_name?: string; notes?: string; login?: string; password?: string; issue_new_password?: boolean };
  try { body = await req.json(); } catch { return Response.json({ error: "Invalid JSON" }, { status: 400, headers: cors }); }
  const studentId = (body.student_id ?? "").trim();
  const name = (body.display_name ?? "").trim();
  if (!studentId || name.length < 2 || name.length > 100) return Response.json({ error: "Check the student details" }, { status: 400, headers: cors });
  if (body.password && (body.password.length < 8 || body.password.length > 72)) return Response.json({ error: "Password must contain 8 to 72 characters" }, { status: 400, headers: cors });
  const notes = (body.notes ?? "").trim();
  if (notes.length > 2000) return Response.json({ error: "Notes must not exceed 2000 characters" }, { status: 400, headers: cors });
  const { data: student, error: findError } = await admin.from("students").select("id,user_id").eq("id", studentId).eq("teacher_id", user.id).maybeSingle();
  if (findError || !student) return Response.json({ error: "Student not found" }, { status: 404, headers: cors });
  if (!student.user_id) return Response.json({ error: "Student account is not linked" }, { status: 409, headers: cors });
  const { data: authUser, error: authUserError } = await admin.auth.admin.getUserById(student.user_id);
  if (authUserError || !authUser.user?.email) return Response.json({ error: "Student login could not be loaded" }, { status: 500, headers: cors });
  const changes: { email?: string; email_confirm?: boolean; password?: string; user_metadata?: Record<string, unknown> } = { user_metadata: { display_name: name } };
  let resultingLogin = authUser.user.email;
  if (body.login?.trim()) {
    const login = body.login.trim().toLowerCase();
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(login)) return Response.json({ error: "Enter a valid login email" }, { status: 400, headers: cors });
    changes.email = login;
    changes.email_confirm = true;
    resultingLogin = login;
  }
  const password = body.issue_new_password
    ? `Mp-${Array.from(crypto.getRandomValues(new Uint8Array(16)), byte => byte.toString(16).padStart(2, "0")).join("")}`
    : body.password || undefined;
  if (password) changes.password = password;
  const { error: authUpdateError } = await admin.auth.admin.updateUserById(student.user_id, changes);
  if (authUpdateError) return Response.json({ error: authUpdateError.message }, { status: 400, headers: cors });
  const { error: profileUpdateError } = await admin.from("profiles").update({ display_name: name }).eq("id", student.user_id);
  if (profileUpdateError) return Response.json({ error: profileUpdateError.message }, { status: 500, headers: cors });
  const { error: studentUpdateError } = await admin.from("students").update({ display_name: name, notes }).eq("id", studentId).eq("teacher_id", user.id);
  if (studentUpdateError) return Response.json({ error: studentUpdateError.message }, { status: 500, headers: cors });
  return Response.json({ success: true, login: resultingLogin, password: password ?? null });
});
