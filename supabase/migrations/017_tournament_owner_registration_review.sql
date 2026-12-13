-- Restore tournament-team review permissions for the tournament creator.
-- Supports both the app owner and the owner recorded in tournaments.created_by.

drop policy if exists "tournament_registrations_read" on public.tournament_registrations;
create policy "tournament_registrations_read" on public.tournament_registrations
for select to authenticated
using (
  user_id::text = (select auth.uid())::text
  or (select public.is_app_owner())
  or exists (
    select 1
    from public.tournaments t
    where t.id::text = tournament_registrations.tournament_id::text
      and t.created_by::text = (select auth.uid())::text
  )
);

create or replace function public.review_tournament_registration(p_registration_id uuid, p_approve boolean)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_reg public.tournament_registrations%rowtype;
  v_tournament public.tournaments%rowtype;
begin
  if auth.uid() is null then
    raise exception 'Authentication required' using errcode = '42501';
  end if;

  select * into v_reg
  from public.tournament_registrations
  where id::text = p_registration_id::text
  for update;

  if not found then
    raise exception 'Registration not found' using errcode = 'P0002';
  end if;

  select * into v_tournament
  from public.tournaments
  where id::text = v_reg.tournament_id::text;

  if not found then
    raise exception 'Tournament not found' using errcode = 'P0002';
  end if;

  if not (select public.is_app_owner())
     and v_tournament.created_by::text is distinct from (select auth.uid())::text then
    raise exception 'Only the tournament creator or app owner can review registrations'
      using errcode = '42501';
  end if;

  if p_approve then
    if v_reg.status in ('approved', 'confirmed') then
      return;
    end if;
    if v_reg.status <> 'pending' then
      raise exception 'Registration is not pending' using errcode = 'P0001';
    end if;

    update public.tournament_registrations
    set status = 'approved'
    where id::text = p_registration_id::text;
  else
    if v_reg.status = 'rejected' then
      return;
    end if;
    if v_reg.status <> 'pending' then
      raise exception 'Only pending registrations can be rejected' using errcode = 'P0001';
    end if;

    update public.tournament_registrations
    set status = 'rejected'
    where id::text = p_registration_id::text;
  end if;
end;
$$;

revoke all on function public.review_tournament_registration(uuid, boolean) from public, anon;
grant execute on function public.review_tournament_registration(uuid, boolean) to authenticated;
