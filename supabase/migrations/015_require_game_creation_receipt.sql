begin;

create or replace function public.require_game_creation_receipt()
returns trigger
language plpgsql
security definer
set search_path = public, storage, pg_temp
as $$
declare
  v_owner boolean;
  v_fee numeric(12, 2);
  v_receipt_path text;
begin
  select exists (
    select 1 from public.profiles p
    where p.id::text = new.admin_id::text and p.is_owner = true
  ) into v_owner;

  if v_owner then
    return new;
  end if;

  select coalesce(s.creation_fee, s.game_creation_price, 0)
  into v_fee
  from public.app_settings s
  where s.id = 'default';

  if coalesce(v_fee, 0) <= 0 then
    return new;
  end if;

  v_receipt_path := nullif(btrim(coalesce(new.creator_fee_receipt_url, '')), '');
  if v_receipt_path is null or not exists (
    select 1 from storage.objects o
    where o.bucket_id = 'receipts' and o.name = v_receipt_path
  ) then
    raise exception 'An uploaded receipt is required to create a game with a fee'
      using errcode = '23514';
  end if;

  return new;
end;
$$;

drop trigger if exists require_game_creation_receipt on public.games;
create trigger require_game_creation_receipt
before insert on public.games
for each row execute function public.require_game_creation_receipt();

create or replace function public.require_game_payment_receipt()
returns trigger
language plpgsql
security definer
set search_path = public, storage, pg_temp
as $$
begin
  if nullif(btrim(coalesce(new.receipt_url, '')), '') is null or not exists (
    select 1 from storage.objects o
    where o.bucket_id = 'receipts' and o.name = btrim(new.receipt_url)
  ) then
    raise exception 'An uploaded receipt is required for a game payment'
      using errcode = '23514';
  end if;

  return new;
end;
$$;

drop trigger if exists require_game_payment_receipt on public.game_payments;
create trigger require_game_payment_receipt
before insert on public.game_payments
for each row execute function public.require_game_payment_receipt();

commit;
notify pgrst, 'reload schema';