begin;

alter table public.tournaments
  add column if not exists registration_deadline timestamptz;

alter table public.tournaments
  drop constraint if exists tournaments_registration_window_check;
alter table public.tournaments
  add constraint tournaments_registration_window_check
  check (
    registration_deadline is null
    or start_date is null
    or registration_deadline < start_date
  ) not valid;

drop policy if exists "Users can view games they booked" on public.games;
create policy "Users can view games they booked" on public.games
for select to authenticated
using (
  exists (
    select 1
    from public.bookings b
    where b.game_id::text = games.id::text
      and b.user_id::text = (select auth.uid()::text)
  )
);

create or replace function public.sync_profile_from_auth_user()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_name text;
begin
  v_name := coalesce(
    nullif(btrim(new.raw_user_meta_data ->> 'name'), ''),
    nullif(btrim(new.raw_user_meta_data ->> 'full_name'), ''),
    nullif(split_part(coalesce(new.email, ''), '@', 1), '')
  );

  insert into public.profiles (id, email, name)
  values (new.id, new.email, v_name)
  on conflict (id) do update
  set email = excluded.email,
      name = coalesce(nullif(btrim(public.profiles.name), ''), excluded.name);

  return new;
end;
$$;

drop trigger if exists sync_profile_from_auth_user on auth.users;
create trigger sync_profile_from_auth_user
after insert or update on auth.users
for each row execute function public.sync_profile_from_auth_user();

update public.profiles p
set email = u.email,
    name = coalesce(
      nullif(btrim(p.name), ''),
      nullif(btrim(u.raw_user_meta_data ->> 'name'), ''),
      nullif(btrim(u.raw_user_meta_data ->> 'full_name'), ''),
      nullif(split_part(coalesce(u.email, ''), '@', 1), '')
    )
from auth.users u
where u.id = p.id
  and (p.email is distinct from u.email or nullif(btrim(p.name), '') is null);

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
  select *
  into v_tournament
  from public.tournaments
  where id::text = new.tournament_id::text;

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

  select count(*)
  into v_taken
  from public.tournament_registrations r
  where r.tournament_id::text = new.tournament_id::text
    and r.status in ('pending', 'confirmed');

  if v_tournament.teams_count is not null and v_taken >= v_tournament.teams_count then
    raise exception 'Tournament is full';
  end if;
  if v_tournament.entry_fee > 0
     and nullif(btrim(coalesce(new.receipt_url, '')), '') is null then
    raise exception 'Receipt is required';
  end if;

  new.team_name := btrim(new.team_name);
  new.fee_paid := v_tournament.entry_fee;
  new.currency := v_tournament.currency;
  new.status := 'pending';
  return new;
end;
$$;

commit;
