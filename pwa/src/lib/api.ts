import type { Session } from '@supabase/supabase-js'
import { getSupabase } from './supabase'
import type { Booking, CreateGameInput, Game, LeaderboardEntry, MatchFriend, MyBooking, PlayerRating, Profile, ProfileUpdate, Tournament, TournamentRegistration } from './types'

const LOGIN_EMAIL_DOMAIN = '@login.sportmatch.invalid'

function normalizeNickname(nickname: string) {
  return nickname.trim().toLowerCase()
}

async function loginEmail(nickname: string) {
  const normalized = normalizeNickname(nickname)
  const hash = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(normalized))
  const digest = Array.from(new Uint8Array(hash), (byte) => byte.toString(16).padStart(2, '0')).join('')
  return `${digest}${LOGIN_EMAIL_DOMAIN}`
}

export async function getProfile(userId: string): Promise<Profile | null> {
  const { data, error } = await getSupabase()
    .from('profiles')
    .select('id,name,nickname,public_id,is_owner,age,phone,player_position,rating,matches_played,wins')
    .eq('id', userId)
    .maybeSingle()
  if (error) throw error
  return data as Profile | null
}

export async function updateProfile(profile: Profile, input: ProfileUpdate): Promise<Profile> {
  const supabase = getSupabase()
  const currentNickname = profile.nickname?.trim()
  const nextNickname = input.nickname.trim()
  const nicknameChanged = normalizeNickname(currentNickname || '') !== normalizeNickname(nextNickname)
  let authEmailChanged = false

  if (nicknameChanged) {
    const { data: { user }, error: userError } = await supabase.auth.getUser()
    if (userError) throw userError
    if (user?.email?.toLowerCase().endsWith(LOGIN_EMAIL_DOMAIN)) {
      if (!currentNickname) throw new Error('У профиля не задан текущий никнейм для PIN-входа.')
      const newEmail = await loginEmail(nextNickname)
      const { error } = await supabase.auth.updateUser({
        email: newEmail,
        data: { name: input.name.trim(), nickname: nextNickname },
      })
      if (error) throw error
      authEmailChanged = true
    }
  }

  const { data, error } = await supabase
    .from('profiles')
    .update({
      name: input.name.trim(),
      nickname: nextNickname,
      age: input.age,
      phone: input.phone?.trim() || null,
      player_position: input.player_position?.trim() || null,
    })
    .eq('id', profile.id)
    .select('id,name,nickname,public_id,is_owner,age,phone,player_position,rating,matches_played,wins')
    .single()

  if (error) {
    if (authEmailChanged && currentNickname) {
      const oldEmail = await loginEmail(currentNickname)
      const { error: rollbackError } = await supabase.auth.updateUser({
        email: oldEmail,
        data: { name: profile.name, nickname: currentNickname },
      })
      if (rollbackError) {
        throw new Error(`${error.message}; не удалось восстановить старый PIN-логин: ${rollbackError.message}`)
      }
    }
    throw error
  }

  return data as Profile
}

export async function completeProfileSetup(input: ProfileUpdate): Promise<Profile> {
  const supabase = getSupabase()
  const { data: { user }, error: userError } = await supabase.auth.getUser()
  if (userError) throw userError
  if (!user) throw new Error('Войдите в аккаунт, чтобы завершить регистрацию.')

  const { data, error } = await supabase
    .from('profiles')
    .upsert({
      id: user.id,
      name: input.name.trim(),
      nickname: input.nickname.trim(),
      age: input.age,
      phone: input.phone?.trim() || null,
      player_position: input.player_position?.trim() || null,
    }, { onConflict: 'id' })
    .select('id,name,nickname,public_id,is_owner,age,phone,player_position,rating,matches_played,wins')
    .single()
  if (error) throw error
  return data as Profile
}

export async function signInByNickname(nickname: string, pin: string): Promise<Profile> {
  const supabase = getSupabase()
  const { data, error } = await supabase.auth.signInWithPassword({
    email: await loginEmail(nickname),
    password: pin,
  })
  if (error) throw error
  if (!data.user) throw new Error('Supabase не вернул пользователя после входа.')

  const profile = await getProfile(data.user.id)
  if (!profile) {
    await supabase.auth.signOut()
    throw new Error('Профиль не найден. Обратитесь к владельцу приложения.')
  }
  if (normalizeNickname(profile.nickname || '') !== normalizeNickname(nickname)) {
    await supabase.auth.signOut()
    throw new Error('Не удалось подтвердить профиль. Проверьте никнейм и PIN.')
  }
  return profile
}

export async function registerByNickname(name: string, nickname: string, pin: string): Promise<Profile> {
  const supabase = getSupabase()
  const email = await loginEmail(nickname)
  const { data, error } = await supabase.auth.signUp({
    email,
    password: pin,
    options: { data: { name: name.trim(), nickname: nickname.trim() } },
  })
  if (error) throw error
  if (!data.session || !data.user) {
    throw new Error('Регистрация не завершена. В Supabase Auth отключите подтверждение email для входа по PIN.')
  }
  const profile = await getProfile(data.user.id)
  if (!profile) throw new Error('Профиль не был создан после регистрации.')
  return profile
}

export async function signOut() {
  const { error } = await getSupabase().auth.signOut()
  if (error) throw error
}

export async function fetchGames(): Promise<Game[]> {
  const supabase = getSupabase()
  const { data, error } = await supabase
    .from('games')
    .select('*')
    .eq('status', 'open')
    .order('match_start_at', { ascending: true })
  if (error) throw error
  const gameRows = data || []
  if (!gameRows.length) return []

  const { data: participantRows, error: participantError } = await supabase
    .from('game_participants')
    .select('game_id,participant_name,nickname,status')
    .in('game_id', gameRows.map((game) => game.id))
  if (participantError) throw participantError

  return gameRows.map((game) => ({
    ...game,
    participants: (participantRows || []).filter((participant) => participant.game_id === game.id),
  })) as Game[]
}

export async function createGame(input: CreateGameInput, profile: Profile): Promise<Game> {
  const supabase = getSupabase()
  const user = await supabase.auth.getUser()
  if (user.error) throw user.error
  if (!user.data.user) throw new Error('Войдите в профиль, чтобы создать игру.')

  const location = [input.venueName, input.venueAddress, input.venueCity].filter(Boolean).join(', ') || 'Площадка уточняется'
  const { data, error } = await supabase
    .from('games')
    .insert({
      admin_id: user.data.user.id,
      admin_name: profile.name?.trim() || profile.nickname || 'Организатор',
      sport: input.sport,
      title: input.title.trim(),
      location,
      venue_name: input.venueName.trim() || null,
      venue_address: input.venueAddress.trim() || null,
      venue_city: input.venueCity.trim() || null,
      match_start_at: input.matchStartAt,
      registration_deadline: input.registrationDeadline,
      max_players: input.maxPlayers,
      total_cost: input.totalCost,
      price_per_slot: input.pricePerSlot,
      admin_card_number: input.adminCardNumber.trim(),
      is_random_teams: true,
      currency: 'сом',
      status: 'open',
    })
    .select('*')
    .single()

  if (error) throw error
  return { ...data, participants: [] } as Game
}

export async function fetchTournaments(): Promise<Tournament[]> {
  const { data, error } = await getSupabase()
    .from('tournaments')
    .select('*')
    .neq('status', 'completed')
    .order('created_at', { ascending: false })
  if (error) throw error
  return (data || []) as Tournament[]
}

export async function fetchVisibleRegistrations(): Promise<TournamentRegistration[]> {
  const { data, error } = await getSupabase()
    .from('tournament_registrations')
    .select('id,tournament_id,user_id,team_name,squad_players,slot_number,status')
  if (error) throw error
  return (data || []) as TournamentRegistration[]
}

export async function fetchMyBookings(userId: string): Promise<MyBooking[]> {
  const { data, error } = await getSupabase()
    .from('bookings')
    .select('id,game_id,slots_count,payment_status,amount,currency,games(*)')
    .eq('user_id', userId)
    .order('created_at', { ascending: false })
  if (error) throw error
  return (data || []) as unknown as MyBooking[]
}

export async function fetchLeaderboard(): Promise<LeaderboardEntry[]> {
  const { data, error } = await getSupabase()
    .from('player_leaderboard')
    .select('id,name,rating,matches_played,wins,short_id')
    .order('rating', { ascending: false })
    .order('wins', { ascending: false })
  if (error) throw error
  return (data || []) as LeaderboardEntry[]
}

export async function fetchPlayerRatings(userId: string): Promise<PlayerRating[]> {
  const { data, error } = await getSupabase().rpc('get_player_ratings', { p_player_id: userId })
  if (error) throw error
  return (data || []) as PlayerRating[]
}

export async function lookupFriend(shortId: string): Promise<MatchFriend | null> {
  const { data, error } = await getSupabase().rpc('lookup_match_friend', {
    p_public_id: shortId.trim().toUpperCase(),
  })
  if (error) throw error
  return ((data || []) as MatchFriend[])[0] || null
}

async function sha256Prefix(file: File) {
  const digest = await crypto.subtle.digest('SHA-256', await file.arrayBuffer())
  return Array.from(new Uint8Array(digest), (byte) => byte.toString(16).padStart(2, '0')).join('').slice(0, 8)
}

export async function uploadReceipt(userId: string, file: File): Promise<string> {
  if (!file.size) throw new Error('Выбранный файл пуст.')
  if (file.size > 8 * 1024 * 1024) throw new Error('Размер чека не должен превышать 8 МБ.')
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) {
    throw new Error('Прикрепите изображение в формате JPG, PNG или WebP.')
  }
  const extension = file.type === 'image/png' ? 'png' : file.type === 'image/webp' ? 'webp' : 'jpg'
  const path = `${userId}/${Date.now()}-${await sha256Prefix(file)}.${extension}`
  const { error } = await getSupabase().storage.from('receipts').upload(path, file, { contentType: file.type })
  if (error) throw error
  return path
}

export async function createBooking(input: {
  gameId: string
  slots: 1 | 2
  guestName: string | null
  friendUserId: string | null
  receiptUrl: string | null
}): Promise<Booking> {
  const { data, error } = await getSupabase().rpc('create_match_booking', {
    p_game_id: input.gameId,
    p_slots: input.slots,
    p_guest_name: input.guestName,
    p_friend_user_id: input.friendUserId,
    p_receipt_url: input.receiptUrl,
  })
  if (error) throw error
  return data as Booking
}

export function currentSession(session: Session | null) {
  return session?.user ?? null
}
