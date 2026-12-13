import type { Session } from '@supabase/supabase-js'
import { getSupabase } from './supabase'
import type { Booking, CreateGameInput, Game, GameCreationSettings, GameRating, LeaderboardEntry, MatchFriend, MyBooking, PlayerRating, Profile, ProfileUpdate, Tournament, TournamentRegistration, UpdateGameInput } from './types'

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
    .in('status', ['open', 'in_progress'])
    .order('match_start_at', { ascending: true })
  if (error) throw error
  const gameRows = data || []
  if (!gameRows.length) return []

  const { data: participantRows, error: participantError } = await supabase
    .from('game_participants')
    .select('booking_id,user_id,game_id,participant_name,nickname,status,receipt_url')
    .in('game_id', gameRows.map((game) => game.id))
  if (participantError) throw participantError

  return gameRows.map((game) => ({
    ...game,
    participants: (participantRows || []).filter((participant) => participant.game_id === game.id),
  })) as Game[]
}

export async function fetchMyCreatedGames(userId: string): Promise<Game[]> {
  const supabase = getSupabase()
  const { data, error } = await supabase
    .from('games')
    .select('*')
    .eq('admin_id', userId)
    .order('match_start_at', { ascending: false })
  if (error) throw error
  const gameRows = data || []
  if (!gameRows.length) return []

  const { data: participantRows, error: participantError } = await supabase
    .from('game_participants')
    .select('booking_id,user_id,game_id,participant_name,nickname,status,receipt_url')
    .in('game_id', gameRows.map((game) => game.id))
  if (participantError) throw participantError
  return gameRows.map((game) => ({
    ...game,
    participants: (participantRows || []).filter((participant) => participant.game_id === game.id),
  })) as Game[]
}

export async function fetchGameCreationSettings(): Promise<GameCreationSettings> {
  const { data, error } = await getSupabase()
    .from('app_settings')
    .select('creation_fee,game_creation_price,creation_fee_currency,currency,owner_card_number,card_number')
    .eq('id', 'default')
    .maybeSingle()
  if (error) throw error
  if (!data) throw new Error('Настройки оплаты создания игры не найдены.')
  const fee = Number(data.creation_fee ?? data.game_creation_price ?? 0)
  if (!Number.isFinite(fee) || fee < 0) throw new Error('Некорректно настроена комиссия за создание игры.')
  return {
    fee,
    currency: data.creation_fee_currency || data.currency || 'сом',
    cardNumber: data.owner_card_number || data.card_number || '',
  }
}

export async function createGame(
  input: CreateGameInput,
  profile: Profile,
  creatorFeeReceipt: File | null = null,
): Promise<Game> {
  const supabase = getSupabase()
  const user = await supabase.auth.getUser()
  if (user.error) throw user.error
  if (!user.data.user) throw new Error('Войдите в профиль, чтобы создать игру.')
  if (profile.id !== user.data.user.id) {
    throw new Error('Загруженный профиль не совпадает с текущим аккаунтом. Обновите страницу и войдите снова.')
  }

  const title = input.title.trim()
  const venueName = input.venueName.trim()
  const venueAddress = input.venueAddress.trim()
  const venueCity = input.venueCity.trim()
  if (!title || !venueName || !venueAddress || !venueCity) {
    throw new Error('Заполните название, площадку, адрес и город игры.')
  }

  const { data: ownerData, error: ownerError } = await supabase
    .from('profiles')
    .select('is_owner')
    .eq('id', user.data.user.id)
    .single()
  if (ownerError) throw ownerError

  const settings = await fetchGameCreationSettings()
  const feeRequired = !ownerData.is_owner && settings.fee > 0
  if (feeRequired && !creatorFeeReceipt) {
    throw new Error('Для создания игры с комиссией сначала прикрепите чек об оплате.')
  }
  if (feeRequired && !settings.cardNumber.trim()) {
    throw new Error('Реквизиты для оплаты комиссии не настроены.')
  }

  const receiptPath = feeRequired && creatorFeeReceipt
    ? await uploadReceipt(user.data.user.id, creatorFeeReceipt)
    : null
  let gameId: string | null = null
  try {
    const location = [venueName, venueAddress, venueCity].join(', ')
    const { data, error } = await supabase
      .from('games')
      .insert({
        admin_id: user.data.user.id,
        admin_name: profile.name?.trim() || profile.nickname || 'Организатор',
        sport: input.sport,
        title,
        location,
        venue_name: venueName,
        venue_address: venueAddress,
        venue_city: venueCity,
        match_start_at: input.matchStartAt,
        registration_deadline: input.registrationDeadline,
        max_players: input.maxPlayers,
        total_cost: input.totalCost,
        price_per_slot: input.pricePerSlot,
        admin_card_number: input.adminCardNumber.trim(),
        creator_fee_receipt_url: receiptPath,
        is_random_teams: true,
        currency: input.currency.trim() || 'сом',
        status: 'open',
      })
      .select('*')
      .single()

    if (error) throw error
    gameId = data.id
    if (data.admin_id !== user.data.user.id) {
      throw new Error('Supabase не привязал игру к текущему организатору.')
    }

    if (feeRequired && receiptPath && creatorFeeReceipt) {
      const digest = await crypto.subtle.digest('SHA-256', await creatorFeeReceipt.arrayBuffer())
      const receiptHash = Array.from(new Uint8Array(digest), (byte) => byte.toString(16).padStart(2, '0')).join('')
      const { error: paymentError } = await supabase.from('game_payments').insert({
        user_id: user.data.user.id,
        game_id: data.id,
        amount: settings.fee,
        card_number: settings.cardNumber,
        receipt_url: receiptPath,
        receipt_hash: receiptHash,
        recognized_text: '',
        status: 'pending',
      })
      if (paymentError) throw paymentError
    }

    return { ...data, participants: [] } as Game
  } catch (createError) {
    if (gameId) {
      await supabase.from('games').delete().eq('id', gameId)
    }
    if (receiptPath) {
      await supabase.storage.from('receipts').remove([receiptPath])
    }
    throw createError
  }
}

export async function updateGame(gameId: string, input: UpdateGameInput): Promise<Game> {
  const supabase = getSupabase()
  const { data: { user }, error: userError } = await supabase.auth.getUser()
  if (userError) throw userError
  if (!user) throw new Error('Войдите в профиль, чтобы изменить игру.')

  const title = input.title.trim()
  const venueName = input.venueName.trim()
  const venueAddress = input.venueAddress.trim()
  const venueCity = input.venueCity.trim()
  if (!title || !venueName || !venueAddress || !venueCity) {
    throw new Error('Заполните название, площадку, адрес и город игры.')
  }

  const { data, error } = await supabase
    .from('games')
    .update({
      title,
      location: [venueName, venueAddress, venueCity].join(', '),
      venue_name: venueName,
      venue_address: venueAddress,
      venue_city: venueCity,
      match_start_at: input.matchStartAt,
      registration_deadline: input.registrationDeadline,
      max_players: input.maxPlayers,
      total_cost: input.totalCost,
      price_per_slot: input.pricePerSlot,
      currency: input.currency.trim() || 'сом',
      admin_card_number: input.adminCardNumber.trim(),
    })
    .eq('id', gameId)
    .eq('admin_id', user.id)
    .select('*')
    .single()
  if (error) throw error
  return { ...data, participants: [] } as Game
}

export async function updateGameStatus(gameId: string, status: 'in_progress' | 'completed'): Promise<void> {
  const supabase = getSupabase()
  const { data: { user }, error: userError } = await supabase.auth.getUser()
  if (userError) throw userError
  if (!user) throw new Error('Войдите в профиль, чтобы управлять игрой.')
  const { data, error } = await supabase
    .from('games')
    .update({ status })
    .eq('id', gameId)
    .eq('admin_id', user.id)
    .select('id')
    .maybeSingle()
  if (error) throw error
  if (!data) throw new Error('Изменить статус игры может только её организатор.')
}

export async function fetchGameRatings(gameId: string): Promise<GameRating[]> {
  const { data, error } = await getSupabase().rpc('get_game_ratings', { p_game_id: gameId })
  if (error) throw error
  return (data || []) as GameRating[]
}

export async function rateMatchParticipant(gameId: string, nickname: string, score: number): Promise<void> {
  if (!Number.isInteger(score) || score < 1 || score > 10) {
    throw new Error('Оценка должна быть целым числом от 1 до 10.')
  }
  const { error } = await getSupabase().rpc('rate_match_participant', {
    p_game_id: gameId,
    p_rated_nickname: nickname,
    p_score: score,
  })
  if (error) throw error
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

export async function reviewTournamentRegistration(registrationId: string, approve: boolean): Promise<void> {
  const { error } = await getSupabase().rpc('review_tournament_registration', {
    p_registration_id: registrationId,
    p_approve: approve,
  })
  if (error) throw error
}

export async function registerTournamentTeam(input: {
  tournamentId: string
  slotNumber: number | null
  teamName: string
  squadPlayers: string[]
  receiptUrl: string | null
}): Promise<TournamentRegistration> {
  const supabase = getSupabase()
  const { data: authData, error: authError } = await supabase.auth.getUser()
  if (authError) throw authError
  const user = authData.user
  if (!user) throw new Error('Войдите в профиль, чтобы заявить команду.')

  const { data: tournament, error: tournamentError } = await supabase
    .from('tournaments')
    .select('entry_fee,currency,status')
    .eq('id', input.tournamentId)
    .single()
  if (tournamentError) throw tournamentError
  if (tournament.status === 'active' || tournament.status === 'completed') {
    throw new Error('Регистрация на этот турнир закрыта.')
  }
  if (Number(tournament.entry_fee) > 0 && !input.receiptUrl) {
    throw new Error('Для платного турнира прикрепите чек об оплате взноса.')
  }

  const { data, error } = await supabase
    .from('tournament_registrations')
    .insert({
      tournament_id: input.tournamentId,
      user_id: user.id,
      team_name: input.teamName,
      squad_players: input.squadPlayers,
      fee_paid: Number(tournament.entry_fee) || 0,
      currency: tournament.currency || 'сом',
      receipt_url: input.receiptUrl,
      slot_number: input.slotNumber,
      status: 'pending',
    })
    .select('*')
    .single()
  if (error) throw error
  return data as unknown as TournamentRegistration
}

export async function fetchVisibleRegistrations(): Promise<TournamentRegistration[]> {
  const { data, error } = await getSupabase()
    .from('tournament_registrations')
    .select('id,tournament_id,user_id,team_name,squad_players,slot_number,fee_paid,currency,receipt_url,status')
  if (error) throw error
  return (data || []) as TournamentRegistration[]
}

export async function fetchMyBookings(userId: string): Promise<MyBooking[]> {
  const supabase = getSupabase()
  const { data, error } = await supabase
    .from('bookings')
    .select('id,game_id,slots_count,payment_status,amount,currency,games(*)')
    .eq('user_id', userId)
    .order('created_at', { ascending: false })
  if (error) throw error
  const bookings = (data || []) as unknown as MyBooking[]
  const gameIds = [...new Set(bookings.map((booking) => booking.games?.id).filter((id): id is string => Boolean(id)))]
  if (!gameIds.length) return bookings

  const { data: participantRows, error: participantError } = await supabase
    .from('game_participants')
    .select('booking_id,user_id,game_id,participant_name,nickname,status,receipt_url')
    .in('game_id', gameIds)
  if (participantError) throw participantError
  return bookings.map((booking) => ({
    ...booking,
    games: booking.games ? {
      ...booking.games,
      participants: (participantRows || []).filter((participant) => participant.game_id === booking.game_id),
    } : null,
  }))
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
  const { error } = await getSupabase().rpc('create_match_booking', {
    p_game_id: input.gameId,
    p_slots: input.slots,
    p_guest_name: input.guestName,
    p_friend_user_id: input.friendUserId,
    p_receipt_url: input.receiptUrl,
  })
  if (error) throw error
  const bookingRows = await getSupabase()
    .from('bookings')
    .select('*')
    .eq('game_id', input.gameId)
    .eq('user_id', (await getSupabase().auth.getUser()).data.user?.id || '')
    .order('created_at', { ascending: false })
    .limit(1)
  if (bookingRows.error) throw bookingRows.error
  const booking = (bookingRows.data || []).flat()[0]
  if (!booking) throw new Error('Бронирование создано, но не удалось загрузить сохранённую заявку.')
  return booking as unknown as Booking
}

export async function reviewBookingPayment(bookingId: string, approve: boolean): Promise<void> {
  const { error } = await getSupabase().rpc('review_booking_payment', {
    p_booking_id: bookingId,
    p_approve: approve,
  })
  if (error) throw error
}

export async function fetchGameWinners(gameId: string): Promise<string[]> {
  const { data, error } = await getSupabase().rpc('get_game_winners', { p_game_id: gameId })
  if (error) throw error
  return ((data || []) as Array<{ nickname: string }>).map((row) => row.nickname)
}

export async function setGameWinners(gameId: string, winnerNicknames: string[]): Promise<void> {
  const { error } = await getSupabase().rpc('set_game_winners_by_nickname', {
    p_game_id: gameId,
    p_winner_nicknames: winnerNicknames,
  })
  if (error) throw error
}

export function currentSession(session: Session | null) {
  return session?.user ?? null
}
