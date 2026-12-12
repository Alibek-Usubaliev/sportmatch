begin;

create table if not exists public.venues (
  id uuid primary key default gen_random_uuid(),
  name text not null check (char_length(btrim(name)) > 0),
  address text not null default '',
  city text not null default ''
);

create unique index if not exists venues_name_address_city_key
  on public.venues (lower(btrim(name)), lower(btrim(address)), lower(btrim(city)));

alter table public.venues enable row level security;
drop policy if exists "Anyone can read venues" on public.venues;
create policy "Anyone can read venues" on public.venues
  for select to anon, authenticated using (true);
drop policy if exists "Authenticated users can add venues" on public.venues;
create policy "Authenticated users can add venues" on public.venues
  for insert to authenticated with check (auth.uid() is not null);
grant select on public.venues to anon, authenticated;
grant insert on public.venues to authenticated;

insert into public.venues (name, address, city) values
  ('Большая спортивная арена «Лужники»', 'ул. Лужники, 24', 'Москва'),
  ('ВЭБ Арена', '3-я Песчаная ул., 2А', 'Москва'),
  ('Лукойл Арена', 'Волоколамское ш., 69', 'Москва'),
  ('ВТБ Арена', 'Ленинградский просп., 36', 'Москва'),
  ('Мегаспорт', 'Ходынский бульвар, 3', 'Москва'),
  ('ЦСКА Арена', 'ул. Автозаводская, 23А', 'Москва'),
  ('Спортивный комплекс «Крылатское»', 'Крылатская ул., 10', 'Москва'),
  ('Стадион «Торпедо» имени Эдуарда Стрельцова', 'ул. Восточная, 4А', 'Москва'),
  ('Стадион «Салют Гераклион»', 'Лодочная ул., 15', 'Москва'),
  ('Стадион «Янтарь»', 'ул. Маршала Катукова, 22', 'Москва'),
  ('Стадион «Сокол»', 'ул. Сальвадора Альенде, 1', 'Москва'),
  ('Стадион «Авангард»', 'ш. Энтузиастов, 33', 'Москва'),
  ('Спортивный комплекс «Москвич»', 'Волгоградский просп., 46/15', 'Москва'),
  ('«Чкалов Арена»', 'ул. Авиационная, 79', 'Москва'),
  ('Центр спорта и образования «Самбо-70»', 'ул. Академика Виноградова, 4Б', 'Москва'),
  ('Ледовый дворец «Арена Мытищи»', 'ул. Лётная, 17', 'Мытищи'),
  ('Стадион «Арена Химки»', 'ул. Кирова, 24', 'Химки'),
  ('Стадион «Сатурн»', 'ул. Махова, 18/1', 'Раменское'),
  ('Стадион «Зоркий»', 'ул. Октябрьская, 10', 'Красногорск'),
  ('Ледовый дворец «Арена Балашиха»', 'Парковая ул., 2', 'Балашиха'),
  ('Спортивный комплекс «Салют»', 'Парковая ул., 39', 'Долгопрудный'),
  ('Стадион «Металлург»', 'ул. Красная, 36', 'Электросталь'),
  ('Спортивный комплекс «Подолье»', 'ул. Кирова, 63А', 'Подольск')
on conflict do nothing;

alter table public.games
  add column if not exists venue_name text,
  add column if not exists venue_address text,
  add column if not exists venue_city text;

do $$
declare
  c record;
begin
  for c in
    select conname from pg_constraint
    where conrelid = 'public.games'::regclass
      and contype = 'c'
      and pg_get_constraintdef(oid) ilike '%status%'
      and pg_get_constraintdef(oid) ilike '%''open''%'
      and pg_get_constraintdef(oid) not ilike '%payment_status%'
  loop
    execute format('alter table public.games drop constraint %I', c.conname);
  end loop;
end;
$$;

alter table public.games drop constraint if exists games_status_check;
alter table public.games add constraint games_status_check
  check (status in ('open', 'closed', 'completed', 'pending_payment', 'rejected', 'in_progress'));

drop policy if exists "Admins can update own games" on public.games;
create policy "Admins can update own games" on public.games
  for update to authenticated
  using (auth.uid() = admin_id)
  with check (auth.uid() = admin_id);

drop policy if exists "Anyone can view active games" on public.games;
create policy "Anyone can view active games" on public.games
  for select using (status in ('open', 'in_progress'));

create or replace function public.generate_profile_nickname(p_user_id uuid)
returns text
language plpgsql
volatile
strict
set search_path = public, pg_temp
as $$
declare
  v_public_id text;
begin
  perform pg_advisory_xact_lock(hashtext('sportmatch_public_id'));
  loop
    v_public_id := 'SM' || lpad(floor(random() * 10000)::integer::text, 4, '0');
    exit when not exists (
      select 1 from public.profiles
      where public_id = v_public_id and id <> p_user_id
    );
  end loop;
  return v_public_id;
end;
$$;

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

update public.profiles set public_id = null;

alter table public.profiles drop constraint if exists profiles_public_id_format;
alter table public.profiles add constraint profiles_public_id_format
  check (public_id ~ '^[A-Z]{2}[0-9]{4}$');

update public.tournament_registrations r
set captain_id = p.public_id
from public.profiles p
where r.user_id::text = p.id::text;

drop policy if exists "Authenticated users can create ratings" on public.ratings;
create policy "Game organizers can rate participants after a game" on public.ratings
  for insert to authenticated
  with check (
    auth.uid() = rater_user_id
    and exists (
      select 1
      from public.games g
      join public.bookings b on b.game_id = g.id
      where g.id = ratings.game_id
        and g.admin_id = auth.uid()
        and g.status = 'completed'
        and b.user_id = ratings.rated_user_id
    )
  );

create or replace function public.notify_game_booking()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_game public.games%rowtype;
  v_public_id text;
  v_player_name text;
begin
  select * into v_game from public.games where id = new.game_id;
  if not found or v_game.admin_id = new.user_id then return new; end if;

  select p.public_id, coalesce(nullif(btrim(p.name), ''), nullif(btrim(new.user_name), ''), 'Игрок')
  into v_public_id, v_player_name
  from public.profiles p where p.id = new.user_id;
  v_public_id := coalesce(v_public_id, public.generate_profile_nickname(new.user_id));

  insert into public.notifications (topic, title, body, created_by, recipient_id, data)
  values (
    'user',
    'Новая заявка на игру',
    format('%s (ID: %s) подал заявку на игру «%s».',
      v_player_name, v_public_id, v_game.title),
    new.user_id,
    v_game.admin_id,
    jsonb_build_object(
      'type', 'game_booking_created',
      'game_id', new.game_id,
      'booking_id', new.id,
      'player_id', v_public_id
    )
  );
  return new;
end;
$$;

commit;
notify pgrst, 'reload schema';
