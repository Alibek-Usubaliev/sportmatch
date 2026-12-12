begin;

alter table public.profiles
  add column if not exists email text,
  add column if not exists name text,
  add column if not exists age integer,
  add column if not exists rating double precision not null default 5.0,
  add column if not exists fcm_token text,
  add column if not exists phone text,
  add column if not exists player_position text,
  add column if not exists is_owner boolean not null default false,
  add column if not exists matches_played integer not null default 0,
  add column if not exists wins integer not null default 0,
  add column if not exists created_at timestamptz not null default now(),
  add column if not exists nickname text;

create or replace function public.generate_profile_nickname(p_user_id uuid)
returns text
language sql
immutable
strict
set search_path = public, pg_temp
as $$
  select 'SM-' || upper(replace(p_user_id::text, '-', ''));
$$;

create or replace function public.set_profile_nickname()
returns trigger
language plpgsql
set search_path = public, pg_temp
as $$
begin
  if nullif(btrim(new.nickname), '') is null then
    new.nickname := public.generate_profile_nickname(new.id);
  end if;
  return new;
end;
$$;

update public.profiles
set nickname = public.generate_profile_nickname(id)
where nullif(btrim(nickname), '') is null;

alter table public.profiles
  alter column nickname set not null;

create unique index if not exists profiles_nickname_key
  on public.profiles (nickname);

drop trigger if exists set_profile_nickname on public.profiles;
create trigger set_profile_nickname
before insert or update of id, nickname on public.profiles
for each row execute function public.set_profile_nickname();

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

commit;
notify pgrst, 'reload schema';
