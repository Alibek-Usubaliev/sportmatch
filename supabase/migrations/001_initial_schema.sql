-- ============================================
-- SportMatch — Supabase initial schema
-- ============================================

-- Enable UUID extension
create extension if not exists "pgcrypto";

-- -------------------------------------------
-- Table: profiles
-- -------------------------------------------
create table profiles (
    id uuid references auth.users on delete cascade primary key,
    email text,
    name text,
    age integer,
    rating double precision default 5.0 not null,
    fcm_token text,
    created_at timestamptz default timezone('utc'::text, now()) not null
);

-- -------------------------------------------
-- Table: games
-- -------------------------------------------
create table games (
    id uuid default gen_random_uuid() primary key,
    admin_id uuid references profiles(id) on delete cascade not null,
    admin_name text not null,
    sport text not null check (sport in ('mini_football', 'basketball', 'volleyball')),
    title text not null,
    location text not null,
    match_start_at timestamptz not null,
    registration_deadline timestamptz not null,
    max_players integer not null check (max_players >= 2),
    total_cost numeric not null check (total_cost >= 0),
    price_per_slot numeric not null check (price_per_slot >= 0),
    admin_card_number text not null,
    is_random_teams boolean not null default true,
    status text not null default 'open' check (status in ('open', 'closed', 'completed')),
    created_at timestamptz default timezone('utc'::text, now()) not null,

    -- Дедлайн регистрации не позднее чем за 15 минут до начала игры
    constraint registration_deadline_before_match
        check (registration_deadline <= match_start_at - interval '15 minutes')
);

-- -------------------------------------------
-- Table: bookings
-- -------------------------------------------
create table bookings (
    id uuid default gen_random_uuid() primary key,
    game_id uuid references games(id) on delete cascade not null,
    user_id uuid references profiles(id) on delete cascade not null,
    user_name text not null,
    guest_name text,
    slots_count integer not null default 1 check (slots_count in (1, 2)),
    paid boolean not null default false,
    created_at timestamptz default timezone('utc'::text, now()) not null,

    constraint unique_user_game unique (game_id, user_id)
);

-- -------------------------------------------
-- Table: ratings
-- -------------------------------------------
create table ratings (
    id uuid default gen_random_uuid() primary key,
    game_id uuid references games(id) on delete cascade not null,
    rated_user_id uuid references profiles(id) on delete cascade not null,
    rater_user_id uuid references profiles(id) on delete cascade not null,
    score integer not null check (score >= 1 and score <= 10),
    created_at timestamptz default timezone('utc'::text, now()) not null,

    constraint unique_rating unique (game_id, rated_user_id, rater_user_id)
);

-- -------------------------------------------
-- Table: team_assignments
-- -------------------------------------------
create table team_assignments (
    id uuid default gen_random_uuid() primary key,
    game_id uuid references games(id) on delete cascade not null,
    user_id uuid references profiles(id) on delete cascade not null,
    team_number integer not null check (team_number >= 1),
    assigned_at timestamptz default timezone('utc'::text, now()) not null,

    constraint unique_team_assignment unique (game_id, user_id)
);

-- -------------------------------------------
-- Row Level Security (RLS)
-- -------------------------------------------
alter table profiles enable row level security;
alter table games enable row level security;
alter table bookings enable row level security;
alter table ratings enable row level security;
alter table team_assignments enable row level security;

-- Profiles: публичное чтение, запись только владельцу
create policy "Profiles are viewable by everyone"
    on profiles for select using ( true );

create policy "Users can insert own profile"
    on profiles for insert with check ( auth.uid() = id );

create policy "Users can update own profile"
    on profiles for update using ( auth.uid() = id );

-- Games: чтение открытых игр всем, админ управляет своими
create policy "Anyone can view active games"
    on games for select using ( status = 'open' );

create policy "Admins can view their own games"
    on games for select using ( auth.uid() = admin_id );

create policy "Authenticated users can create games"
    on games for insert with check ( auth.uid() = admin_id );

create policy "Admins can update own games"
    on games for update using ( auth.uid() = admin_id );

create policy "Admins can delete own games"
    on games for delete using ( auth.uid() = admin_id );

-- Bookings: чтение всем, создание и отмена владельцем брони
create policy "Anyone can view bookings"
    on bookings for select using ( true );

create policy "Authenticated users can create bookings"
    on bookings for insert with check ( auth.uid() = user_id );

create policy "Users can cancel own bookings"
    on bookings for delete using ( auth.uid() = user_id );

-- Ratings: чтение всем, создание_authenticated пользователем
create policy "Anyone can view ratings"
    on ratings for select using ( true );

create policy "Authenticated users can create ratings"
    on ratings for insert with check ( auth.uid() = rater_user_id );

-- Team assignments: чтение всем, админу игры полный доступ
create policy "Anyone can view team assignments"
    on team_assignments for select using ( true );

create policy "Admins can manage team assignments"
    on team_assignments for all using (
        exists (
            select 1 from games
            where games.id = team_assignments.game_id
              and games.admin_id = auth.uid()
        )
    );

-- -------------------------------------------
-- Realtime publication
-- -------------------------------------------
alter publication supabase_realtime add table games;
alter publication supabase_realtime add table bookings;
alter publication supabase_realtime add table profiles;