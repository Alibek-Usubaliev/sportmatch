begin;

create extension if not exists pgcrypto;

-- profiles: поля профиля и права на сохранение
alter table public.profiles
  add column if not exists email text,
  add column if not exists name text,
  add column if not exists age integer,
  add column if not exists phone text,
  add column if not exists player_position text,
  add column if not exists fcm_token text,
  add column if not exists is_owner boolean not null default false,
  add column if not exists matches_played integer not null default 0,
  add column if not exists wins integer not null default 0;

alter table public.profiles drop constraint if exists profiles_phone_length_check;
alter table public.profiles add constraint profiles_phone_length_check
  check (phone is null or char_length(phone) <= 32) not valid;
alter table public.profiles drop constraint if exists profiles_position_length_check;
alter table public.profiles add constraint profiles_position_length_check
  check (player_position is null or char_length(player_position) <= 64) not valid;

alter table public.profiles enable row level security;

drop policy if exists "Profiles are viewable by everyone" on public.profiles;
drop policy if exists "profiles_self_or_owner_select" on public.profiles;
create policy "profiles_self_or_owner_select" on public.profiles
for select to authenticated
using (id::text = (select auth.uid()::text) or (select public.is_app_owner()));

drop policy if exists "Users can insert own profile" on public.profiles;
drop policy if exists "profiles_insert_self" on public.profiles;
create policy "profiles_insert_self" on public.profiles
for insert to authenticated
with check (id::text = (select auth.uid()::text));

drop policy if exists "Users can update own profile" on public.profiles;
drop policy if exists "profiles_update_self" on public.profiles;
create policy "profiles_update_self" on public.profiles
for update to authenticated
using (id::text = (select auth.uid()::text))
with check (id::text = (select auth.uid()::text));

revoke insert, update on public.profiles from authenticated, anon;
grant select on public.profiles to authenticated;
grant insert (id, email, name, age, phone, player_position) on public.profiles to authenticated;
grant update (name, age, phone, player_position, fcm_token) on public.profiles to authenticated;

-- bookings: список участников виден всем, чтобы свободные места считались верно
alter table public.bookings enable row level security;
drop policy if exists "Anyone can view bookings" on public.bookings;
drop policy if exists "bookings_participants_read" on public.bookings;
create policy "bookings_participants_read" on public.bookings
for select to anon, authenticated
using (true);
grant select on public.bookings to anon, authenticated;

-- tournaments: все поля, которые использует приложение
alter table public.tournaments
  add column if not exists title text,
  add column if not exists venue text not null default '',
  add column if not exists sport_type text,
  add column if not exists format text,
  add column if not exists status text not null default 'draft',
  add column if not exists courts_count integer,
  add column if not exists match_duration_min integer,
  add column if not exists break_duration_min integer,
  add column if not exists start_date timestamptz,
  add column if not exists registration_deadline timestamptz,
  add column if not exists teams_count integer,
  add column if not exists currency text not null default 'сом',
  add column if not exists entry_fee numeric(12, 2) not null default 0,
  add column if not exists prize_mode text not null default 'top3',
  add column if not exists prize_1st text,
  add column if not exists prize_2nd text,
  add column if not exists prize_3rd text,
  add column if not exists prize_total text,
  add column if not exists team_slots jsonb,
  add column if not exists matches jsonb not null default '[]'::jsonb,
  add column if not exists playoff_bracket jsonb;

-- tournament_registrations: заявка команды
create table if not exists public.tournament_registrations (
  id uuid primary key default gen_random_uuid(),
  tournament_id uuid not null,
  user_id uuid not null,
  team_name text not null,
  squad_players jsonb not null default '[]'::jsonb,
  fee_paid numeric not null default 0,
  currency text not null default 'сом',
  receipt_url text,
  status text not null default 'pending',
  created_at timestamptz not null default now()
);

alter table public.tournament_registrations
  add column if not exists team_name text,
  add column if not exists squad_players jsonb not null default '[]'::jsonb,
  add column if not exists fee_paid numeric not null default 0,
  add column if not exists currency text not null default 'сом',
  add column if not exists receipt_url text,
  add column if not exists slot_number integer,
  add column if not exists reviewed_by uuid,
  add column if not exists reviewed_at timestamptz,
  add column if not exists review_note text;

alter table public.tournament_registrations drop constraint if exists tournament_registrations_status_check;
drop index if exists public.tournament_registrations_user_active_uidx;
drop index if exists public.tournament_registrations_team_active_uidx;
drop index if exists public.tournament_registrations_slot_active_uidx;
drop trigger if exists apply_registration_review on public.tournament_registrations;

update public.tournament_registrations set status = 'approved' where status = 'confirmed';

alter table public.tournament_registrations alter column status set default 'pending';
alter table public.tournament_registrations add constraint tournament_registrations_status_check
  check (status in ('pending', 'approved', 'rejected'));
alter table public.tournament_registrations drop constraint if exists tournament_registrations_slot_check;
alter table public.tournament_registrations add constraint tournament_registrations_slot_check
  check (slot_number is null or slot_number >= 1);

create or replace function public.patch_tournament_slot(
  p_slots jsonb,
  p_number integer,
  p_patch jsonb,
  p_remove text[],
  p_only_registration text default null
)
returns jsonb
language plpgsql
immutable
set search_path = public, pg_temp
as $$
declare
  v_result jsonb := '[]'::jsonb;
  v_slot jsonb;
begin
  for v_slot in select value from jsonb_array_elements(coalesce(p_slots, '[]'::jsonb)) loop
    if (v_slot ->> 'number')::integer = p_number
       and (p_only_registration is null or (v_slot ->> 'registration_id') = p_only_registration) then
      v_slot := (v_slot - p_remove) || p_patch;
    end if;
    v_result := v_result || jsonb_build_array(v_slot);
  end loop;
  return v_result;
end;
$$;

-- перенос существующих заявок в слоты
do $$
declare
  r public.tournament_registrations%rowtype;
  v_tournament public.tournaments%rowtype;
  v_slots jsonb;
  v_number integer;
begin
  for r in
    select * from public.tournament_registrations
    where slot_number is null and status in ('pending', 'approved')
    order by created_at
  loop
    select * into v_tournament from public.tournaments where id::text = r.tournament_id::text;
    continue when not found;
    v_slots := coalesce(v_tournament.team_slots, '[]'::jsonb);
    continue when jsonb_array_length(v_slots) = 0;

    v_number := null;
    select (s.slot ->> 'number')::integer into v_number
    from jsonb_array_elements(v_slots) with ordinality as s(slot, ord)
    where (s.slot ->> 'registration_id') = r.id::text
    order by s.ord
    limit 1;

    if v_number is null then
      select (s.slot ->> 'number')::integer into v_number
      from jsonb_array_elements(v_slots) with ordinality as s(slot, ord)
      where nullif(btrim(coalesce(s.slot ->> 'team_name', '')), '') is null
        and coalesce((s.slot ->> 'reserved')::boolean, false) = false
      order by s.ord
      limit 1;
    end if;
    continue when v_number is null;

    if r.status = 'pending' then
      v_slots := public.patch_tournament_slot(
        v_slots, v_number,
        jsonb_build_object('reserved', true, 'pending_team', r.team_name, 'registration_id', r.id::text),
        '{}'::text[]
      );
    else
      v_slots := public.patch_tournament_slot(
        v_slots, v_number,
        jsonb_build_object('team_name', r.team_name, 'registration_id', r.id::text),
        array['reserved', 'pending_team']
      );
    end if;

    update public.tournaments set team_slots = v_slots where id::text = v_tournament.id::text;
    update public.tournament_registrations set slot_number = v_number where id::text = r.id::text;
  end loop;
end;
$$;

create unique index if not exists tournament_registrations_user_active_uidx
  on public.tournament_registrations (tournament_id, user_id)
  where status in ('pending', 'approved');
create unique index if not exists tournament_registrations_team_active_uidx
  on public.tournament_registrations (tournament_id, lower(btrim(team_name)))
  where status in ('pending', 'approved');
create unique index if not exists tournament_registrations_slot_active_uidx
  on public.tournament_registrations (tournament_id, slot_number)
  where slot_number is not null and status in ('pending', 'approved');
create index if not exists tournament_registrations_tournament_idx
  on public.tournament_registrations (tournament_id, status);

-- создание заявки: проверка слота, дедлайна, чека и резервирование слота
create or replace function public.enforce_tournament_registration()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_tournament public.tournaments%rowtype;
  v_slots jsonb;
  v_taken integer;
  v_number integer;
begin
  select * into v_tournament
  from public.tournaments
  where id::text = new.tournament_id::text
  for update;
  if not found then
    raise exception 'Tournament not found';
  end if;
  if v_tournament.status in ('active', 'completed') then
    raise exception 'Registration is closed';
  end if;
  if v_tournament.registration_deadline is not null
     and now() >= v_tournament.registration_deadline then
    raise exception 'Tournament registration deadline passed';
  end if;
  if v_tournament.registration_deadline is not null
     and v_tournament.start_date is not null
     and v_tournament.registration_deadline >= v_tournament.start_date then
    raise exception 'Tournament registration deadline must be before start time';
  end if;

  select count(*) into v_taken
  from public.tournament_registrations r
  where r.tournament_id::text = new.tournament_id::text
    and r.status in ('pending', 'approved');
  if v_tournament.teams_count is not null and v_taken >= v_tournament.teams_count then
    raise exception 'Tournament is full';
  end if;

  v_slots := coalesce(v_tournament.team_slots, '[]'::jsonb);
  v_number := new.slot_number;
  if jsonb_array_length(v_slots) > 0 then
    if v_number is null then
      select (s.slot ->> 'number')::integer into v_number
      from jsonb_array_elements(v_slots) with ordinality as s(slot, ord)
      where nullif(btrim(coalesce(s.slot ->> 'team_name', '')), '') is null
        and coalesce((s.slot ->> 'reserved')::boolean, false) = false
      order by s.ord
      limit 1;
      if v_number is null then
        raise exception 'No free team slots';
      end if;
    else
      if not exists (
        select 1 from jsonb_array_elements(v_slots) s
        where (s ->> 'number')::integer = v_number
      ) then
        raise exception 'Invalid team slot';
      end if;
      if exists (
        select 1 from jsonb_array_elements(v_slots) s
        where (s ->> 'number')::integer = v_number
          and (
            nullif(btrim(coalesce(s ->> 'team_name', '')), '') is not null
            or coalesce((s ->> 'reserved')::boolean, false)
          )
      ) then
        raise exception 'Team slot is already taken';
      end if;
    end if;
  end if;

  if v_tournament.entry_fee > 0 and nullif(btrim(coalesce(new.receipt_url, '')), '') is null then
    raise exception 'Receipt is required';
  end if;

  new.team_name := btrim(new.team_name);
  new.slot_number := v_number;
  new.fee_paid := v_tournament.entry_fee;
  new.currency := v_tournament.currency;
  new.status := 'pending';
  new.reviewed_by := null;
  new.reviewed_at := null;

  if v_number is not null then
    update public.tournaments
    set team_slots = public.patch_tournament_slot(
      v_slots, v_number,
      jsonb_build_object('reserved', true, 'pending_team', new.team_name, 'registration_id', new.id::text),
      '{}'::text[]
    )
    where id::text = v_tournament.id::text;
  end if;
  return new;
end;
$$;

drop trigger if exists enforce_tournament_registration on public.tournament_registrations;
create trigger enforce_tournament_registration
before insert on public.tournament_registrations
for each row execute function public.enforce_tournament_registration();

-- проверка заявки владельцем: подтверждение занимает слот, отклонение освобождает его
create or replace function public.apply_registration_review()
returns trigger
language plpgsql
set search_path = public, pg_temp
as $$
declare
  v_tournament public.tournaments%rowtype;
  v_slots jsonb;
  v_number integer;
begin
  if coalesce(auth.role(), '') <> 'service_role'
     and current_user not in ('postgres', 'supabase_admin')
     and not public.is_app_owner() then
    raise exception 'Only the owner can review tournament payments' using errcode = '42501';
  end if;
  if old.status <> 'pending' then
    raise exception 'Registration is not pending';
  end if;
  if new.status not in ('approved', 'rejected') then
    raise exception 'Invalid registration status';
  end if;

  select * into v_tournament
  from public.tournaments
  where id::text = new.tournament_id::text
  for update;
  if not found then
    raise exception 'Tournament not found';
  end if;
  v_slots := coalesce(v_tournament.team_slots, '[]'::jsonb);

  if new.status = 'approved' then
    if v_tournament.status in ('active', 'completed') then
      raise exception 'Registration is closed';
    end if;
    if jsonb_array_length(v_slots) > 0 then
      v_number := new.slot_number;
      if v_number is null or not exists (
        select 1 from jsonb_array_elements(v_slots) s
        where (s ->> 'number')::integer = v_number
          and (s ->> 'registration_id') = new.id::text
      ) then
        select (s.slot ->> 'number')::integer into v_number
        from jsonb_array_elements(v_slots) with ordinality as s(slot, ord)
        where nullif(btrim(coalesce(s.slot ->> 'team_name', '')), '') is null
          and coalesce((s.slot ->> 'reserved')::boolean, false) = false
        order by s.ord
        limit 1;
        if v_number is null then
          raise exception 'No free team slots';
        end if;
      end if;
      v_slots := public.patch_tournament_slot(
        v_slots, v_number,
        jsonb_build_object('team_name', new.team_name, 'registration_id', new.id::text),
        array['reserved', 'pending_team']
      );
      new.slot_number := v_number;
    end if;
  elsif new.slot_number is not null then
    v_slots := public.patch_tournament_slot(
      v_slots, new.slot_number,
      '{}'::jsonb,
      array['reserved', 'pending_team', 'registration_id', 'team_name'],
      new.id::text
    );
  end if;

  update public.tournaments set team_slots = v_slots where id::text = v_tournament.id::text;
  new.reviewed_by := (select auth.uid());
  new.reviewed_at := now();
  return new;
end;
$$;

create trigger apply_registration_review
before update of status on public.tournament_registrations
for each row
when (old.status is distinct from new.status)
execute function public.apply_registration_review();

create or replace function public.review_tournament_registration(p_registration_id uuid, p_approve boolean)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
begin
  if not public.is_app_owner() then
    raise exception 'Only the owner can review tournament payments' using errcode = '42501';
  end if;
  update public.tournament_registrations
  set status = case when p_approve then 'approved' else 'rejected' end
  where id::text = p_registration_id::text;
  if not found then
    raise exception 'Registration not found';
  end if;
end;
$$;

revoke all on function public.review_tournament_registration(uuid, boolean) from public;
grant execute on function public.review_tournament_registration(uuid, boolean) to authenticated;

-- RLS tournament_registrations
alter table public.tournament_registrations enable row level security;

drop policy if exists "tournament_registrations_read" on public.tournament_registrations;
create policy "tournament_registrations_read" on public.tournament_registrations
for select to authenticated
using (user_id::text = (select auth.uid()::text) or (select public.is_app_owner()));

drop policy if exists "tournament_registrations_insert_self" on public.tournament_registrations;
create policy "tournament_registrations_insert_self" on public.tournament_registrations
for insert to authenticated
with check (user_id::text = (select auth.uid()::text) and status = 'pending');

drop policy if exists "tournament_registrations_owner_update" on public.tournament_registrations;
create policy "tournament_registrations_owner_update" on public.tournament_registrations
for update to authenticated
using ((select public.is_app_owner()))
with check ((select public.is_app_owner()));

revoke insert, update on public.tournament_registrations from authenticated, anon;
grant select on public.tournament_registrations to authenticated;
grant insert (id, tournament_id, user_id, team_name, squad_players, fee_paid, currency, receipt_url, slot_number, status)
  on public.tournament_registrations to authenticated;
grant update (status, review_note) on public.tournament_registrations to authenticated;

-- tournaments: чтение для всех, изменение только владельцем
alter table public.tournaments enable row level security;

drop policy if exists "tournaments_read" on public.tournaments;
create policy "tournaments_read" on public.tournaments
for select to anon, authenticated
using (true);

drop policy if exists "tournaments_owner_insert" on public.tournaments;
create policy "tournaments_owner_insert" on public.tournaments
for insert to authenticated
with check ((select public.is_app_owner()) and created_by::text = (select auth.uid()::text));

drop policy if exists "tournaments_owner_update" on public.tournaments;
create policy "tournaments_owner_update" on public.tournaments
for update to authenticated
using ((select public.is_app_owner()))
with check ((select public.is_app_owner()));

grant select on public.tournaments to anon, authenticated;
grant insert, update on public.tournaments to authenticated;

notify pgrst, 'reload schema';

commit;
