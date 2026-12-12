begin;

alter table public.tournaments
  add column if not exists venue text not null default '',
  add column if not exists team_slots jsonb;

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
     and old.team_slots is not null
     and exists (
       select 1 from jsonb_array_elements(old.team_slots) slot
       where slot -> 'result' is not null and slot -> 'result' <> 'null'::jsonb
     ) then
    raise exception 'Cannot change format or team count after results are entered';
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

update public.tournaments
set team_slots = (
  select jsonb_agg(jsonb_build_object('number', n, 'result', null) order by n)
  from generate_series(1, tournaments.teams_count) n
)
where team_slots is null and teams_count in (2, 4, 8, 16, 32);

drop policy if exists "tournaments_owner_update" on public.tournaments;
create policy "tournaments_owner_update" on public.tournaments
for update to authenticated
using ((select public.is_app_owner()))
with check ((select public.is_app_owner()));

grant update on public.tournaments to authenticated;

do $$
begin
  if not exists (
    select 1 from pg_publication_tables
    where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = 'games'
  ) and not exists (
    select 1 from pg_publication where pubname = 'supabase_realtime' and puballtables
  ) then
    alter publication supabase_realtime add table public.games;
  end if;
end;
$$;

notify pgrst, 'reload schema';
commit;
