begin;

create unique index if not exists profiles_nickname_normalized_key
  on public.profiles (lower(btrim(nickname)))
  where nullif(btrim(nickname), '') is not null;

create or replace function public.sync_profile_from_auth_user()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_email text;
  v_name text;
  v_nickname text;
begin
  v_email := case
    when new.email ilike '%@login.sportmatch.invalid' then null
    else new.email
  end;
  v_name := coalesce(
    nullif(btrim(new.raw_user_meta_data ->> 'name'), ''),
    nullif(btrim(new.raw_user_meta_data ->> 'full_name'), ''),
    nullif(split_part(coalesce(v_email, ''), '@', 1), '')
  );
  v_nickname := nullif(btrim(new.raw_user_meta_data ->> 'nickname'), '');

  insert into public.profiles (id, email, name, nickname)
  values (new.id, v_email, v_name, v_nickname)
  on conflict (id) do update
  set email = excluded.email,
      name = coalesce(nullif(btrim(public.profiles.name), ''), excluded.name),
      nickname = coalesce(public.profiles.nickname, excluded.nickname);

  return new;
end;
$$;

commit;
notify pgrst, 'reload schema';
