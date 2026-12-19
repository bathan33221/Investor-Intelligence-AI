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
      global: { headers: { Authorization: `Bearer ${token}` } },
      auth: { persistSession: false, autoRefreshToken: false },
    });
    const { data: authData, error: authError } = await supabase.auth.getUser(token);
    if (authError || !authData.user) return json({ error: "Invalid session." }, 401);

    const body = await req.json();
    const query = String(body?.query ?? "").trim();
    if (query.length < 5 || query.length > 500) {
      return json({ error: "Search query must be between 5 and 500 characters." }, 400);
    }

    const prompt = `Research publicly documented BUSINESS or PROFESSIONAL prospects relevant to real-estate investment opportunities in Islamabad, Pakistan. Search query: "${query}". Focus on business owners, founders, company executives, property developers, investment firms, diaspora business networks, and organizations that have publicly documented investment activity or stated interest. Do not infer a person's wealth, private finances, or willingness to invest. Do not provide private phone numbers, personal email addresses, home addresses, or hidden contact details. Only include a prospect when you can attach at least one credible public source URL and specific evidence. Do not invent names, roles, companies, facts, or URLs.

Return JSON only:
{
 "prospects": [
  {
   "name": "person or organization name",
   "organization": "company or organization, if verified",
   "role": "public professional role, if verified",
   "location": "public business location",
   "why_relevant": "short evidence-based explanation",
   "evidence": "specific public fact from source",
   "source_url": "direct source URL",
   "confidence": "low|medium|high"
  }
 ],
 "search_queries": ["queries actually used"],
 "limitations": ["important evidence gaps"]
}
Return at most 8 prospects. Prefer fewer verified results over speculative names. If no credible results exist, return an empty prospects array.`;

    const response = await fetch(
      "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=" + geminiKey,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          contents: [{ role: "user", parts: [{ text: prompt }] }],
          tools: [{ googleSearch: {} }],
          generationConfig: { responseMimeType: "application/json", temperature: 0.15 },
        }),
      },
    );
    if (!response.ok) {
      const detail = await response.text();
      console.error("Gemini discovery failed", response.status, detail.slice(0, 500));
      return json({ error: "Web research is temporarily unavailable." }, 502);
    }

    const result = await response.json();
    const candidate = result?.candidates?.[0];
    const text = candidate?.content?.parts?.map((part: { text?: string }) => part.text ?? "").join("") ?? "";
    if (!text) return json({ error: "Research returned no results." }, 502);

    let parsed;
    try { parsed = JSON.parse(text); }
    catch { return json({ error: "Research response could not be parsed. Please retry." }, 502); }

    const prospects = Array.isArray(parsed.prospects) ? parsed.prospects.slice(0, 8).filter((p: Record<string, unknown>) =>
      String(p.name ?? "").trim() && String(p.source_url ?? "").startsWith("http")
    ) : [];
    const metadata = candidate?.groundingMetadata ?? {};
    const citations = Array.isArray(metadata.groundingChunks)
      ? metadata.groundingChunks.map((chunk: any) => chunk.web).filter((web: any) => web?.uri).map((web: any) => ({
          title: String(web.title ?? web.uri),
          url: String(web.uri),
        }))
      : [];
    const searchQueries = Array.isArray(metadata.webSearchQueries)
      ? metadata.webSearchQueries.map((q: unknown) => String(q))
      : (Array.isArray(parsed.search_queries) ? parsed.search_queries.map((q: unknown) => String(q)) : []);

    return json({
      prospects,
      citations,
      search_queries: searchQueries,
      search_entry_point_html: metadata.searchEntryPoint?.renderedContent ?? null,
      limitations: Array.isArray(parsed.limitations) ? parsed.limitations : [],
      searched_at: new Date().toISOString(),
    });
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
