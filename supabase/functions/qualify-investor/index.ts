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
    if (!supabaseUrl || !anonKey || !geminiKey) {
      return json({ error: "Server configuration is incomplete." }, 500);
    }

    const authHeader = req.headers.get("Authorization") ?? "";
    const token = authHeader.replace(/^Bearer\s+/i, "");
    if (!token) return json({ error: "Authentication required." }, 401);

    const supabase = createClient(supabaseUrl, anonKey, {
      global: { headers: { Authorization: `Bearer ${token}` } },
      auth: { persistSession: false, autoRefreshToken: false },
    });
    const { data: userData, error: userError } = await supabase.auth.getUser(token);
    if (userError || !userData.user) return json({ error: "Invalid session." }, 401);

    const body = await req.json();
    const lead = body?.lead;
    if (!lead || typeof lead !== "object" || !String(lead.full_name ?? "").trim()) {
      return json({ error: "A lead name and profile details are required." }, 400);
    }

    const prompt = `You are a cautious real-estate investor lead analyst. Evaluate only the supplied evidence. Do not infer wealth, intent, or ability to invest from a job title, nationality, location, company prestige, or social profile alone. Never invent facts or contact details. Return valid JSON only with this schema:
{
 "score": integer 0-100,
 "confidence": "low"|"medium"|"high",
 "fit": "strong"|"possible"|"weak"|"insufficient_evidence",
 "rationale": "short evidence-based explanation",
 "positive_signals": ["..."],
 "risk_flags": ["..."],
 "missing_information": ["..."],
 "recommended_next_questions": ["..."]
}
Score actual investment intent and evidence of capacity separately in rationale. If evidence is thin, use low confidence and a conservative score. This is a lead-prioritization aid, not financial, legal, or credit advice.
Lead evidence (user supplied):
${JSON.stringify(lead).slice(0, 12000)}`;

    const response = await fetch(
      `https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=${geminiKey}`,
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
      console.error("Gemini request failed", response.status, detail.slice(0, 500));
      return json({ error: "AI qualification is temporarily unavailable." }, 502);
    }
    const result = await response.json();
    const text = result?.candidates?.[0]?.content?.parts?.[0]?.text;
    if (!text) return json({ error: "AI returned an empty result." }, 502);

    let assessment;
    try { assessment = JSON.parse(text); }
    catch { return json({ error: "AI response could not be parsed. Please retry." }, 502); }

    const score = Math.max(0, Math.min(100, Number(assessment.score) || 0));
    const allowed = ["low", "medium", "high"];
    assessment.score = score;
    assessment.confidence = allowed.includes(assessment.confidence) ? assessment.confidence : "low";
    assessment.rationale = String(assessment.rationale ?? "Insufficient evidence.");
    return json({ assessment });
  } catch (error) {
    console.error("qualify-investor error", error);
    return json({ error: "Unexpected server error." }, 500);
  }
});

function json(value: unknown, status = 200) {
  return new Response(JSON.stringify(value), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}
