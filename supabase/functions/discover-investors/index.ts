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
    const tavilyKey = Deno.env.get("TAVILY_API_KEY");
    if (!supabaseUrl || !anonKey || !geminiKey || !tavilyKey) {
      return json({ error: "Server configuration is incomplete. Check Gemini and Tavily secrets in Supabase." }, 500);
    }

    const token = (req.headers.get("Authorization") ?? "").replace(/^Bearer\s+/i, "");
    if (!token) return json({ error: "Authentication required." }, 401);

    const supabase = createClient(supabaseUrl, anonKey, {
      global: { headers: { Authorization: "Bearer " + token } },
      auth: { persistSession: false, autoRefreshToken: false },
    });
    const { data: authData, error: authError } = await supabase.auth.getUser(token);
    if (authError || !authData.user) return json({ error: "Invalid session." }, 401);

    const body = await req.json();
    const query = String(body?.query ?? "").trim();
    if (query.length < 5 || query.length > 4000) {
      return json({ error: "Search query must be between 5 and 500 characters." }, 400);
    }

    const prompt = "You are a buyer-intent research planner for an Islamabad property seller. Find potential END BUYERS who may personally purchase a home, apartment, plot or investment property. The user wants BOTH personal-use buyers and direct property investors, with ALL budgets.\\n" +
      "STRICT EXCLUSIONS: Do NOT target real-estate agents, property dealers, brokers, builders, developers, construction companies or property marketing firms. They are not the intended buyers.\\n" +
      "User target brief: " + query + "\\n\\n" +
      "Return JSON only with target_profile, search_queries (exactly 4 specific buyer-intent search phrases), verification_checklist and red_flags.\\n" +
      "Search for explicit public buying signals: people publicly asking to buy a house, apartment or plot in Islamabad; published buyer requirements; public property purchase inquiries; first-home or family-home purchase requests; and people publicly discussing their own planned property purchase or investment purchase. Include overseas Pakistanis only when a public source shows their own purchase interest. Search public forums, classified buyer requests, public Q&A, indexed public posts and reputable publications. Use phrases such as looking to buy, want to purchase, apartment required, house required, buyer requirement, with Islamabad and property types.\\n" +
      "Do not infer buying intent from wealth, job title, nationality, location, company prestige or profession. Do not invent people. Do not seek or expose private phone numbers, hidden emails, home addresses or personal data. Only public contact channels intentionally published for business contact may be noted. Prioritize pages that show a direct buying request and retain the original source URL. Clearly flag weak or indirect evidence.";

    const geminiResponse = await fetch(
      "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.7-flash:generateContent?key=" + encodeURIComponent(geminiKey),
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          contents: [{ role: "user", parts: [{ text: prompt }] }],
          generationConfig: { responseMimeType: "application/json", temperature: 0.2 },
        }),
      },
    );
    if (!geminiResponse.ok) {
      const detail = await geminiResponse.text();
      console.error("Gemini research planner failed", geminiResponse.status, detail.slice(0, 500));
      return json({ error: "AI research planning failed. Check the Gemini API key and quota." }, 502);
    }

    const geminiData = await geminiResponse.json();
    const generatedText = geminiData?.candidates?.[0]?.content?.parts
      ?.map((part: { text?: string }) => part.text ?? "").join("") ?? "";
    if (!generatedText) return json({ error: "Research planner returned an empty response." }, 502);

    let plan: Record<string, unknown>;
    try { plan = JSON.parse(generatedText); }
    catch { return json({ error: "Research plan could not be parsed. Please retry." }, 502); }

    const searchQueries: string[] = Array.isArray(plan.search_queries)
      ? [...new Set((plan.search_queries as unknown[]).map((q: unknown) => String(q).trim()).filter((q: string) => q.length >= 4))].slice(0, 4)
      : [];
    if (searchQueries.length === 0) searchQueries.push(query);

    const searchResponses = await Promise.all(searchQueries.map(async (searchQuery: string) => {
      try {
        const response = await fetch("https://api.tavily.com/search", {
          method: "POST",
          headers: {
            "Authorization": "Bearer " + tavilyKey,
            "Content-Type": "application/json",
          },
          body: JSON.stringify({
            query: searchQuery,
            search_depth: "basic",
            topic: "general",
            max_results: 5,
            include_answer: false,
            include_raw_content: false,
            include_images: false,
          }),
        });
        if (!response.ok) {
          const detail = await response.text();
          console.error("Tavily search failed", response.status, detail.slice(0, 300));
          return { query: searchQuery, results: [], failed: true };
        }
        const data = await response.json();
        return { query: searchQuery, results: Array.isArray(data.results) ? data.results : [], failed: false };
      } catch (error) {
        console.error("Tavily request error", error);
        return { query: searchQuery, results: [], failed: true };
      }
    }));

    const seen = new Set<string>();
    const webResults: Array<Record<string, unknown>> = [];
    for (const batch of searchResponses) {
      for (const item of batch.results) {
        const rawUrl = String(item.url ?? "").trim();
        let parsedUrl: URL;
        try { parsedUrl = new URL(rawUrl); } catch { continue; }
        if (parsedUrl.protocol !== "https:" && parsedUrl.protocol !== "http:") continue;
        const canonicalUrl = parsedUrl.toString();
        if (seen.has(canonicalUrl)) continue;
        seen.add(canonicalUrl);
        webResults.push({
          title: String(item.title ?? "Untitled source").slice(0, 240),
          url: canonicalUrl,
          snippet: String(item.content ?? "").slice(0, 1200),
          score: Number(item.score) || 0,
          matched_query: batch.query,
          domain: parsedUrl.hostname,
        });
        if (webResults.length >= 20) break;
      }
      if (webResults.length >= 20) break;
    }

    if (webResults.length === 0) {
      return json({ error: "Live search returned no usable webpages. Check the Tavily key/quota or try a more specific target." }, 502);
    }

    const list = (value: unknown) => Array.isArray(value)
      ? value.map((item: unknown) => String(item)).slice(0, 8)
      : [];
    const responseBody = {
      target_profile: String(plan.target_profile ?? ""),
      search_queries: searchQueries,
      verification_checklist: list(plan.verification_checklist),
      red_flags: list(plan.red_flags),
      web_results: webResults,
      mode: "live_public_web_search",
      searched_at: new Date().toISOString(),
      search_queries_succeeded: searchResponses.filter((item) => !item.failed).length,
    };

    const { error: historyError } = await supabase.from("searches").insert({
      user_id: authData.user.id,
      query,
      filters: { mode: "live_public_web_search" },
      results_count: webResults.length,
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
