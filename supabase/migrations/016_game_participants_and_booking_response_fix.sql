-- Expose booking identity and receipt to organizers through the participant view.
-- DROP/CREATE is required because this migration adds columns to an existing view.
drop view if exists public.game_participants;

create view public.game_participants
with (security_barrier = true)
as
  select
    b.id as booking_id,
    b.user_id,
    b.game_id,
    coalesce(nullif(btrim(b.user_name), ''), nullif(btrim(p.name), ''), 'Игрок') as participant_name,
    coalesce(nullif(btrim(p.nickname), ''), nullif(btrim(to_jsonb(p) ->> 'public_id'), '')) as nickname,
    b.payment_status as status,
    b.receipt_url
  from public.bookings b
  left join public.profiles p on p.id = b.user_id
  where b.payment_status in ('pending', 'confirmed')
  union all
  select
    b.id as booking_id,
    b.user_id,
    b.game_id,
    nullif(btrim(b.guest_name), '') as participant_name,
    null::text as nickname,
    b.payment_status as status,
    b.receipt_url
  from public.bookings b
  where b.payment_status in ('pending', 'confirmed')
    and nullif(btrim(b.guest_name), '') is not null;

revoke all on public.game_participants from public, anon, authenticated;
grant select on public.game_participants to anon, authenticated;
