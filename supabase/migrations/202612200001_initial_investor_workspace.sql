-- Investor Intelligence AI: private single-user workspace schema.
-- Safe to re-run. Existing tables are not dropped or truncated.

create extension if not exists pgcrypto;

create table if not exists public.projects (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  name text not null,
  location text,
  property_type text,
  description text,
  target_investment numeric,
  monthly_payment numeric,
  status text not null default 'active',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.leads (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  full_name text not null,
  organization text,
  role text,
  email text,
  phone text,
  country text,
  city text,
  source text,
  profile_url text,
  notes text,
  investor_type text,
  investment_range text,
  status text not null default 'new',
  score integer not null default 0 check (score between 0 and 100),
  score_reason text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.lead_contacts (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  lead_id uuid not null references public.leads(id) on delete cascade,
  contact_type text not null,
  contact_value text not null,
  is_public_business_contact boolean not null default false,
  source_url text,
  created_at timestamptz not null default now()
);

create table if not exists public.lead_sources (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  lead_id uuid not null references public.leads(id) on delete cascade,
  source_name text,
  source_url text,
  evidence text,
  captured_at timestamptz not null default now()
);

create table if not exists public.lead_scores (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  lead_id uuid not null references public.leads(id) on delete cascade,
  score integer not null check (score between 0 and 100),
  confidence text,
  rationale text,
  missing_information jsonb not null default '[]'::jsonb,
  created_at timestamptz not null default now()
);

create table if not exists public.searches (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  query text not null,
  filters jsonb not null default '{}'::jsonb,
  results_count integer not null default 0,
  created_at timestamptz not null default now()
);

create table if not exists public.followups (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  lead_id uuid references public.leads(id) on delete set null,
  title text not null,
  notes text,
  due_at timestamptz,
  status text not null default 'pending',
  created_at timestamptz not null default now()
);

create table if not exists public.activity_logs (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  event_type text not null,
  description text not null,
  related_id uuid,
  created_at timestamptz not null default now()
);

-- Add fields if these tables were created earlier with a smaller schema.
alter table public.projects add column if not exists user_id uuid references auth.users(id) on delete cascade;
alter table public.projects add column if not exists name text;
alter table public.projects add column if not exists location text;
alter table public.projects add column if not exists property_type text;
alter table public.projects add column if not exists description text;
alter table public.projects add column if not exists target_investment numeric;
alter table public.projects add column if not exists monthly_payment numeric;
alter table public.projects add column if not exists status text default 'active';
alter table public.projects add column if not exists created_at timestamptz default now();
alter table public.projects add column if not exists updated_at timestamptz default now();

alter table public.leads add column if not exists user_id uuid references auth.users(id) on delete cascade;
alter table public.leads add column if not exists full_name text;
alter table public.leads add column if not exists organization text;
alter table public.leads add column if not exists role text;
alter table public.leads add column if not exists email text;
alter table public.leads add column if not exists phone text;
alter table public.leads add column if not exists country text;
alter table public.leads add column if not exists city text;
alter table public.leads add column if not exists source text;
alter table public.leads add column if not exists profile_url text;
alter table public.leads add column if not exists notes text;
alter table public.leads add column if not exists investor_type text;
alter table public.leads add column if not exists investment_range text;
alter table public.leads add column if not exists status text default 'new';
alter table public.leads add column if not exists score integer default 0;
alter table public.leads add column if not exists score_reason text;
alter table public.leads add column if not exists created_at timestamptz default now();
alter table public.leads add column if not exists updated_at timestamptz default now();

alter table public.lead_contacts add column if not exists user_id uuid references auth.users(id) on delete cascade;
alter table public.lead_contacts add column if not exists lead_id uuid references public.leads(id) on delete cascade;
alter table public.lead_contacts add column if not exists contact_type text;
alter table public.lead_contacts add column if not exists contact_value text;
alter table public.lead_contacts add column if not exists is_public_business_contact boolean default false;
alter table public.lead_contacts add column if not exists source_url text;
alter table public.lead_contacts add column if not exists created_at timestamptz default now();

alter table public.lead_sources add column if not exists user_id uuid references auth.users(id) on delete cascade;
alter table public.lead_sources add column if not exists lead_id uuid references public.leads(id) on delete cascade;
alter table public.lead_sources add column if not exists source_name text;
alter table public.lead_sources add column if not exists source_url text;
alter table public.lead_sources add column if not exists evidence text;
alter table public.lead_sources add column if not exists captured_at timestamptz default now();

alter table public.lead_scores add column if not exists user_id uuid references auth.users(id) on delete cascade;
alter table public.lead_scores add column if not exists lead_id uuid references public.leads(id) on delete cascade;
alter table public.lead_scores add column if not exists score integer default 0;
alter table public.lead_scores add column if not exists confidence text;
alter table public.lead_scores add column if not exists rationale text;
alter table public.lead_scores add column if not exists missing_information jsonb default '[]'::jsonb;
alter table public.lead_scores add column if not exists created_at timestamptz default now();

alter table public.searches add column if not exists user_id uuid references auth.users(id) on delete cascade;
alter table public.searches add column if not exists query text;
alter table public.searches add column if not exists filters jsonb default '{}'::jsonb;
alter table public.searches add column if not exists results_count integer default 0;
alter table public.searches add column if not exists created_at timestamptz default now();

alter table public.followups add column if not exists user_id uuid references auth.users(id) on delete cascade;
alter table public.followups add column if not exists lead_id uuid references public.leads(id) on delete set null;
alter table public.followups add column if not exists title text;
alter table public.followups add column if not exists notes text;
alter table public.followups add column if not exists due_at timestamptz;
alter table public.followups add column if not exists status text default 'pending';
alter table public.followups add column if not exists created_at timestamptz default now();

alter table public.activity_logs add column if not exists user_id uuid references auth.users(id) on delete cascade;
alter table public.activity_logs add column if not exists event_type text;
alter table public.activity_logs add column if not exists description text;
alter table public.activity_logs add column if not exists related_id uuid;
alter table public.activity_logs add column if not exists created_at timestamptz default now();

create index if not exists idx_projects_user_created on public.projects(user_id, created_at desc);
create index if not exists idx_leads_user_created on public.leads(user_id, created_at desc);
create index if not exists idx_leads_user_score on public.leads(user_id, score desc);
create index if not exists idx_followups_user_due on public.followups(user_id, due_at);
create index if not exists idx_lead_contacts_lead on public.lead_contacts(lead_id);
create index if not exists idx_lead_sources_lead on public.lead_sources(lead_id);
create index if not exists idx_lead_scores_lead on public.lead_scores(lead_id);

alter table public.projects enable row level security;
alter table public.leads enable row level security;
alter table public.lead_contacts enable row level security;
alter table public.lead_sources enable row level security;
alter table public.lead_scores enable row level security;
alter table public.searches enable row level security;
alter table public.followups enable row level security;
alter table public.activity_logs enable row level security;

do $$
declare t text;
begin
  foreach t in array array['projects','leads','lead_contacts','lead_sources','lead_scores','searches','followups','activity_logs']
  loop
    execute format('drop policy if exists "private_owner_access" on public.%I', t);
    execute format('create policy "private_owner_access" on public.%I for all to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id)', t);
  end loop;
end $$;

grant select, insert, update, delete on public.projects, public.leads, public.lead_contacts,
  public.lead_sources, public.lead_scores, public.searches, public.followups, public.activity_logs
to authenticated;
