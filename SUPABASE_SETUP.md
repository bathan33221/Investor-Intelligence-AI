# Supabase setup

This Android app is a private, single-user workspace. Do not enable public signups.

## 1. Database migration

In Supabase Dashboard, open **SQL Editor → New query**. Copy and run the complete SQL file:

`supabase/migrations/202612200001_initial_investor_workspace.sql`

It is safe to re-run and does not delete existing records. It creates/extends the workspace tables and applies owner-only RLS policies. The signed-in user can access only rows whose `user_id` matches their Auth user ID.

If the SQL editor reports a type/constraint conflict because the older starter tables have a different structure, stop and share the exact error. Do not drop the existing tables.

## 2. Edge Function

Deploy both Edge Functions from the repository:
- `supabase/functions/qualify-investor/index.ts` as `qualify-investor`
- `supabase/functions/discover-investors/index.ts` as `discover-investors`

Both functions validate the caller's Supabase session. Investor discovery uses Gemini to generate targeted public-research search phrases and verification checklists. To preserve the $0 target, it does not use paid Google Search grounding or scrape websites; searches open in the user's browser and the user verifies sources before saving a lead. The Gemini key is never placed in the APK.

In Supabase Dashboard → Edge Functions → Secrets, set:

- `GEMINI_API_KEY` = your Gemini API key

Supabase provides `SUPABASE_URL` and `SUPABASE_ANON_KEY` to deployed functions. Keep the function JWT verification enabled.

## 3. Android connection

On the app's first launch, enter:
- Project URL: Supabase **Project URL**
- Publishable key: Supabase **Publishable key** (or legacy anon public key)

These are client-side public configuration values, not service-role secrets. Never put a service-role key or Gemini key in the app. Access is protected by Supabase Auth and RLS.

## 4. Authentication

Use the existing Auth user created for this app. Keep **Allow new users to sign up** disabled. Sign in with that email and password.

## Privacy and sourcing

Only save contact information that is publicly offered for business/professional contact, supplied by the person, or received with permission/referral. Do not scrape private phone numbers, hidden emails, or restricted personal data. AI scores are prioritization suggestions based on evidence, not proof of wealth or intent.
