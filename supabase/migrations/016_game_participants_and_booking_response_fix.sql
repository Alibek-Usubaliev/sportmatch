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

-- Confirmation is idempotent for stale PWA/Android screens: a booking already
-- confirmed while a client request was in flight must not produce a false error.
create or replace function public.review_booking_payment(p_booking_id uuid, p_approve boolean)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_booking public.bookings%rowtype;
  v_admin_id uuid;
begin
  if auth.uid() is null then
    raise exception 'Authentication required' using errcode = '42501';
  end if;

  select * into v_booking
  from public.bookings
  where id = p_booking_id
  for update;

  if not found then
    raise exception 'Booking not found' using errcode = 'P0002';
  end if;

  select admin_id into v_admin_id
  from public.games
  where id = v_booking.game_id;

  if not found or v_admin_id is distinct from auth.uid() then
    raise exception 'Only the game creator can review this payment' using errcode = '42501';
  end if;

  if p_approve then
    if v_booking.payment_status = 'confirmed' then
      return;
    end if;
    if v_booking.payment_status <> 'pending' then
      raise exception 'Booking payment is not pending and cannot be confirmed' using errcode = 'P0001';
    end if;

    update public.bookings
    set payment_status = 'confirmed', paid = true
    where id = p_booking_id;
  else
    if v_booking.payment_status = 'rejected' then
      return;
    end if;
    if v_booking.payment_status <> 'pending' then
      raise exception 'Only pending booking payments can be rejected' using errcode = 'P0001';
    end if;

    delete from public.bookings
    where id = p_booking_id;
  end if;
end;
$$;

revoke all on function public.review_booking_payment(uuid, boolean) from public, anon;
grant execute on function public.review_booking_payment(uuid, boolean) to authenticated;
