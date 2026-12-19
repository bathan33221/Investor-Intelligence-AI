import { createClient } from "npm:@supabase/supabase-js@2.49.1";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json({ error: "Method not allowed" }, 405);

  try {
    const supabaseUrl = Deno.env.get("SUPABASE_URL");
    const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
    const geminiKey = Deno.env.get("GEMINI_API_KEY");
    if (!supabaseUrl || !anonKey || !geminiKey) return json({ error: "Server configuration is incomplete." }, 500);

    const token = (req.headers.get("Authorization") ?? "").replace(/^Bearer\s+/i, "");
    if (!token) return json({ error: "Authentication required." }, 401);

    const supabase = createClient(supabaseUrl, anonKey, {
      global: { headers: { Authorization: \`Bearer \${token}\` } },
      auth: { persistSession: false, autoRefreshToken: false },
    });
    const { data: authData, error: authError } = await supabase.auth.getUser(token);
    if (authError || !authData.user) return json({ error: "Invalid session." }, 401);

    const body = await req.json();
    const query = String(body?.query ?? "").trim();
    if (query.length < 5 || query.length > 500) {
      return json({ error: "Search query must be between 5 and 500 characters." }, 400);
    }

    // Free-tier-safe mode: Gemini generates search plans only. The user opens
    // the search engine and verifies public sources; no paid Search Grounding
    // or automated scraping is performed.
    const prompt = \`Create a practical public-web research plan to find BUSINESS or PROFESSIONAL prospects relevant to real-estate investment opportunities in Islamabad, Pakistan.
User's target: "\${query}"

Return JSON only:
{
 "target_profile": "short description of the most relevant prospect types",
 "search_queries": ["6 specific search phrases suitable for Google Search or LinkedIn search"],
 "verification_checklist": ["checks to confirm identity, professional role, business relevance and public source credibility"],
 "red_flags": ["signals that should prevent saving or qualifying a prospect"]
}

Do not invent or name real people or companies. Do not guess wealth, private finances, willingness to invest, personal phone numbers, private emails or home addresses. Search phrases should focus on public business/professional information, company founders, property developers, investment firms, business associations and overseas Pakistani business networks. Make the queries specific to Pakistan/Islamabad and the user's target.\`;

    const response = await fetch(
      "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=" + geminiKey,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          contents: [{ role: "user", parts: [{ text: prompt }] }],
          generationConfig: { responseMimeType: "application/json", temperature: 0.2 },
        }),
      },
    );
    if (!response.ok) {
      const detail = await response.text();
      console.error("Gemini research planner failed", response.status, detail.slice(0, 500));
      return json({ error: "Research planning is temporarily unavailable." }, 502);
    }

    const result = await response.json();
    const text = result?.candidates?.[0]?.content?.parts?.map((part: { text?: string }) => part.text ?? "").join("") ?? "";
    if (!text) return json({ error: "Research planner returned an empty response." }, 502);

    let plan;
    try { plan = JSON.parse(text); }
    catch { return json({ error: "Research plan could not be parsed. Please retry." }, 502); }

    const searchQueries = Array.isArray(plan.search_queries)
      ? plan.search_queries.map((q: unknown) => String(q).trim()).filter((q: string) => q.length > 0).slice(0, 8)
      : [];
    const checklist = (value: unknown) => Array.isArray(value)
      ? value.map((item: unknown) => String(item)).slice(0, 8)
      : [];

    const responseBody = {
      target_profile: String(plan.target_profile ?? ""),
      search_queries: searchQueries,
      verification_checklist: checklist(plan.verification_checklist),
      red_flags: checklist(plan.red_flags),
      mode: "guided_public_research",
      searched_at: new Date().toISOString(),
    };

    const { error: historyError } = await supabase.from("searches").insert({
      user_id: authData.user.id,
      query,
      filters: { mode: "guided_public_research" },
      results_count: searchQueries.length,
    });
    if (historyError) console.warn("Could not save search history", historyError.message);

    return json(responseBody);
  } catch (error) {
    console.error("discover-investors error", error);
    return json({ error: "Unexpected server error." }, 500);
  }
});

function json(value: unknown, status = 200) {
  return new Response(JSON.stringify(value), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}
