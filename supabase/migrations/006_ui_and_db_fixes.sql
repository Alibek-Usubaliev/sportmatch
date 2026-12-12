begin;

create extension if not exists pgcrypto;

-- profiles: поля профиля и права на сохранение
alter table public.profiles
  add column if not exists email text,
  add column if not exists name text,
  add column if not exists nickname text,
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

revoke insert, update on public.profiles from public, authenticated, anon;
grant select on public.profiles to authenticated;
grant insert (id, email, name, age, phone, player_position) on public.profiles to authenticated;
grant update (name, nickname, age, phone, player_position, fcm_token) on public.profiles to authenticated;

-- bookings: private rows are visible only to the participant and game organizers.
alter table public.bookings enable row level security;
drop policy if exists "Anyone can view bookings" on public.bookings;
drop policy if exists "bookings_participants_read" on public.bookings;

create or replace function public.is_game_organizer(p_game_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public, pg_temp
as $$
  select exists (
    select 1
    from public.games g
    where g.id = p_game_id
      and g.admin_id = auth.uid()
  );
$$;

revoke all on function public.is_game_organizer(uuid) from public, anon;
grant execute on function public.is_game_organizer(uuid) to authenticated;

drop policy if exists "bookings_select_private" on public.bookings;
create policy "bookings_select_private" on public.bookings
for select to authenticated
using (
  user_id = (select auth.uid())
  or (select public.is_game_organizer(game_id))
  or (select public.is_app_owner())
);

revoke select on public.bookings from public, anon, authenticated;
grant select on public.bookings to authenticated;

create or replace view public.game_participants
with (security_barrier = true)
as
  select
    b.game_id,
    coalesce(nullif(btrim(b.user_name), ''), nullif(btrim(p.name), ''), 'Игрок') as participant_name,
    coalesce(nullif(btrim(p.nickname), ''), nullif(btrim(to_jsonb(p) ->> 'public_id'), '')) as nickname,
    b.payment_status as status
  from public.bookings b
  left join public.profiles p on p.id = b.user_id
  where b.payment_status in ('pending', 'confirmed')

  union all

  select
    b.game_id,
    nullif(btrim(b.guest_name), '') as participant_name,
    null::text as nickname,
    b.payment_status as status
  from public.bookings b
  where b.payment_status in ('pending', 'confirmed')
    and nullif(btrim(b.guest_name), '') is not null;

revoke all on public.game_participants from public, anon, authenticated;
grant select on public.game_participants to anon, authenticated;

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

-- Rating rows contain auth UUIDs; expose only nickname-based results through RPCs.
drop policy if exists "Anyone can view ratings" on public.ratings;
drop policy if exists "ratings_read_authenticated" on public.ratings;
drop policy if exists "Authenticated users can create ratings" on public.ratings;
drop policy if exists "Match participants can rate confirmed participants" on public.ratings;
revoke all on public.ratings from public, anon, authenticated;

create or replace function public.get_game_ratings(p_game_id uuid)
returns table (
  id uuid,
  game_id uuid,
  rater_nickname text,
  rated_nickname text,
  score integer,
  created_at timestamptz
)
language sql
stable
security definer
set search_path = public, pg_temp
as $$
  select
    r.id,
    r.game_id,
    coalesce(nullif(btrim(rater.nickname), ''), to_jsonb(rater) ->> 'public_id'),
    coalesce(nullif(btrim(rated.nickname), ''), to_jsonb(rated) ->> 'public_id'),
    r.score,
    r.created_at
  from public.ratings r
  join public.profiles rater on rater.id = r.rater_user_id
  join public.profiles rated on rated.id = r.rated_user_id
  where r.game_id = p_game_id
  order by r.created_at desc;
$$;

create or replace function public.get_player_ratings(p_player_id uuid)
returns table (id uuid, game_id uuid, score integer, created_at timestamptz)
language sql
stable
security definer
set search_path = public, pg_temp
as $$
  select r.id, r.game_id, r.score, r.created_at
  from public.ratings r
  where r.rated_user_id = p_player_id
  order by r.created_at desc
  limit 20;
$$;

create or replace function public.get_player_rating(p_player_id uuid)
returns table (rating double precision)
language sql
stable
security definer
set search_path = public, pg_temp
as $$
  select coalesce(avg(r.score)::double precision, 5.0)
  from public.ratings r
  where r.rated_user_id = p_player_id;
$$;

create or replace function public.rate_match_participant(
  p_game_id uuid,
  p_rated_nickname text,
  p_score integer
)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_rater_id uuid := auth.uid();
  v_rated_id uuid;
  v_admin_id uuid;
  v_game_status text;
begin
  if v_rater_id is null then
    raise exception 'Authentication required' using errcode = '42501';
  end if;
  if p_score is null or p_score < 1 or p_score > 10 then
    raise exception 'Score must be between 1 and 10';
  end if;

  select p.id into v_rated_id
  from public.profiles p
  where lower(btrim(coalesce(nullif(btrim(p.nickname), ''), to_jsonb(p) ->> 'public_id'))) = lower(btrim(p_rated_nickname));
  if v_rated_id is null then
    raise exception 'Participant nickname not found';
  end if;
  if v_rated_id = v_rater_id then
    raise exception 'Players cannot rate themselves';
  end if;

  select g.admin_id, g.status into v_admin_id, v_game_status
  from public.games g
  where g.id = p_game_id;
  if not found or v_game_status not in ('in_progress', 'completed') then
    raise exception 'Ratings are available only during or after the game';
  end if;
  if not exists (
    select 1 from public.bookings b
    where b.game_id = p_game_id
      and b.user_id = v_rated_id
      and b.payment_status = 'confirmed'
  ) then
    raise exception 'Rated player is not a confirmed participant';
  end if;
  if v_admin_id <> v_rater_id and not exists (
    select 1 from public.bookings b
    where b.game_id = p_game_id
      and b.user_id = v_rater_id
      and b.payment_status = 'confirmed'
  ) then
    raise exception 'Only confirmed participants or the organizer can rate players';
  end if;

  insert into public.ratings (game_id, rated_user_id, rater_user_id, score)
  values (p_game_id, v_rated_id, v_rater_id, p_score);
end;
$$;

create or replace function public.get_game_winners(p_game_id uuid)
returns table (nickname text)
language plpgsql
stable
security definer
set search_path = public, pg_temp
as $$
begin
  return query execute
    $query$
      select coalesce(
        nullif(btrim(p.nickname), ''),
        nullif(btrim(to_jsonb(p) ->> 'public_id'), '')
      )
      from public.game_winners w
      join public.profiles p on p.id = w.user_id
      where w.game_id = $1
      order by p.nickname
    $query$
    using p_game_id;
end;
$$;

create or replace function public.set_game_winners_by_nickname(
  p_game_id uuid,
  p_winner_nicknames text[]
)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_winner_ids uuid[];
  v_requested_count integer := cardinality(coalesce(p_winner_nicknames, array[]::text[]));
begin
  if auth.uid() is null then
    raise exception 'Authentication required' using errcode = '42501';
  end if;
  if exists (
    select 1
    from unnest(coalesce(p_winner_nicknames, array[]::text[])) requested(nickname)
    where nullif(btrim(requested.nickname), '') is null
  ) then
    raise exception 'Winner nickname cannot be empty';
  end if;

  select array_agg(p.id order by p.id) into v_winner_ids
  from public.profiles p
  where lower(btrim(coalesce(nullif(btrim(p.nickname), ''), to_jsonb(p) ->> 'public_id'))) in (
    select lower(btrim(requested.nickname))
    from unnest(coalesce(p_winner_nicknames, array[]::text[])) requested(nickname)
  );

  if coalesce(cardinality(v_winner_ids), 0) <> v_requested_count then
    raise exception 'One or more winner nicknames were not found';
  end if;

  perform public.set_game_winners(p_game_id, coalesce(v_winner_ids, array[]::uuid[]));
end;
$$;

revoke all on function public.get_game_ratings(uuid) from public, anon;
revoke all on function public.get_player_ratings(uuid) from public, anon;
revoke all on function public.get_player_rating(uuid) from public, anon;
revoke all on function public.rate_match_participant(uuid, text, integer) from public, anon;
revoke all on function public.get_game_winners(uuid) from public, anon;
revoke all on function public.set_game_winners_by_nickname(uuid, text[]) from public, anon;
grant execute on function public.get_game_ratings(uuid) to authenticated;
grant execute on function public.get_player_ratings(uuid) to authenticated;
grant execute on function public.get_player_rating(uuid) to authenticated;
grant execute on function public.rate_match_participant(uuid, text, integer) to authenticated;
grant execute on function public.get_game_winners(uuid) to authenticated;
grant execute on function public.set_game_winners_by_nickname(uuid, text[]) to authenticated;

notify pgrst, 'reload schema';

commit;
