begin;

delete from public.tournaments where title = 'AreaCopa';

create or replace view public.player_leaderboard
as
select
  p.id,
  coalesce(nullif(btrim(p.name), ''), 'Игрок') as name,
  p.rating,
  p.matches_played,
  p.wins
from public.profiles p;

revoke all on public.player_leaderboard from public, anon;
grant select on public.player_leaderboard to authenticated;

drop policy if exists "Participants can view their games" on public.games;
create policy "Participants can view their games" on public.games
  for select to authenticated
  using (
    exists (
      select 1 from public.bookings b
      where b.game_id = games.id
        and b.user_id = auth.uid()
    )
  );

alter table public.ratings enable row level security;
drop policy if exists "Anyone can view ratings" on public.ratings;
drop policy if exists "ratings_read_authenticated" on public.ratings;
create policy "ratings_read_authenticated" on public.ratings
  for select to authenticated using (true);
grant select on public.ratings to authenticated;

drop policy if exists "Authenticated users can create ratings" on public.ratings;
drop policy if exists "Game organizers can rate participants after a game" on public.ratings;
drop policy if exists "Match participants can rate confirmed participants" on public.ratings;
create policy "Match participants can rate confirmed participants" on public.ratings
  for insert to authenticated
  with check (
    auth.uid() = rater_user_id
    and rated_user_id <> rater_user_id
    and exists (
      select 1
      from public.games g
      join public.bookings target_booking on target_booking.game_id = g.id
      where g.id = ratings.game_id
        and g.status in ('in_progress', 'completed')
        and target_booking.user_id = ratings.rated_user_id
        and target_booking.payment_status = 'confirmed'
        and (
          g.admin_id = auth.uid()
          or exists (
            select 1 from public.bookings rater_booking
            where rater_booking.game_id = g.id
              and rater_booking.user_id = auth.uid()
              and rater_booking.payment_status = 'confirmed'
          )
        )
    )
  );

create table if not exists public.game_winners (
  game_id uuid not null references public.games(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  marked_by uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (game_id, user_id)
);

alter table public.game_winners enable row level security;
drop policy if exists "game_winners_read_authenticated" on public.game_winners;
create policy "game_winners_read_authenticated" on public.game_winners
  for select to authenticated using (true);
revoke insert, update, delete on public.game_winners from public, anon, authenticated;
grant select on public.game_winners to authenticated;

create or replace function public.recalculate_player_stats(p_user_id uuid)
returns void
language sql
security definer
set search_path = public, pg_temp
as $$
  update public.profiles p
  set rating = coalesce((
        select avg(r.score)::double precision
        from public.ratings r
        where r.rated_user_id = p.id
      ), 5.0),
      matches_played = (
        select count(distinct g.id)::integer
        from public.games g
        join public.bookings b on b.game_id = g.id
        where b.user_id = p.id
          and b.payment_status = 'confirmed'
          and g.status = 'completed'
      ),
      wins = (
        select count(distinct w.game_id)::integer
        from public.game_winners w
        join public.games g on g.id = w.game_id
        join public.bookings b on b.game_id = w.game_id and b.user_id = w.user_id
        where w.user_id = p.id
          and b.payment_status = 'confirmed'
          and g.status = 'completed'
      )
  where p.id = p_user_id;
$$;

create or replace function public.recalculate_stats_after_rating()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
begin
  if tg_op <> 'INSERT' then
    perform public.recalculate_player_stats(old.rated_user_id);
  end if;
  if tg_op <> 'DELETE' then
    perform public.recalculate_player_stats(new.rated_user_id);
  end if;
  if tg_op = 'DELETE' then
    return old;
  end if;
  return new;
end;
$$;

drop trigger if exists ratings_recalculate_player_stats on public.ratings;
create trigger ratings_recalculate_player_stats
after insert or update or delete on public.ratings
for each row execute function public.recalculate_stats_after_rating();

create or replace function public.recalculate_stats_after_game_change()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_booking record;
begin
  if tg_op = 'UPDATE' and old.status is not distinct from new.status then
    return new;
  end if;

  for v_booking in
    select distinct b.user_id
    from public.bookings b
    where b.game_id = coalesce(new.id, old.id)
      and b.payment_status = 'confirmed'
  loop
    perform public.recalculate_player_stats(v_booking.user_id);
  end loop;
  return new;
end;
$$;

drop trigger if exists games_recalculate_player_stats on public.games;
create trigger games_recalculate_player_stats
after update of status on public.games
for each row execute function public.recalculate_stats_after_game_change();

create or replace function public.recalculate_stats_after_booking_change()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
begin
  if tg_op <> 'INSERT' then
    perform public.recalculate_player_stats(old.user_id);
  end if;
  if tg_op <> 'DELETE' then
    perform public.recalculate_player_stats(new.user_id);
  end if;
  if tg_op = 'DELETE' then
    return old;
  end if;
  return new;
end;
$$;

drop trigger if exists bookings_recalculate_player_stats on public.bookings;
create trigger bookings_recalculate_player_stats
after insert or update of user_id, payment_status or delete on public.bookings
for each row execute function public.recalculate_stats_after_booking_change();

create or replace function public.recalculate_stats_after_winner_change()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
begin
  if tg_op <> 'INSERT' then
    perform public.recalculate_player_stats(old.user_id);
  end if;
  if tg_op <> 'DELETE' then
    perform public.recalculate_player_stats(new.user_id);
  end if;
  if tg_op = 'DELETE' then
    return old;
  end if;
  return new;
end;
$$;

drop trigger if exists game_winners_recalculate_player_stats on public.game_winners;
create trigger game_winners_recalculate_player_stats
after insert or update or delete on public.game_winners
for each row execute function public.recalculate_stats_after_winner_change();

create or replace function public.set_game_winners(
  p_game_id uuid,
  p_winner_user_ids uuid[]
)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_admin_id uuid;
begin
  if auth.uid() is null then
    raise exception 'Authentication required' using errcode = '42501';
  end if;
  select admin_id into v_admin_id
  from public.games
  where id = p_game_id and status = 'completed'
  for update;
  if not found or v_admin_id <> auth.uid() then
    raise exception 'Only the organizer can choose winners after the match is completed'
      using errcode = '42501';
  end if;
  if exists (
    select 1
    from unnest(coalesce(p_winner_user_ids, array[]::uuid[])) selected(user_id)
    where not exists (
      select 1 from public.bookings b
      where b.game_id = p_game_id
        and b.user_id = selected.user_id
        and b.payment_status = 'confirmed'
    )
  ) then
    raise exception 'Winners must be confirmed match participants';
  end if;

  delete from public.game_winners where game_id = p_game_id;
  insert into public.game_winners (game_id, user_id, marked_by)
  select p_game_id, selected.user_id, auth.uid()
  from (
    select distinct unnest(coalesce(p_winner_user_ids, array[]::uuid[])) as user_id
  ) selected;
end;
$$;

revoke all on function public.set_game_winners(uuid, uuid[]) from public, anon;
grant execute on function public.set_game_winners(uuid, uuid[]) to authenticated;

create or replace function public.lookup_match_friend(p_public_id text)
returns table (user_id uuid, name text, public_id text)
language sql
stable
security definer
set search_path = public, pg_temp
as $$
  select p.id, coalesce(nullif(btrim(p.name), ''), 'Игрок'), p.public_id
  from public.profiles p
  where auth.uid() is not null
    and upper(p.public_id) = upper(btrim(p_public_id))
    and btrim(p_public_id) ~* '^[a-z]{2}[0-9]{4}$'
  limit 1;
$$;

revoke all on function public.lookup_match_friend(text) from public, anon;
grant execute on function public.lookup_match_friend(text) to authenticated;

create or replace function public.create_match_booking(
  p_game_id uuid,
  p_slots integer,
  p_guest_name text,
  p_friend_user_id uuid,
  p_receipt_url text
)
returns public.bookings
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_user_id uuid := auth.uid();
  v_game public.games%rowtype;
  v_friend_name text;
  v_booked_slots integer;
  v_booking public.bookings%rowtype;
begin
  if v_user_id is null then
    raise exception 'Authentication required' using errcode = '42501';
  end if;
  if p_slots not in (1, 2) then
    raise exception 'Choose one or two participant slots';
  end if;
  if p_friend_user_id is not null and (p_slots <> 2 or p_guest_name is not null) then
    raise exception 'A linked friend must occupy the second slot instead of a guest';
  end if;
  if p_slots = 2 and p_friend_user_id is null and nullif(btrim(p_guest_name), '') is null then
    raise exception 'Enter the guest name or a valid player ID';
  end if;

  select * into v_game
  from public.games
  where id = p_game_id
  for update;
  if not found or v_game.status <> 'open' or v_game.registration_deadline <= now() then
    raise exception 'Game registration is closed';
  end if;
  if exists (
    select 1 from public.bookings b
    where b.game_id = p_game_id and b.user_id = v_user_id
  ) then
    raise exception 'You already joined this game';
  end if;
  if p_friend_user_id is not null then
    if p_friend_user_id = v_user_id then
      raise exception 'You cannot add yourself as a friend';
    end if;
    select coalesce(nullif(btrim(p.name), ''), 'Игрок')
    into v_friend_name
    from public.profiles p
    where p.id = p_friend_user_id;
    if not found then
      raise exception 'Friend profile not found';
    end if;
    if exists (
      select 1 from public.bookings b
      where b.game_id = p_game_id and b.user_id = p_friend_user_id
    ) then
      raise exception 'This friend is already registered for the game';
    end if;
  end if;

  select coalesce(sum(b.slots_count), 0)::integer into v_booked_slots
  from public.bookings b
  where b.game_id = p_game_id
    and b.payment_status in ('pending', 'confirmed');
  if v_booked_slots + p_slots > v_game.max_players then
    raise exception 'Not enough free slots for this booking';
  end if;
  if v_game.admin_id <> v_user_id and v_game.price_per_slot > 0
      and nullif(btrim(coalesce(p_receipt_url, '')), '') is null then
    raise exception 'Receipt is required';
  end if;

  insert into public.bookings (
    game_id, user_id, user_name, guest_name, slots_count, receipt_url
  ) values (
    p_game_id,
    v_user_id,
    coalesce(
      (select nullif(btrim(p.name), '') from public.profiles p where p.id = v_user_id),
      'Игрок'
    ),
    case when p_friend_user_id is null then nullif(btrim(p_guest_name), '') else null end,
    case when p_friend_user_id is null then p_slots else 1 end,
    p_receipt_url
  )
  returning * into v_booking;

  if p_friend_user_id is not null then
    insert into public.bookings (
      game_id, user_id, user_name, guest_name, slots_count, receipt_url
    ) values (
      p_game_id, p_friend_user_id, v_friend_name, null, 1, p_receipt_url
    );
  end if;

  return v_booking;
end;
$$;

revoke all on function public.create_match_booking(uuid, integer, text, uuid, text)
  from public, anon;
grant execute on function public.create_match_booking(uuid, integer, text, uuid, text)
  to authenticated;

create or replace function public.enforce_booking_payment()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_game public.games%rowtype;
begin
  select * into v_game from public.games where id = new.game_id;
  if not found then
    raise exception 'Game not found';
  end if;
  if v_game.status <> 'open' then
    raise exception 'Game is not open for booking';
  end if;

  new.amount := v_game.price_per_slot * new.slots_count;
  new.currency := v_game.currency;

  if v_game.admin_id = new.user_id
      or v_game.admin_id = auth.uid()
      or v_game.price_per_slot = 0 then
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

do $$
declare
  v_user record;
begin
  for v_user in select id from public.profiles
  loop
    perform public.recalculate_player_stats(v_user.id);
  end loop;
end;
$$;

commit;
notify pgrst, 'reload schema';
