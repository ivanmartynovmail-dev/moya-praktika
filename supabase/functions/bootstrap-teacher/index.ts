import { createClient } from "npm:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return Response.json({ error: "Method not allowed" }, { status: 405, headers: cors });

  const url = Deno.env.get("SUPABASE_URL")!;
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY")!;
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!serviceKey) return Response.json({ error: "Server is not configured" }, { status: 500, headers: cors });

  const authHeader = req.headers.get("Authorization");
  if (!authHeader) return Response.json({ error: "Unauthorized" }, { status: 401, headers: cors });

  const userClient = createClient(url, anonKey, { global: { headers: { Authorization: authHeader } } });
  const { data: { user }, error: userError } = await userClient.auth.getUser();
  if (userError || !user) return Response.json({ error: "Unauthorized" }, { status: 401, headers: cors });

  // One-time bootstrap is restricted to the exact owner email and requires that user to authenticate first.
  if ((user.email ?? "").toLowerCase() !== "ivanmartynovmail@gmail.com") {
    return Response.json({ error: "This account is not authorized for teacher setup" }, { status: 403, headers: cors });
  }

  const admin = createClient(url, serviceKey, { auth: { autoRefreshToken: false, persistSession: false } });
  const { data: existing, error: lookupError } = await admin.from("profiles").select("id,role").eq("id", user.id).maybeSingle();
  if (lookupError) return Response.json({ error: lookupError.message }, { status: 500, headers: cors });
  if (existing && existing.role !== "teacher") {
    return Response.json({ error: "A profile already exists with a different role" }, { status: 409, headers: cors });
  }
  if (!existing) {
    const { error } = await admin.from("profiles").insert({
      id: user.id,
      role: "teacher",
      display_name: "Иван"
    });
    if (error) return Response.json({ error: error.message }, { status: 500, headers: cors });
  }

  return Response.json({ success: true, role: "teacher" }, { status: 200, headers: cors });
});
