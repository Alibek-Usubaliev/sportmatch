begin;

create extension if not exists pgcrypto;

alter table public.profiles
  add column if not exists is_owner boolean not null default false;

update public.profiles set is_owner = false where is_owner is null;

alter table public.profiles
  alter column is_owner set default false,
  alter column is_owner set not null;

alter table public.team_assignments
  add column if not exists user_name text,
  add column if not exists rating double precision not null default 5.0;

create or replace function public.is_app_owner()
returns boolean
language sql
stable
security definer
set search_path = public, pg_temp
as $$
  select exists (
    select 1 from public.profiles
    where id::text = (select auth.uid()::text) and is_owner = true
  );
$$;

revoke all on function public.is_app_owner() from public;
grant execute on function public.is_app_owner() to authenticated;

create or replace function public.protect_profile_owner_flag()
returns trigger
language plpgsql
set search_path = public, pg_temp
as $$
begin
  if coalesce(auth.role(), '') <> 'service_role'
     and current_user not in ('postgres', 'supabase_admin') then
    if tg_op = 'INSERT' and new.is_owner is distinct from false then
      raise exception 'is_owner can only be changed by an administrator';
    elsif tg_op = 'UPDATE' and new.is_owner is distinct from old.is_owner then
      raise exception 'is_owner can only be changed by an administrator';
    end if;
  end if;
  return new;
end;
$$;

drop trigger if exists protect_profile_owner_flag on public.profiles;
create trigger protect_profile_owner_flag
before insert or update on public.profiles
for each row execute function public.protect_profile_owner_flag();

create or replace function public.create_profile_for_auth_user()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
begin
  insert into public.profiles (id, email, name)
  values (
    new.id,
    new.email,
    coalesce(new.raw_user_meta_data ->> 'name', new.raw_user_meta_data ->> 'full_name')
  )
  on conflict (id) do nothing;
  return new;
end;
$$;

drop trigger if exists on_auth_user_created_profile on auth.users;
create trigger on_auth_user_created_profile
after insert on auth.users
for each row execute function public.create_profile_for_auth_user();

insert into public.profiles (id, email, name)
select id, email, coalesce(raw_user_meta_data ->> 'name', raw_user_meta_data ->> 'full_name')
from auth.users
on conflict (id) do nothing;

revoke update on public.profiles from authenticated, anon;
grant select on public.profiles to authenticated;
grant update (name, age, fcm_token) on public.profiles to authenticated;

create table if not exists public.app_settings (
  id text primary key,
  card_number text not null,
  game_creation_price numeric(12, 2) not null check (game_creation_price >= 0),
  updated_at timestamptz not null default now()
);

alter table public.app_settings
  add column if not exists id text,
  add column if not exists card_number text,
  add column if not exists game_creation_price numeric(12, 2),
  add column if not exists updated_at timestamptz not null default now();

create unique index if not exists app_settings_id_uidx on public.app_settings (id);

insert into public.app_settings (id, card_number, game_creation_price)
values ('default', '2201 9604 2513 0620', 100)
on conflict (id) do nothing;

create table if not exists public.tournaments (
  id uuid primary key default gen_random_uuid(),
  title text not null,
  sport_type text not null check (sport_type in ('football', 'basketball', 'volleyball')),
  format text not null check (format in ('league', 'knockout', 'groups_knockout')),
  status text not null default 'draft',
  courts_count integer not null check (courts_count > 0),
  match_duration_min integer not null check (match_duration_min > 0),
  break_duration_min integer not null check (break_duration_min >= 0),
  start_date timestamptz,
  created_by uuid not null references public.profiles(id),
  created_at timestamptz not null default now(),
  teams_count integer check (teams_count in (2, 4, 8, 16, 32))
);

alter table public.tournaments
  add column if not exists id uuid default gen_random_uuid(),
  add column if not exists title text,
  add column if not exists sport_type text,
  add column if not exists format text,
  add column if not exists status text not null default 'draft',
  add column if not exists courts_count integer,
  add column if not exists match_duration_min integer,
  add column if not exists break_duration_min integer,
  add column if not exists start_date timestamptz,
  add column if not exists created_by uuid references public.profiles(id),
  add column if not exists created_at timestamptz not null default now(),
  add column if not exists teams_count integer check (teams_count in (2, 4, 8, 16, 32));

create table if not exists public.notifications (
  id uuid primary key default gen_random_uuid(),
  topic text not null,
  title text not null,
  body text not null,
  created_by uuid not null references public.profiles(id),
  data jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

alter table public.notifications
  add column if not exists id uuid default gen_random_uuid(),
  add column if not exists topic text,
  add column if not exists title text,
  add column if not exists body text,
  add column if not exists created_by uuid references public.profiles(id),
  add column if not exists data jsonb not null default '{}'::jsonb,
  add column if not exists created_at timestamptz not null default now();

create table if not exists public.game_payments (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id),
  game_id uuid not null references public.games(id) on delete cascade,
  amount numeric(12, 2) not null check (amount >= 0),
  card_number text not null,
  receipt_url text not null,
  receipt_hash text not null,
  recognized_text text not null,
  status text not null default 'pending' check (status in ('pending', 'verified', 'rejected')),
  created_at timestamptz not null default now()
);

alter table public.game_payments
  add column if not exists id uuid default gen_random_uuid(),
  add column if not exists user_id uuid references public.profiles(id),
  add column if not exists game_id uuid references public.games(id) on delete cascade,
  add column if not exists amount numeric(12, 2),
  add column if not exists card_number text,
  add column if not exists receipt_url text,
  add column if not exists receipt_hash text,
  add column if not exists recognized_text text,
  add column if not exists status text not null default 'pending',
  add column if not exists created_at timestamptz not null default now();

create unique index if not exists game_payments_receipt_hash_uidx
  on public.game_payments (receipt_hash);
create index if not exists games_admin_id_idx on public.games (admin_id);
create index if not exists games_status_idx on public.games (status);
create index if not exists bookings_user_id_idx on public.bookings (user_id);
create index if not exists ratings_rated_user_id_idx on public.ratings (rated_user_id);
create index if not exists game_payments_user_id_idx on public.game_payments (user_id);
create index if not exists tournaments_created_at_idx on public.tournaments (created_at desc);

alter table public.app_settings enable row level security;
alter table public.tournaments enable row level security;
alter table public.notifications enable row level security;
alter table public.game_payments enable row level security;

drop policy if exists "Profiles are viewable by everyone" on public.profiles;
drop policy if exists "profiles_self_or_owner_select" on public.profiles;
create policy "profiles_self_or_owner_select" on public.profiles
for select to authenticated
using (id::text = (select auth.uid()::text) or (select public.is_app_owner()));

drop policy if exists "app_settings_authenticated_read" on public.app_settings;
create policy "app_settings_authenticated_read" on public.app_settings
for select to authenticated using (true);
drop policy if exists "app_settings_owner_write" on public.app_settings;
create policy "app_settings_owner_write" on public.app_settings
for all to authenticated
using ((select public.is_app_owner()))
with check ((select public.is_app_owner()));

drop policy if exists "tournaments_read" on public.tournaments;
create policy "tournaments_read" on public.tournaments
for select to authenticated using (true);
drop policy if exists "tournaments_owner_insert" on public.tournaments;
create policy "tournaments_owner_insert" on public.tournaments
for insert to authenticated
with check ((select public.is_app_owner()) and created_by::text = (select auth.uid()::text));

drop policy if exists "notifications_owner_insert" on public.notifications;
create policy "notifications_owner_insert" on public.notifications
for insert to authenticated
with check ((select public.is_app_owner()) and created_by::text = (select auth.uid()::text));

drop policy if exists "game_payments_read_self_or_owner" on public.game_payments;
create policy "game_payments_read_self_or_owner" on public.game_payments
for select to authenticated
using (user_id::text = (select auth.uid()::text) or (select public.is_app_owner()));
drop policy if exists "game_payments_insert_self" on public.game_payments;
create policy "game_payments_insert_self" on public.game_payments
for insert to authenticated
with check (
  user_id::text = (select auth.uid()::text)
  and exists (
    select 1 from public.games
    where games.id::text = game_payments.game_id::text
      and games.admin_id::text = (select auth.uid()::text)
  )
);

grant select on public.app_settings, public.tournaments to authenticated;
grant insert, update on public.app_settings to authenticated;
grant insert on public.tournaments, public.notifications, public.game_payments to authenticated;
grant select on public.game_payments to authenticated;

insert into storage.buckets (id, name, public)
values ('receipts', 'receipts', false)
on conflict (id) do nothing;

drop policy if exists "receipt_owner_upload" on storage.objects;
create policy "receipt_owner_upload" on storage.objects
for insert to authenticated
with check (
  bucket_id = 'receipts'
  and (storage.foldername(name))[1] = (select auth.uid())::text
);
drop policy if exists "receipt_owner_read" on storage.objects;
create policy "receipt_owner_read" on storage.objects
for select to authenticated
using (
  bucket_id = 'receipts'
  and (storage.foldername(name))[1] = (select auth.uid())::text
);
drop policy if exists "receipt_owner_delete" on storage.objects;
create policy "receipt_owner_delete" on storage.objects
for delete to authenticated
using (
  bucket_id = 'receipts'
  and (storage.foldername(name))[1] = (select auth.uid())::text
);

notify pgrst, 'reload schema';

commit;
