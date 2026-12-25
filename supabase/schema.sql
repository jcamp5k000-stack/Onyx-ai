-- Run this in the SQL Editor of a NEW, dedicated ONYX Supabase project.
create extension if not exists pgcrypto;
create table if not exists public.onyx_keys (
  id uuid primary key default gen_random_uuid(),
  key_hash text not null unique check (key_hash ~ '^[a-f0-9]{64}$'),
  created_at timestamptz not null default now(),
  expires_at timestamptz,
  active boolean not null default true,
  revoked_at timestamptz
);
alter table public.onyx_keys enable row level security;
-- No anon/authenticated policies: all access is through Vercel server functions using the service-role key.
revoke all on public.onyx_keys from anon, authenticated;
grant all on public.onyx_keys to service_role;
