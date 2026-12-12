begin;

alter table public.profiles
  rename column nickname to public_id;

drop trigger if exists set_profile_nickname on public.profiles;
drop function if exists public.set_profile_nickname();
drop index if exists public.profiles_nickname_key;

alter table public.profiles
  add column if not exists nickname text;

update public.profiles
set public_id = public.generate_profile_nickname(id)
where nullif(btrim(public_id), '') is null;

alter table public.profiles
  alter column public_id set not null;

create unique index if not exists profiles_public_id_key
  on public.profiles (public_id);

create or replace function public.set_profile_public_id()
returns trigger
language plpgsql
set search_path = public, pg_temp
as $$
begin
  if nullif(btrim(new.public_id), '') is null then
    new.public_id := public.generate_profile_nickname(new.id);
  end if;
  return new;
end;
$$;

create trigger set_profile_public_id
before insert or update of id, public_id on public.profiles
for each row execute function public.set_profile_public_id();

grant insert (id, email, name, age, phone, player_position, nickname)
  on public.profiles to authenticated;
grant update (name, age, phone, player_position, fcm_token, nickname)
  on public.profiles to authenticated;

alter table public.tournament_registrations
  add column if not exists captain_id text;

update public.tournament_registrations r
set captain_id = p.public_id
from public.profiles p
where p.id::text = r.user_id::text
  and r.captain_id is null;

alter table public.tournament_registrations
  alter column captain_id set not null;

create or replace function public.set_tournament_captain_id()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
begin
  select p.public_id
  into new.captain_id
  from public.profiles p
  where p.id = new.user_id;

  if new.captain_id is null then
    raise exception 'Captain profile not found';
  end if;
  return new;
end;
$$;

drop trigger if exists set_tournament_captain_id on public.tournament_registrations;
create trigger set_tournament_captain_id
before insert or update of user_id on public.tournament_registrations
for each row execute function public.set_tournament_captain_id();

revoke insert (captain_id) on public.tournament_registrations from authenticated;

commit;
notify pgrst, 'reload schema';
