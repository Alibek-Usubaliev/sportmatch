begin;

drop index if exists public.game_payments_receipt_hash_uidx;

alter table public.notifications
  add column if not exists recipient_id uuid references public.profiles(id) on delete cascade,
  add column if not exists is_read boolean not null default false;

alter table public.notifications enable row level security;

drop policy if exists "notifications_read_self_or_all" on public.notifications;
create policy "notifications_read_self_or_all" on public.notifications
for select to authenticated
using (recipient_id::text = (select auth.uid()::text));

drop policy if exists "notifications_update_self" on public.notifications;
create policy "notifications_update_self" on public.notifications
for update to authenticated
using (recipient_id::text = (select auth.uid()::text))
with check (recipient_id::text = (select auth.uid()::text));

grant select, update (is_read) on public.notifications to authenticated;

create or replace function public.notify_game_booking()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_game public.games%rowtype;
  v_public_id text;
  v_player_name text;
begin
  select * into v_game
  from public.games
  where id = new.game_id;
  if not found or v_game.admin_id = new.user_id then
    return new;
  end if;

  select p.public_id, coalesce(nullif(btrim(p.name), ''), nullif(btrim(new.user_name), ''), 'Игрок')
  into v_public_id, v_player_name
  from public.profiles p
  where p.id = new.user_id;

  insert into public.notifications (
    topic, title, body, created_by, recipient_id, data
  )
  values (
    'user',
    'Новая заявка на игру',
    format('%s (ID: %s) подал заявку на игру «%s».',
      v_player_name,
      coalesce(v_public_id, 'SM-' || upper(replace(new.user_id::text, '-', ''))),
      v_game.title
    ),
    new.user_id,
    v_game.admin_id,
    jsonb_build_object(
      'type', 'game_booking_created',
      'game_id', new.game_id,
      'booking_id', new.id,
      'player_id', coalesce(v_public_id, 'SM-' || upper(replace(new.user_id::text, '-', '')))
    )
  );
  return new;
end;
$$;

drop trigger if exists notify_game_booking on public.bookings;
create trigger notify_game_booking
after insert on public.bookings
for each row execute function public.notify_game_booking();

create or replace function public.notify_game_cancellation()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_booking public.bookings%rowtype;
begin
  for v_booking in
    select * from public.bookings
    where game_id = old.id and user_id <> old.admin_id
  loop
    insert into public.notifications (
      topic, title, body, created_by, recipient_id, data
    )
    values (
      'user',
      'Игра отменена',
      format('Игра «%s» отменена организатором.', old.title),
      old.admin_id,
      v_booking.user_id,
      jsonb_build_object('type', 'game_cancelled', 'game_id', old.id)
    );
  end loop;
  return old;
end;
$$;

drop trigger if exists notify_game_cancellation on public.games;
create trigger notify_game_cancellation
before delete on public.games
for each row execute function public.notify_game_cancellation();

create or replace function public.notify_new_tournament()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
begin
  insert into public.notifications (
    topic, title, body, created_by, recipient_id, data
  )
  select
    'tournament_created',
    'Новый турнир',
    format('Создан турнир «%s».', new.title),
    new.created_by,
    p.id,
    jsonb_build_object('type', 'championship_created', 'tournament_id', new.id)
  from public.profiles p;
  return new;
end;
$$;

drop trigger if exists notify_new_tournament on public.tournaments;
create trigger notify_new_tournament
after insert on public.tournaments
for each row execute function public.notify_new_tournament();

create or replace function public.delete_tournament(p_tournament_id uuid)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
begin
  if not public.is_app_owner() then
    raise exception 'Only the owner can delete tournaments' using errcode = '42501';
  end if;

  delete from public.tournament_registrations
  where tournament_id = p_tournament_id;
  delete from public.tournaments
  where id = p_tournament_id;

  if not found then
    raise exception 'Tournament not found';
  end if;
end;
$$;

revoke all on function public.delete_tournament(uuid) from public;
grant execute on function public.delete_tournament(uuid) to authenticated;

commit;
notify pgrst, 'reload schema';
