begin;

create or replace view public.player_leaderboard
as
select
  p.id,
  coalesce(nullif(btrim(p.name), ''), 'Игрок') as name,
  p.rating,
  p.matches_played,
  p.wins,
  p.public_id as short_id
from public.profiles p;

revoke all on public.player_leaderboard from public, anon;
grant select on public.player_leaderboard to authenticated;

commit;
notify pgrst, 'reload schema';
