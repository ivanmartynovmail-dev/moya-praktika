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
  const { data: { user }, error: userError } = await userClient.auth.getUser();
  if (userError || !user) return Response.json({ error: "Unauthorized" }, { status: 401, headers: cors });

  const admin = createClient(url, serviceKey, { auth: { autoRefreshToken: false, persistSession: false } });
  const { data: profile } = await admin.from("profiles").select("role").eq("id", user.id).maybeSingle();
  if (profile?.role !== "teacher") return Response.json({ error: "Only a teacher can create student accounts" }, { status: 403, headers: cors });

  let body: { display_name?: string; notes?: string; login?: string; password?: string };
  try { body = await req.json(); } catch { return Response.json({ error: "Invalid JSON" }, { status: 400, headers: cors }); }
  const displayName = (body.display_name ?? "").trim();
  if (displayName.length < 2 || displayName.length > 100) return Response.json({ error: "Enter the student's name" }, { status: 400, headers: cors });

  const suffix = crypto.randomUUID().replaceAll("-", "").slice(0, 8);
  const login = (body.login ?? "").trim().toLowerCase() || `student${suffix}@students.moyapraktika.app`;
  const password = body.password || `Mp-${Array.from(crypto.getRandomValues(new Uint8Array(16)), byte => byte.toString(16).padStart(2, "0")).join("")}`;
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(login)) return Response.json({ error: "Логин должен быть адресом электронной почты" }, { status: 400, headers: cors });
  if (password.length < 8 || password.length > 72) return Response.json({ error: "Пароль должен содержать от 8 до 72 символов" }, { status: 400, headers: cors });
  const notes = (body.notes ?? "").trim();
  if (notes.length > 2000) return Response.json({ error: "Примечание не должно превышать 2000 символов" }, { status: 400, headers: cors });
  const { data: created, error: createError } = await admin.auth.admin.createUser({
    email: login, password, email_confirm: true, user_metadata: { display_name: displayName }
  });
  if (createError || !created.user) return Response.json({ error: createError?.message ?? "Could not create account" }, { status: 400, headers: cors });

  const { error: profileError } = await admin.from("profiles").insert({
    id: created.user.id, role: "student", display_name: displayName
  });
  if (profileError) {
    const { error: cleanupError } = await admin.auth.admin.deleteUser(created.user.id);
    if (cleanupError) {
      return Response.json({
        error: `Profile creation failed and the temporary auth account could not be removed: ${cleanupError.message}`
      }, { status: 500, headers: cors });
    }
    return Response.json({ error: profileError.message }, { status: 500, headers: cors });
  }

  const { data: student, error: studentError } = await admin.from("students").insert({
    teacher_id: user.id, user_id: created.user.id, display_name: displayName, notes
  }).select("id,display_name").single();
  if (studentError) {
    const { error: cleanupError } = await admin.auth.admin.deleteUser(created.user.id);
    if (cleanupError) {
      return Response.json({
        error: `Student record creation failed and the temporary auth account could not be removed: ${cleanupError.message}`
      }, { status: 500, headers: cors });
    }
    return Response.json({ error: studentError.message }, { status: 500, headers: cors });
  }

  return Response.json({ student, login, password }, { status: 201, headers: cors });
});
