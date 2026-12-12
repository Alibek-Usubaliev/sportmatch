begin;

create extension if not exists pgcrypto;

alter table public.profiles
  add column if not exists matches_played integer not null default 0,
  add column if not exists wins integer not null default 0;

alter table public.profiles drop constraint if exists profiles_rating_scale;
alter table public.profiles add constraint profiles_rating_scale
  check (rating between 1 and 10) not valid;
alter table public.profiles drop constraint if exists profiles_stats_nonnegative;
alter table public.profiles add constraint profiles_stats_nonnegative
  check (matches_played >= 0 and wins >= 0 and wins <= matches_played) not valid;

create or replace view public.player_leaderboard as
select
  p.id,
  coalesce(nullif(btrim(p.name), ''), 'Игрок') as name,
  p.rating,
  p.matches_played,
  p.wins
from public.profiles p;

grant select on public.player_leaderboard to authenticated;

alter table public.games
  add column if not exists currency text not null default 'сом',
  add column if not exists creator_fee_paid boolean not null default false,
  add column if not exists creator_fee_amount numeric(12, 2) not null default 0,
  add column if not exists creator_fee_currency text,
  add column if not exists creator_fee_receipt_url text,
  add column if not exists payment_status text not null default 'not_required';

alter table public.games drop constraint if exists games_currency_check;
alter table public.games add constraint games_currency_check
  check (char_length(btrim(currency)) between 1 and 16);
alter table public.games drop constraint if exists games_payment_status_check;
alter table public.games add constraint games_payment_status_check
  check (payment_status in ('not_required', 'pending', 'confirmed', 'rejected'));

do $$
declare
  c record;
begin
  for c in
    select conname from pg_constraint
    where conrelid = 'public.games'::regclass
      and contype = 'c'
      and pg_get_constraintdef(oid) ilike '%status%'
      and pg_get_constraintdef(oid) ilike '%''open''%'
      and pg_get_constraintdef(oid) not ilike '%payment_status%'
  loop
    execute format('alter table public.games drop constraint %I', c.conname);
  end loop;
end;
$$;

alter table public.games drop constraint if exists games_status_check;
alter table public.games add constraint games_status_check
  check (status in ('open', 'closed', 'completed', 'pending_payment', 'rejected'));

update public.games g
set payment_status = 'confirmed', creator_fee_paid = true
where g.payment_status = 'not_required'
  and exists (
    select 1 from public.game_payments gp
    where gp.game_id::text = g.id::text and gp.status = 'verified'
  );

alter table public.app_settings
  add column if not exists currency text not null default 'сом',
  add column if not exists creation_fee numeric(12, 2),
  add column if not exists creation_fee_currency text,
  add column if not exists owner_card_number text,
  add column if not exists owner_card_holder text not null default '';

update public.app_settings
set creation_fee = coalesce(creation_fee, game_creation_price),
    owner_card_number = coalesce(nullif(btrim(owner_card_number), ''), card_number),
    creation_fee_currency = coalesce(nullif(btrim(creation_fee_currency), ''), currency);

alter table public.app_settings drop constraint if exists app_settings_currency_check;
alter table public.app_settings add constraint app_settings_currency_check
  check (
    char_length(btrim(currency)) between 1 and 16
    and (creation_fee_currency is null or char_length(btrim(creation_fee_currency)) between 1 and 16)
  );
alter table public.app_settings drop constraint if exists app_settings_creation_fee_check;
alter table public.app_settings add constraint app_settings_creation_fee_check
  check (creation_fee is null or creation_fee >= 0);

create or replace function public.sync_app_settings_fields()
returns trigger
language plpgsql
set search_path = public, pg_temp
as $$
begin
  new.creation_fee := coalesce(new.creation_fee, new.game_creation_price, 0);
  new.owner_card_number := coalesce(nullif(btrim(new.owner_card_number), ''), new.card_number);
  new.creation_fee_currency := coalesce(nullif(btrim(new.creation_fee_currency), ''), new.currency);
  new.game_creation_price := new.creation_fee;
  new.card_number := new.owner_card_number;
  return new;
end;
$$;

drop trigger if exists sync_app_settings_fields on public.app_settings;
create trigger sync_app_settings_fields
before insert or update on public.app_settings
for each row execute function public.sync_app_settings_fields();

create or replace function public.enforce_game_creation_payment()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_owner boolean;
  v_fee numeric(12, 2);
  v_fee_currency text;
begin
  new.currency := btrim(new.currency);
  select exists (
    select 1 from public.profiles p
    where p.id::text = new.admin_id::text and p.is_owner = true
  ) into v_owner;

  if v_owner then
    new.payment_status := 'not_required';
    new.creator_fee_paid := false;
    new.creator_fee_amount := 0;
    new.creator_fee_currency := null;
    new.creator_fee_receipt_url := null;
    if new.status in ('pending_payment', 'rejected') then
      new.status := 'open';
    end if;
    return new;
  end if;

  select
    coalesce(s.creation_fee, s.game_creation_price, 0),
    coalesce(nullif(btrim(s.creation_fee_currency), ''), s.currency)
  into v_fee, v_fee_currency
  from public.app_settings s
  where s.id = 'default';
  v_fee := coalesce(v_fee, 0);

  new.creator_fee_paid := false;
  if v_fee > 0 then
    new.status := 'pending_payment';
    new.payment_status := 'pending';
    new.creator_fee_amount := v_fee;
    new.creator_fee_currency := v_fee_currency;
  else
    new.payment_status := 'not_required';
    new.creator_fee_amount := 0;
    new.creator_fee_currency := null;
    new.creator_fee_receipt_url := null;
    if new.status in ('pending_payment', 'rejected') then
      new.status := 'open';
    end if;
  end if;
  return new;
end;
$$;

drop trigger if exists enforce_game_creation_payment on public.games;
create trigger enforce_game_creation_payment
before insert on public.games
for each row execute function public.enforce_game_creation_payment();

create or replace function public.guard_game_payment_fields()
returns trigger
language plpgsql
set search_path = public, pg_temp
as $$
begin
  if coalesce(auth.role(), '') = 'service_role'
     or current_user in ('postgres', 'supabase_admin') then
    return new;
  end if;

  if not (select public.is_app_owner()) then
    if new.status is distinct from old.status
       and (old.status in ('pending_payment', 'rejected') or new.status in ('pending_payment', 'rejected')) then
      raise exception 'Only the owner can change the game publication status';
    end if;
    if new.payment_status is distinct from old.payment_status
       or new.creator_fee_paid is distinct from old.creator_fee_paid
       or new.creator_fee_amount is distinct from old.creator_fee_amount
       or new.creator_fee_currency is distinct from old.creator_fee_currency then
      raise exception 'Only the owner can change game payment fields';
    end if;
  end if;
  return new;
end;
$$;

drop trigger if exists guard_game_payment_fields on public.games;
create trigger guard_game_payment_fields
before update on public.games
for each row execute function public.guard_game_payment_fields();

drop policy if exists "games_owner_review_select" on public.games;
create policy "games_owner_review_select" on public.games
for select to authenticated
using ((select public.is_app_owner()));

alter table public.game_payments alter column recognized_text drop not null;

drop policy if exists "game_payments_insert_self" on public.game_payments;
create policy "game_payments_insert_self" on public.game_payments
for insert to authenticated
with check (
  user_id::text = (select auth.uid()::text)
  and status = 'pending'
  and exists (
    select 1 from public.games
    where games.id::text = game_payments.game_id::text
      and games.admin_id::text = (select auth.uid()::text)
      and games.payment_status = 'pending'
  )
);

create or replace function public.review_game_creation(p_game_id uuid, p_approve boolean)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_game public.games%rowtype;
begin
  if not public.is_app_owner() then
    raise exception 'Only the owner can review game payments' using errcode = '42501';
  end if;

  select * into v_game from public.games where id::text = p_game_id::text for update;
  if not found then
    raise exception 'Game not found';
  end if;
  if v_game.payment_status <> 'pending' then
    raise exception 'Game payment is not pending';
  end if;

  if p_approve then
    if nullif(btrim(coalesce(v_game.creator_fee_receipt_url, '')), '') is null then
      raise exception 'Receipt is missing';
    end if;
    update public.games
    set status = 'open', payment_status = 'confirmed', creator_fee_paid = true
    where id::text = p_game_id::text;
    update public.game_payments set status = 'verified'
    where game_id::text = p_game_id::text and status = 'pending';
  else
    update public.games
    set status = 'rejected', payment_status = 'rejected', creator_fee_paid = false
    where id::text = p_game_id::text;
    update public.game_payments set status = 'rejected'
    where game_id::text = p_game_id::text and status = 'pending';
  end if;
end;
$$;

revoke all on function public.review_game_creation(uuid, boolean) from public;
grant execute on function public.review_game_creation(uuid, boolean) to authenticated;

alter table public.bookings
  add column if not exists payment_status text not null default 'confirmed',
  add column if not exists receipt_url text,
  add column if not exists amount numeric(12, 2) not null default 0,
  add column if not exists currency text;

alter table public.bookings alter column payment_status set default 'pending';

update public.bookings set paid = true where payment_status = 'confirmed' and paid = false;

alter table public.bookings drop constraint if exists bookings_payment_status_check;
alter table public.bookings add constraint bookings_payment_status_check
  check (payment_status in ('pending', 'confirmed', 'rejected'));

create or replace function public.enforce_booking_payment()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_game public.games%rowtype;
begin
  select * into v_game from public.games where id::text = new.game_id::text;
  if not found then
    raise exception 'Game not found';
  end if;
  if v_game.status <> 'open' then
    raise exception 'Game is not open for booking';
  end if;

  new.amount := v_game.price_per_slot * new.slots_count;
  new.currency := v_game.currency;

  if v_game.admin_id::text = new.user_id::text then
    new.payment_status := 'confirmed';
    new.paid := true;
  else
    if nullif(btrim(coalesce(new.receipt_url, '')), '') is null then
      raise exception 'Receipt is required';
    end if;
    new.payment_status := 'pending';
    new.paid := false;
  end if;
  return new;
end;
$$;

drop trigger if exists enforce_booking_payment on public.bookings;
create trigger enforce_booking_payment
before insert on public.bookings
for each row execute function public.enforce_booking_payment();

create or replace function public.review_booking_payment(p_booking_id uuid, p_approve boolean)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_booking public.bookings%rowtype;
  v_admin text;
begin
  select * into v_booking from public.bookings where id::text = p_booking_id::text for update;
  if not found then
    raise exception 'Booking not found';
  end if;
  select g.admin_id::text into v_admin from public.games g where g.id::text = v_booking.game_id::text;
  if v_admin is distinct from (select auth.uid()::text) then
    raise exception 'Only the game creator can review this payment' using errcode = '42501';
  end if;
  if v_booking.payment_status <> 'pending' then
    raise exception 'Booking payment is not pending';
  end if;

  if p_approve then
    update public.bookings set payment_status = 'confirmed', paid = true
    where id::text = p_booking_id::text;
  else
    delete from public.bookings where id::text = p_booking_id::text;
  end if;
end;
$$;

revoke all on function public.review_booking_payment(uuid, boolean) from public;
grant execute on function public.review_booking_payment(uuid, boolean) to authenticated;

alter table public.tournaments
  add column if not exists currency text not null default 'сом',
  add column if not exists entry_fee numeric(12, 2) not null default 0,
  add column if not exists prize_mode text not null default 'top3',
  add column if not exists prize_1st text,
  add column if not exists prize_2nd text,
  add column if not exists prize_3rd text,
  add column if not exists prize_total text,
  add column if not exists matches jsonb not null default '[]'::jsonb,
  add column if not exists playoff_bracket jsonb;

alter table public.tournaments drop constraint if exists tournaments_currency_check;
alter table public.tournaments add constraint tournaments_currency_check
  check (char_length(btrim(currency)) between 1 and 16);
alter table public.tournaments drop constraint if exists tournaments_entry_fee_check;
alter table public.tournaments add constraint tournaments_entry_fee_check check (entry_fee >= 0);
alter table public.tournaments drop constraint if exists tournaments_prize_mode_check;
alter table public.tournaments add constraint tournaments_prize_mode_check
  check (prize_mode in ('top3', 'single'));

create or replace function public.prepare_tournament_slots()
returns trigger
language plpgsql
set search_path = public, pg_temp
as $$
begin
  if new.teams_count is not null and new.teams_count not in (2, 4, 8, 16, 32) then
    raise exception 'Invalid team count';
  end if;

  if tg_op = 'UPDATE' and
     (new.teams_count is distinct from old.teams_count or new.format is distinct from old.format)
     and old.team_slots is not null then
    if exists (
      select 1 from jsonb_array_elements(old.team_slots) slot
      where slot -> 'result' is not null and slot -> 'result' <> 'null'::jsonb
    ) then
      raise exception 'Cannot change format or team count after results are entered';
    end if;
    if exists (
      select 1 from jsonb_array_elements(old.team_slots) slot
      where nullif(btrim(coalesce(slot ->> 'team_name', '')), '') is not null
    ) then
      raise exception 'Cannot change format or team count after teams are registered';
    end if;
    if jsonb_array_length(coalesce(old.matches, '[]'::jsonb)) > 0 or old.playoff_bracket is not null then
      raise exception 'Cannot change format or team count after the schedule is generated';
    end if;
  end if;

  if new.teams_count is not null and (
    new.team_slots is null or
    (tg_op = 'UPDATE' and
      (new.teams_count is distinct from old.teams_count or new.format is distinct from old.format))
  ) then
    select jsonb_agg(jsonb_build_object('number', n, 'result', null) order by n)
    into new.team_slots
    from generate_series(1, new.teams_count) n;
  end if;
  return new;
end;
$$;

drop trigger if exists prepare_tournament_slots on public.tournaments;
create trigger prepare_tournament_slots
before insert or update on public.tournaments
for each row execute function public.prepare_tournament_slots();

create table if not exists public.tournament_registrations (
  id uuid primary key default gen_random_uuid(),
  tournament_id uuid not null references public.tournaments(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  team_name text not null,
  squad_players jsonb not null,
  fee_paid numeric not null,
  currency text not null,
  receipt_url text,
  status text not null default 'pending',
  created_at timestamptz not null default now()
);

alter table public.tournament_registrations drop constraint if exists tournament_registrations_status_check;
alter table public.tournament_registrations add constraint tournament_registrations_status_check
  check (status in ('pending', 'confirmed', 'rejected'));
alter table public.tournament_registrations drop constraint if exists tournament_registrations_squad_check;
alter table public.tournament_registrations add constraint tournament_registrations_squad_check
  check (jsonb_typeof(squad_players) = 'array' and jsonb_array_length(squad_players) >= 1);
alter table public.tournament_registrations drop constraint if exists tournament_registrations_fee_check;
alter table public.tournament_registrations add constraint tournament_registrations_fee_check
  check (fee_paid >= 0 and char_length(btrim(currency)) between 1 and 16 and char_length(btrim(team_name)) > 0);

create unique index if not exists tournament_registrations_user_active_uidx
  on public.tournament_registrations (tournament_id, user_id)
  where status in ('pending', 'confirmed');
create unique index if not exists tournament_registrations_team_active_uidx
  on public.tournament_registrations (tournament_id, lower(btrim(team_name)))
  where status in ('pending', 'confirmed');
create index if not exists tournament_registrations_tournament_idx
  on public.tournament_registrations (tournament_id, status);
create index if not exists bookings_game_payment_idx on public.bookings (game_id, payment_status);
create index if not exists games_payment_status_idx on public.games (payment_status);

alter table public.tournament_registrations enable row level security;

drop policy if exists "tournament_registrations_read" on public.tournament_registrations;
create policy "tournament_registrations_read" on public.tournament_registrations
for select to authenticated
using (user_id::text = (select auth.uid()::text) or (select public.is_app_owner()));

drop policy if exists "tournament_registrations_insert_self" on public.tournament_registrations;
create policy "tournament_registrations_insert_self" on public.tournament_registrations
for insert to authenticated
with check (user_id::text = (select auth.uid()::text) and status = 'pending');

grant select, insert on public.tournament_registrations to authenticated;

create or replace function public.enforce_tournament_registration()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_tournament public.tournaments%rowtype;
  v_taken integer;
begin
  select * into v_tournament from public.tournaments where id::text = new.tournament_id::text;
  if not found then
    raise exception 'Tournament not found';
  end if;
  if v_tournament.status in ('active', 'completed') then
    raise exception 'Registration is closed';
  end if;

  select count(*) into v_taken
  from public.tournament_registrations r
  where r.tournament_id::text = new.tournament_id::text and r.status in ('pending', 'confirmed');
  if v_tournament.teams_count is not null and v_taken >= v_tournament.teams_count then
    raise exception 'Tournament is full';
  end if;

  if v_tournament.entry_fee > 0 and nullif(btrim(coalesce(new.receipt_url, '')), '') is null then
    raise exception 'Receipt is required';
  end if;

  new.team_name := btrim(new.team_name);
  new.fee_paid := v_tournament.entry_fee;
  new.currency := v_tournament.currency;
  new.status := 'pending';
  return new;
end;
$$;

drop trigger if exists enforce_tournament_registration on public.tournament_registrations;
create trigger enforce_tournament_registration
before insert on public.tournament_registrations
for each row execute function public.enforce_tournament_registration();

create or replace function public.review_tournament_registration(p_registration_id uuid, p_approve boolean)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_reg public.tournament_registrations%rowtype;
  v_tournament public.tournaments%rowtype;
  v_slots jsonb;
  v_index integer;
begin
  if not public.is_app_owner() then
    raise exception 'Only the owner can review tournament payments' using errcode = '42501';
  end if;

  select * into v_reg from public.tournament_registrations
  where id::text = p_registration_id::text for update;
  if not found then
    raise exception 'Registration not found';
  end if;
  if v_reg.status <> 'pending' then
    raise exception 'Registration is not pending';
  end if;

  if not p_approve then
    update public.tournament_registrations set status = 'rejected'
    where id::text = p_registration_id::text;
    return;
  end if;

  select * into v_tournament from public.tournaments
  where id::text = v_reg.tournament_id::text for update;
  if v_tournament.status in ('active', 'completed') then
    raise exception 'Registration is closed';
  end if;

  v_slots := coalesce(v_tournament.team_slots, '[]'::jsonb);
  select s.ord - 1 into v_index
  from jsonb_array_elements(v_slots) with ordinality as s(slot, ord)
  where nullif(btrim(coalesce(s.slot ->> 'team_name', '')), '') is null
  order by s.ord
  limit 1;
  if v_index is null then
    raise exception 'No free team slots';
  end if;

  v_slots := jsonb_set(
    v_slots,
    array[v_index::text],
    (v_slots -> v_index) || jsonb_build_object('team_name', v_reg.team_name, 'registration_id', v_reg.id)
  );
  update public.tournaments set team_slots = v_slots where id::text = v_tournament.id::text;
  update public.tournament_registrations set status = 'confirmed'
  where id::text = p_registration_id::text;
end;
$$;

revoke all on function public.review_tournament_registration(uuid, boolean) from public;
grant execute on function public.review_tournament_registration(uuid, boolean) to authenticated;

drop policy if exists "receipt_reviewer_read" on storage.objects;
create policy "receipt_reviewer_read" on storage.objects
for select to authenticated
using (
  bucket_id = 'receipts'
  and (
    (
      (select public.is_app_owner())
      and (
        exists (select 1 from public.game_payments gp where gp.receipt_url = storage.objects.name)
        or exists (select 1 from public.tournament_registrations tr where tr.receipt_url = storage.objects.name)
      )
    )
    or exists (
      select 1
      from public.bookings b
      join public.games g on g.id::text = b.game_id::text
      where b.receipt_url = storage.objects.name
        and g.admin_id::text = (select auth.uid()::text)
    )
  )
);

notify pgrst, 'reload schema';

commit;
