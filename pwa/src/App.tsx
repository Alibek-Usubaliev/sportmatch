import { useEffect, useRef, useState, type FormEvent } from 'react'
import {
  Activity,
  CalendarDays,
  Check,
  ChevronRight,
  CircleAlert,
  CircleUserRound,
  Copy,
  FileUp,
  LogOut,
  MapPin,
  Search,
  ShieldCheck,
  Trophy,
  Users,
  X,
  type LucideIcon,
} from 'lucide-react'
import {
  createBooking,
  createGame,
  completeProfileSetup,
  fetchGameRatings,
  fetchGameWinners,
  fetchGameCreationSettings,
  fetchGames,
  fetchLeaderboard,
  fetchMyBookings,
  fetchMyCreatedGames,
  fetchPlayerRatings,
  fetchTournaments,
  fetchVisibleRegistrations,
  getProfile,
  lookupFriend,
  registerByNickname,
  registerTournamentTeam,
  rateMatchParticipant,
  reviewTournamentRegistration,
  reviewBookingPayment,
  setGameWinners,
  signInByNickname,
  signOut,
  updateProfile,
  updateGame,
  updateGameStatus,
  uploadReceipt,
} from './lib/api'
import { getSupabase, hasSupabaseConfig } from './lib/supabase'
import type { Game, GameCreationSettings, GameRating, LeaderboardEntry, MatchFriend, MyBooking, PlayerRating, Profile, Tournament, TournamentRegistration } from './lib/types'

type TabId = 'games' | 'championship' | 'rating' | 'my-games' | 'profile'
type AuthMode = 'login' | 'register'
type GameEditForm = {
  title: string
  matchStartAt: string
  registrationDeadline: string
  venueName: string
  venueAddress: string
  venueCity: string
  maxPlayers: string
  pricePerSlot: string
  currency: string
  adminCardNumber: string
}

const tabs: Array<{ id: TabId; label: string; icon: LucideIcon }> = [
  { id: 'games', label: 'Игры', icon: Activity },
  { id: 'championship', label: 'Чемпионат', icon: Trophy },
  { id: 'rating', label: 'Рейтинг', icon: ShieldCheck },
  { id: 'my-games', label: 'Мои игры', icon: CalendarDays },
  { id: 'profile', label: 'Профиль', icon: CircleUserRound },
]

function errorMessage(error: unknown) {
  if (typeof error === 'object' && error !== null) {
    const details = error as { message?: unknown; details?: unknown; hint?: unknown; code?: unknown }
    const parts = [details.message, details.details, details.hint, details.code]
      .filter((part): part is string => typeof part === 'string' && part.length > 0)
    if (parts.length) return [...new Set(parts)].join(' · ')
  }
  if (error instanceof Error) return error.message
  if (typeof error === 'string' && error) return error
  try {
    return JSON.stringify(error) || String(error)
  } catch {
    return String(error)
  }
}

function formatMoney(value: number, currency = 'сом') {
  return `${new Intl.NumberFormat('ru-RU', { maximumFractionDigits: 0 }).format(value)} ${currency}`
}

function formatDate(value: string) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return 'Дата уточняется'
  return new Intl.DateTimeFormat('ru-RU', { weekday: 'short', day: 'numeric', month: 'short' }).format(date)
}

function formatTime(value: string) {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '' : new Intl.DateTimeFormat('ru-RU', { hour: '2-digit', minute: '2-digit' }).format(date)
}

function formatFullDate(value: string | null) {
  if (!value) return 'Дата уточняется'
  const date = new Date(value)
  return Number.isNaN(date.getTime())
    ? 'Дата уточняется'
    : new Intl.DateTimeFormat('ru-RU', { day: 'numeric', month: 'long', year: 'numeric' }).format(date)
}

function toLocalDateTimeInput(value: string) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  return new Date(date.getTime() - date.getTimezoneOffset() * 60_000).toISOString().slice(0, 16)
}

function gameSportLabel(sport: Game['sport']) {
  if (sport === 'mini_football') return 'Мини-футбол'
  if (sport === 'basketball') return 'Баскетбол'
  return 'Волейбол'
}

function gameStatusLabel(status: string) {
  if (status === 'pending_payment') return 'Проверка оплаты'
  if (status === 'rejected') return 'Отклонена'
  if (status === 'in_progress') return 'Идёт'
  if (status === 'completed') return 'Завершена'
  if (status === 'closed') return 'Запись закрыта'
  return 'Открыта'
}

function tournamentSportLabel(sport: Tournament['sport_type']) {
  if (sport === 'football') return 'Футбол'
  if (sport === 'basketball') return 'Баскетбол'
  return 'Волейбол'
}

function tournamentStandings(tournament: Tournament) {
  type Stats = { played: number; wins: number; draws: number; losses: number; goalsFor: number; goalsAgainst: number }
  const rows = new Map<string, Stats>()
  for (const slot of tournament.team_slots || []) {
    const team = slot.team_name?.trim()
    if (team) rows.set(team, { played: 0, wins: 0, draws: 0, losses: 0, goalsFor: 0, goalsAgainst: 0 })
  }

  for (const match of tournament.matches || []) {
    if (match.score_a === null || match.score_b === null) continue
    const rowA = match.team_a ? rows.get(match.team_a) : undefined
    const rowB = match.team_b ? rows.get(match.team_b) : undefined
    if (!rowA || !rowB) continue
    rowA.played += 1
    rowB.played += 1
    rowA.goalsFor += match.score_a
    rowA.goalsAgainst += match.score_b
    rowB.goalsFor += match.score_b
    rowB.goalsAgainst += match.score_a
    if (match.score_a > match.score_b) {
      rowA.wins += 1
      rowB.losses += 1
    } else if (match.score_a < match.score_b) {
      rowB.wins += 1
      rowA.losses += 1
    } else {
      rowA.draws += 1
      rowB.draws += 1
    }
  }

  return [...rows.entries()].map(([team, stats]) => ({
    team,
    ...stats,
    points: stats.wins * 3 + stats.draws,
    goalDifference: stats.goalsFor - stats.goalsAgainst,
  })).sort((a, b) => b.points - a.points || b.goalDifference - a.goalDifference || b.goalsFor - a.goalsFor || a.team.localeCompare(b.team, 'ru'))
}

function occupiedSlots(game: Game) {
  return game.participants
    .filter((participant) => participant.status === 'pending' || participant.status === 'confirmed')
    .length
}

function profileHandle(profile: Profile | null) {
  return profile?.nickname || profile?.public_id || null
}

function openForBooking(game: Game) {
  return game.status === 'open' && new Date(game.registration_deadline).getTime() > Date.now()
}

function App() {
  const [activeTab, setActiveTab] = useState<TabId>('games')
  const [profile, setProfile] = useState<Profile | null>(null)
  const [authUserId, setAuthUserId] = useState<string | null>(null)
  const [needsProfileSetup, setNeedsProfileSetup] = useState(false)
  const [games, setGames] = useState<Game[]>([])
  const [gamesLoadedKey, setGamesLoadedKey] = useState<number | null>(null)
  const [tournaments, setTournaments] = useState<Tournament[]>([])
  const [registrations, setRegistrations] = useState<TournamentRegistration[]>([])
  const [myBookings, setMyBookings] = useState<MyBooking[]>([])
  const [createdGames, setCreatedGames] = useState<Game[]>([])
  const [leaderboard, setLeaderboard] = useState<LeaderboardEntry[]>([])
  const [selectedPlayer, setSelectedPlayer] = useState<LeaderboardEntry | null>(null)
  const [playerRatings, setPlayerRatings] = useState<PlayerRating[]>([])
  const [playerRatingsError, setPlayerRatingsError] = useState<string | null>(null)
  const [isLoadingPlayerRatings, setIsLoadingPlayerRatings] = useState(false)
  const [isLoading, setIsLoading] = useState(false)
  const [isProfileLoading, setIsProfileLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const [refreshKey, setRefreshKey] = useState(0)
  const [search, setSearch] = useState('')
  const [sportFilter, setSportFilter] = useState<Game['sport'] | 'all'>('all')
  const [selectedTournamentId, setSelectedTournamentId] = useState<string | null>(null)
  const [selectedGame, setSelectedGame] = useState<Game | null>(null)
  const [gameRatings, setGameRatings] = useState<GameRating[]>([])
  const [, setGameWinnersState] = useState<string[]>([])
  const [selectedGameWinners, setSelectedGameWinners] = useState<Set<string>>(new Set())
  const [isSavingGameWinners, setIsSavingGameWinners] = useState(false)
  const [isLoadingGameRatings, setIsLoadingGameRatings] = useState(false)
  const [gameRatingsError, setGameRatingsError] = useState<string | null>(null)
  const [gameActionError, setGameActionError] = useState<string | null>(null)
  const [isUpdatingGameStatus, setIsUpdatingGameStatus] = useState(false)
  const [savingRatingNickname, setSavingRatingNickname] = useState<string | null>(null)
  const [ratingScores, setRatingScores] = useState<Record<string, number>>({})
  const [isCreateGameOpen, setIsCreateGameOpen] = useState(false)
  const [isCreatingGame, setIsCreatingGame] = useState(false)
  const [createGameError, setCreateGameError] = useState<string | null>(null)
  const [creationSettings, setCreationSettings] = useState<GameCreationSettings | null>(null)
  const [isLoadingCreationSettings, setIsLoadingCreationSettings] = useState(false)
  const [creationReceipt, setCreationReceipt] = useState<File | null>(null)
  const [isEditingGame, setIsEditingGame] = useState(false)
  const [isSavingGame, setIsSavingGame] = useState(false)
  const [editGameError, setEditGameError] = useState<string | null>(null)
  const [editGameForm, setEditGameForm] = useState<GameEditForm>({
    title: '', matchStartAt: '', registrationDeadline: '', venueName: '', venueAddress: '', venueCity: '',
    maxPlayers: '', pricePerSlot: '', currency: 'сом', adminCardNumber: '',
  })
  const [createGameForm, setCreateGameForm] = useState({
    sport: 'mini_football' as Game['sport'],
    title: '',
    matchStartAt: '',
    registrationDeadline: '',
    venueName: '',
    venueAddress: '',
    venueCity: '',
    maxPlayers: '12',
    pricePerSlot: '0',
    currency: 'сом',
    adminCardNumber: '',
  })
  const [pendingGameId, setPendingGameId] = useState<string | null>(() => {
    try { return window.sessionStorage.getItem('sportmatch.pendingGameId') } catch { return null }
  })
  const [slots, setSlots] = useState<1 | 2>(1)
  const [guestName, setGuestName] = useState('')
  const [friend, setFriend] = useState<MatchFriend | null>(null)
  const [friendMessage, setFriendMessage] = useState<string | null>(null)
  const [isLookingUpFriend, setIsLookingUpFriend] = useState(false)
  const [receipt, setReceipt] = useState<File | null>(null)
  const [isBooking, setIsBooking] = useState(false)
  const [isTournamentRegisterOpen, setIsTournamentRegisterOpen] = useState(false)
  const [tournamentTeamName, setTournamentTeamName] = useState('')
  const [tournamentPlayers, setTournamentPlayers] = useState('')
  const [tournamentSlotNumber, setTournamentSlotNumber] = useState<number | null>(null)
  const [tournamentReceipt, setTournamentReceipt] = useState<File | null>(null)
  const [isRegisteringTournament, setIsRegisteringTournament] = useState(false)
  const [tournamentRegisterError, setTournamentRegisterError] = useState<string | null>(null)
  const [authMode, setAuthMode] = useState<AuthMode>('login')
  const [authName, setAuthName] = useState('')
  const [nickname, setNickname] = useState('')
  const [pin, setPin] = useState('')
  const [isAuthenticating, setIsAuthenticating] = useState(false)
  const [isEditingProfile, setIsEditingProfile] = useState(false)
  const [isSavingProfile, setIsSavingProfile] = useState(false)
  const [profileForm, setProfileForm] = useState({ name: '', nickname: '', age: '', phone: '', player_position: '' })
  const playerDetailsRequest = useRef(0)
  const gameRatingsRequest = useRef(0)

  useEffect(() => {
    if (!hasSupabaseConfig) return
    const supabase = getSupabase()
    let mounted = true

    const loadProfileFor = async (userId: string | null) => {
      setAuthUserId(userId)
      setNeedsProfileSetup(false)
      if (!userId) {
        setProfile(null)
        setIsProfileLoading(false)
        return
      }
      setIsProfileLoading(true)
      try {
        const nextProfile = await getProfile(userId)
        if (mounted) {
          setProfile(nextProfile)
          const needsSetup = !nextProfile?.name?.trim() || !nextProfile?.nickname?.trim()
          setNeedsProfileSetup(needsSetup)
          if (needsSetup) {
            const { data: { user }, error: userError } = await supabase.auth.getUser()
            if (userError) throw userError
            const metadata = user?.user_metadata
            setProfileForm({
              name: nextProfile?.name || metadata?.name || metadata?.full_name || user?.email?.split('@')[0] || '',
              nickname: nextProfile?.nickname || metadata?.nickname || '',
              age: nextProfile?.age == null ? '' : String(nextProfile.age),
              phone: nextProfile?.phone || '',
              player_position: nextProfile?.player_position || '',
            })
          }
        }
      } catch (loadError) {
        if (mounted) {
          setNeedsProfileSetup(false)
          setError(errorMessage(loadError))
        }
      } finally {
        if (mounted) setIsProfileLoading(false)
      }
    }

    void supabase.auth.getSession().then(({ data, error: sessionError }) => {
      if (sessionError) setError(errorMessage(sessionError))
      void loadProfileFor(data.session?.user.id ?? null)
    })

    const { data: { subscription } } = supabase.auth.onAuthStateChange((_event, session) => {
      const userId = session?.user.id ?? null
      window.setTimeout(() => { void loadProfileFor(userId) }, 0)
    })

    return () => {
      mounted = false
      subscription.unsubscribe()
    }
  }, [])

  useEffect(() => {
    if (!hasSupabaseConfig) return
    let mounted = true
    const load = async () => {
      setIsLoading(true)
      setError(null)
      try {
        if (activeTab === 'games') {
          const rows = await fetchGames()
          if (mounted) {
            setGames(rows)
          }
        } else if (activeTab === 'championship') {
          const [rows, visibleRegistrations] = await Promise.all([
            fetchTournaments(),
            authUserId ? fetchVisibleRegistrations() : Promise.resolve([]),
          ])
          if (mounted) {
            setTournaments(rows)
            setRegistrations(visibleRegistrations)
            if (!selectedTournamentId || !rows.some((item) => item.id === selectedTournamentId)) {
              setSelectedTournamentId(rows[0]?.id ?? null)
            }
          }
        } else if (activeTab === 'my-games' && authUserId) {
          const [bookings, ownGames] = await Promise.all([
            fetchMyBookings(authUserId),
            fetchMyCreatedGames(authUserId),
          ])
          if (mounted) {
            setMyBookings(bookings)
            setCreatedGames(ownGames)
          }
        } else if (activeTab === 'rating' && authUserId) {
          const rows = await fetchLeaderboard()
          if (mounted) setLeaderboard(rows)
        }
      } catch (loadError) {
        if (mounted) {
          setError(errorMessage(loadError))
        }
      } finally {
        if (mounted) {
          setIsLoading(false)
          if (activeTab === 'games') setGamesLoadedKey(refreshKey)
        }
      }
    }
    void load()
    return () => { mounted = false }
  }, [activeTab, authUserId, refreshKey])

  useEffect(() => {
    const requestId = ++gameRatingsRequest.current
    if (!selectedGame || !['in_progress', 'completed'].includes(selectedGame.status)) {
      setGameRatings([])
      setGameRatingsError(null)
      setIsLoadingGameRatings(false)
      return
    }
    setGameRatings([])
    setGameRatingsError(null)
    setIsLoadingGameRatings(true)
    void fetchGameRatings(selectedGame.id)
      .then((rows) => { if (requestId === gameRatingsRequest.current) setGameRatings(rows) })
      .catch((ratingError) => { if (requestId === gameRatingsRequest.current) setGameRatingsError(errorMessage(ratingError)) })
      .finally(() => { if (requestId === gameRatingsRequest.current) setIsLoadingGameRatings(false) })
    void fetchGameWinners(selectedGame.id)
      .then((winners) => {
        setGameWinnersState(winners)
        setSelectedGameWinners(new Set(winners))
      })
      .catch(() => {
        setGameWinnersState([])
        setSelectedGameWinners(new Set())
      })
  }, [selectedGame?.id, selectedGame?.status])

  useEffect(() => {
    const shortId = guestName.trim()
    if (slots !== 2 || !/^[a-z]{2}\d{4}$/i.test(shortId)) {
      setFriend(null)
      setFriendMessage(null)
      setIsLookingUpFriend(false)
      return
    }
    if (!authUserId) {
      setFriend(null)
      setFriendMessage('Войдите, чтобы искать игрока по ID.')
      return
    }

    let mounted = true
    setFriend(null)
    setFriendMessage(null)
    setIsLookingUpFriend(true)
    const timeout = window.setTimeout(() => {
      void lookupFriend(shortId)
        .then((match) => {
          if (!mounted) return
          if (!match) {
            setFriendMessage('Игрок с таким ID не найден.')
            return
          }
          if (match.user_id === authUserId) {
            setFriendMessage('Нельзя добавить себя как друга.')
            return
          }
          setFriend(match)
        })
        .catch((lookupError) => { if (mounted) setFriendMessage(errorMessage(lookupError)) })
        .finally(() => { if (mounted) setIsLookingUpFriend(false) })
    }, 350)
    return () => {
      mounted = false
      window.clearTimeout(timeout)
    }
  }, [guestName, slots, authUserId])

  const filteredGames = games.filter((game) => {
    const query = search.trim().toLowerCase()
    const matchesText = !query || [game.title, game.location, game.venue_name, game.venue_city, gameSportLabel(game.sport)]
      .some((value) => value?.toLowerCase().includes(query))
    const isInProgress = game.status === 'in_progress'
    return matchesText && (sportFilter === 'all' || game.sport === sportFilter) &&
      (isInProgress || (openForBooking(game) && new Date(game.match_start_at).getTime() > Date.now()))
  })
  const selectedTournament = tournaments.find((item) => item.id === selectedTournamentId) ?? tournaments[0] ?? null
  const isOwnGame = Boolean(selectedGame && selectedGame.admin_id === authUserId)
  const needsReceipt = Boolean(selectedGame && !isOwnGame && selectedGame.price_per_slot > 0)
  const currentProfileHandle = profileHandle(profile)
  const isAlreadyBooked = Boolean(selectedGame && currentProfileHandle && selectedGame.participants.some((participant) => participant.nickname === currentProfileHandle))
  const canRateSelectedGame = Boolean(selectedGame && (
    isOwnGame || selectedGame.participants.some((participant) =>
      participant.status === 'confirmed' && participant.nickname === currentProfileHandle)
  ))
  const guestIsShortId = /^[a-z]{2}\d{4}$/i.test(guestName.trim())
  const createRequiredMissing = [createGameForm.title, createGameForm.venueName, createGameForm.venueAddress, createGameForm.venueCity].some((value) => !value.trim())
  const creationFeeRequired = Boolean(profile && !profile.is_owner && creationSettings && creationSettings.fee > 0)
  const availableSlots = selectedGame ? selectedGame.max_players - occupiedSlots(selectedGame) : 0
  const canBook = Boolean(
    profile && selectedGame && !isAlreadyBooked && openForBooking(selectedGame) && availableSlots >= slots &&
    (slots === 1 || (guestName.trim() && (!guestIsShortId || friend) && !isLookingUpFriend)) &&
    (!needsReceipt || receipt) && !isBooking,
  )

  function openCreateGame() {
    if (!profile) {
      setActiveTab('profile')
      setNotice('Войдите или создайте профиль, чтобы создать игру.')
      return
    }
    setCreateGameError(null)
    setCreationReceipt(null)
    setCreationSettings(null)
    setIsCreateGameOpen(true)
    setIsLoadingCreationSettings(true)
    void fetchGameCreationSettings()
      .then(setCreationSettings)
      .catch((settingsError) => setCreateGameError(errorMessage(settingsError)))
      .finally(() => setIsLoadingCreationSettings(false))
  }

  async function submitCreateGame(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!profile) {
      setIsCreateGameOpen(false)
      setActiveTab('profile')
      setError('Войдите в профиль, чтобы создать игру.')
      return
    }

    if ([createGameForm.title, createGameForm.venueName, createGameForm.venueAddress, createGameForm.venueCity].some((value) => !value.trim())) {
      setCreateGameError('Заполните название, площадку, адрес и город игры.')
      return
    }

    const matchStart = new Date(createGameForm.matchStartAt)
    const deadline = createGameForm.registrationDeadline
      ? new Date(createGameForm.registrationDeadline)
      : new Date(matchStart.getTime() - 30 * 60 * 1000)
    const maxPlayers = Number(createGameForm.maxPlayers)
    const pricePerSlot = Number(createGameForm.pricePerSlot)

    if (Number.isNaN(matchStart.getTime()) || matchStart.getTime() <= Date.now()) {
      setCreateGameError('Укажите дату и время начала в будущем.')
      return
    }
    if (Number.isNaN(deadline.getTime()) || deadline.getTime() >= matchStart.getTime() || deadline.getTime() > matchStart.getTime() - 15 * 60 * 1000) {
      setCreateGameError('Дедлайн регистрации должен быть минимум за 15 минут до начала игры.')
      return
    }
    if (!Number.isInteger(maxPlayers) || maxPlayers < 2) {
      setCreateGameError('Число мест должно быть целым числом не меньше 2.')
      return
    }
    if (!Number.isFinite(pricePerSlot) || pricePerSlot < 0) {
      setCreateGameError('Стоимость участия не может быть отрицательной.')
      return
    }
    if (creationFeeRequired && !creationReceipt) {
      setCreateGameError('Прикрепите чек об оплате комиссии перед созданием игры.')
      return
    }

    setIsCreatingGame(true)
    setCreateGameError(null)
    try {
      await createGame({
        sport: createGameForm.sport,
        title: createGameForm.title,
        matchStartAt: matchStart.toISOString(),
        registrationDeadline: deadline.toISOString(),
        venueName: createGameForm.venueName,
        venueAddress: createGameForm.venueAddress,
        venueCity: createGameForm.venueCity,
        maxPlayers,
        pricePerSlot,
        totalCost: pricePerSlot * maxPlayers,
        currency: createGameForm.currency,
        adminCardNumber: createGameForm.adminCardNumber,
      }, profile, creationReceipt)
      setIsCreateGameOpen(false)
      setCreationReceipt(null)
      setCreateGameForm({
        sport: 'mini_football',
        title: '',
        matchStartAt: '',
        registrationDeadline: '',
        venueName: '',
        venueAddress: '',
        venueCity: '',
        maxPlayers: '12',
        pricePerSlot: '0',
        currency: 'сом',
        adminCardNumber: '',
      })
      setNotice('Игра создана.')
      setRefreshKey((value) => value + 1)
      setActiveTab('games')
    } catch (createError) {
      setCreateGameError(errorMessage(createError))
    } finally {
      setIsCreatingGame(false)
    }
  }

  function beginGameEdit(game: Game) {
    if (game.admin_id !== authUserId) return
    setEditGameForm({
      title: game.title, // Title of the game
      matchStartAt: toLocalDateTimeInput(game.match_start_at),
      registrationDeadline: toLocalDateTimeInput(game.registration_deadline),
      venueName: game.venue_name || '',
      venueAddress: game.venue_address || '',
      venueCity: game.venue_city || '',
      maxPlayers: String(game.max_players),
      pricePerSlot: String(game.price_per_slot),
      currency: game.currency || 'сом',
      adminCardNumber: game.admin_card_number || '',
    })
    setEditGameError(null)
    setIsEditingGame(true)
  }

  async function submitGameEdit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!selectedGame || selectedGame.admin_id !== authUserId) return
    if ([editGameForm.title, editGameForm.venueName, editGameForm.venueAddress, editGameForm.venueCity].some((value) => !value.trim())) {
      setEditGameError('Заполните название, площадку, адрес и город игры.')
      return
    }

    const matchStart = new Date(editGameForm.matchStartAt)
    const deadline = new Date(editGameForm.registrationDeadline)
    const maxPlayers = Number(editGameForm.maxPlayers)
    const pricePerSlot = Number(editGameForm.pricePerSlot)
    if (Number.isNaN(matchStart.getTime()) || matchStart.getTime() <= Date.now()) {
      setEditGameError('Укажите дату и время начала в будущем.')
      return
    }
    if (Number.isNaN(deadline.getTime()) || deadline.getTime() > matchStart.getTime() - 15 * 60 * 1000) {
      setEditGameError('Дедлайн записи должен быть минимум за 15 минут до начала игры.')
      return
    }
    if (!Number.isInteger(maxPlayers) || maxPlayers < 2) {
      setEditGameError('Число мест должно быть целым числом не меньше 2.')
      return
    }
    if (!Number.isFinite(pricePerSlot) || pricePerSlot < 0) {
      setEditGameError('Стоимость за место не может быть отрицательной.')
      return
    }

    setIsSavingGame(true)
    setEditGameError(null)
    try {
      const updatedGame = await updateGame(selectedGame.id, {
        title: editGameForm.title,
        matchStartAt: matchStart.toISOString(),
        registrationDeadline: deadline.toISOString(),
        venueName: editGameForm.venueName,
        venueAddress: editGameForm.venueAddress,
        venueCity: editGameForm.venueCity,
        maxPlayers,
        pricePerSlot,
        totalCost: maxPlayers * pricePerSlot,
        currency: editGameForm.currency,
        adminCardNumber: editGameForm.adminCardNumber,
      })
      const gameWithParticipants = { ...updatedGame, participants: selectedGame.participants }
      setSelectedGame(gameWithParticipants)
      setGames((items) => items.map((item) => item.id === gameWithParticipants.id ? gameWithParticipants : item))
      setIsEditingGame(false)
      setNotice('Игра обновлена.')
    } catch (saveError) {
      setEditGameError(errorMessage(saveError))
    } finally {
      setIsSavingGame(false)
    }
  }

  function openBooking(game: Game) {
    setError(null)
    setIsEditingGame(false)
    if (!profile) {
      setPendingGameId(game.id)
      try { window.sessionStorage.setItem('sportmatch.pendingGameId', game.id) } catch {}
      setActiveTab('profile')
      setNotice('Войдите или создайте профиль, чтобы продолжить запись на выбранную игру.')
      return
    }
    setSelectedGame(game)
    setSlots(1)
    setGuestName('')
    setFriend(null)
    setReceipt(null)
  }

  function openGameDetails(game: Game) {
    setGameActionError(null)
    setIsEditingGame(false)
    setSelectedGame(game)
    setSlots(1)
    setGuestName('')
    setFriend(null)
    setReceipt(null)
  }

  function clearPendingGame() {
    setPendingGameId(null)
    try { window.sessionStorage.removeItem('sportmatch.pendingGameId') } catch {}
  }

  useEffect(() => {
    if (!profile || !pendingGameId) return
    if (activeTab !== 'games') {
      setActiveTab('games')
      setRefreshKey((value) => value + 1)
      return
    }
    if (isLoading || gamesLoadedKey !== refreshKey) return

    const game = games.find((item) => item.id === pendingGameId)
    clearPendingGame()
    if (!game || !openForBooking(game)) {
      setError('Выбранная игра больше недоступна для записи.')
      return
    }
    setError(null)
    setIsEditingGame(false)
    setSelectedGame(game)
    setSlots(1)
    setGuestName('')
    setFriend(null)
    setReceipt(null)
  }, [profile, pendingGameId, activeTab, isLoading, gamesLoadedKey, refreshKey, games])

  async function submitBooking(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!selectedGame) return
    if (!profile) {
      setSelectedGame(null)
      setPendingGameId(selectedGame.id)
      try { window.sessionStorage.setItem('sportmatch.pendingGameId', selectedGame.id) } catch {}
      setActiveTab('profile')
      setError('Войдите в профиль, чтобы записаться на игру.')
      return
    }
    if (slots === 2 && (!guestName.trim() || (guestIsShortId && !friend))) return
    if (needsReceipt && !receipt) {
      setError('Прикрепите чек об оплате, прежде чем отправлять заявку на проверку.')
      return
    }

    setIsBooking(true)
    setError(null)
    try {
      const receiptUrl = needsReceipt && receipt ? await uploadReceipt(profile.id, receipt) : null
      await createBooking({
        gameId: selectedGame.id,
        slots,
        guestName: slots === 2 && !friend ? guestName.trim() : null,
        friendUserId: slots === 2 ? friend?.user_id ?? null : null,
        receiptUrl,
      })
      setSelectedGame(null)
      setNotice('Вы записаны. Статус оплаты можно посмотреть в разделе «Мои игры».')
      setRefreshKey((value) => value + 1)
      setActiveTab('games')
    } catch (bookingError) {
      setError(errorMessage(bookingError))
    } finally {
      setIsBooking(false)
    }
  }

  async function changeGameStatus(status: 'in_progress' | 'completed') {
    if (!selectedGame || selectedGame.admin_id !== authUserId) return
    setIsUpdatingGameStatus(true)
    setGameActionError(null)
    try {
      await updateGameStatus(selectedGame.id, status)
      const updatedGame = { ...selectedGame, status }
      setSelectedGame(updatedGame)
      setGames((items) => items.map((item) => item.id === updatedGame.id ? updatedGame : item))
      setCreatedGames((items) => items.map((item) => item.id === updatedGame.id ? updatedGame : item))
      setNotice(status === 'in_progress' ? 'Игра началась.' : 'Игра завершена. Теперь можно выставить оценки участникам.')
    } catch (statusError) {
      setGameActionError(errorMessage(statusError))
    } finally {
      setIsUpdatingGameStatus(false)
    }
  }

  async function reviewBooking(bookingId: string, approve: boolean) {
    setGameActionError(null)
    try {
      await reviewBookingPayment(bookingId, approve)
      const refreshedGames = await fetchGames()
      setGames(refreshedGames)
      setSelectedGame((current) => current
        ? refreshedGames.find((game) => game.id === current.id) ?? current
        : current)
      setNotice(approve ? 'Заявка подтверждена.' : 'Заявка отклонена.')
      setRefreshKey((value) => value + 1)
    } catch (reviewError) {
      setGameActionError(errorMessage(reviewError))
    }
  }

  async function openTournamentRegistration() {
    if (!profile) {
      setActiveTab('profile')
      setError('Войдите в профиль, чтобы заявить команду на турнир.')
      return
    }
    if (!selectedTournament) return
    const firstFree = (selectedTournament.team_slots || []).find((slot) =>
      !slot.team_name?.trim() && !slot.reserved
    )?.number ?? null
    setTournamentTeamName('')
    setTournamentPlayers('')
    setTournamentSlotNumber(firstFree)
    setTournamentReceipt(null)
    setTournamentRegisterError(null)
    setIsTournamentRegisterOpen(true)
  }

  async function submitTournamentRegistration(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!selectedTournament) return
    const teamName = tournamentTeamName.trim()
    const squadPlayers = tournamentPlayers
      .split(/[\n,;]+/)
      .map((value) => value.trim())
      .filter(Boolean)
    if (!teamName) {
      setTournamentRegisterError('Введите название команды.')
      return
    }
    if (!squadPlayers.length) {
      setTournamentRegisterError('Укажите состав команды.')
      return
    }
    if (selectedTournament.entry_fee > 0 && !tournamentReceipt) {
      setTournamentRegisterError('Прикрепите чек об оплате взноса.')
      return
    }

    setIsRegisteringTournament(true)
    setTournamentRegisterError(null)
    try {
      const receiptUrl = tournamentReceipt
        ? await uploadReceipt(profile!.id, tournamentReceipt)
        : null
      await registerTournamentTeam({
        tournamentId: selectedTournament.id,
        slotNumber: tournamentSlotNumber,
        teamName,
        squadPlayers,
        receiptUrl,
      })
      setIsTournamentRegisterOpen(false)
      setNotice('Заявка команды отправлена организатору на проверку.')
      setRefreshKey((value) => value + 1)
    } catch (registrationError) {
      setTournamentRegisterError(errorMessage(registrationError))
    } finally {
      setIsRegisteringTournament(false)
    }
  }

  async function reviewTournament(registrationId: string, approve: boolean) {
    setError(null)
    try {
      await reviewTournamentRegistration(registrationId, approve)
      setNotice(approve ? 'Заявка команды подтверждена.' : 'Заявка команды отклонена.')
      setRefreshKey((value) => value + 1)
    } catch (reviewError) {
      setError(errorMessage(reviewError))
    }
  }

  async function saveGameWinners() {
    if (!selectedGame) return
    setIsSavingGameWinners(true)
    setGameActionError(null)
    try {
      await setGameWinners(selectedGame.id, [...selectedGameWinners])
      const winners = await fetchGameWinners(selectedGame.id)
      setGameWinnersState(winners)
      setSelectedGameWinners(new Set(winners))
      setNotice('Победители игры сохранены.')
      setRefreshKey((value) => value + 1)
    } catch (winnersError) {
      setGameActionError(errorMessage(winnersError))
    } finally {
      setIsSavingGameWinners(false)
    }
  }

  async function submitGameRating(nickname: string, score: number) {
    if (!selectedGame) return
    setSavingRatingNickname(nickname)
    setGameRatingsError(null)
    try {
      await rateMatchParticipant(selectedGame.id, nickname, score)
      const rows = await fetchGameRatings(selectedGame.id)
      setGameRatings(rows)
      setNotice(`Оценка игрока @${nickname} сохранена.`)
    } catch (ratingError) {
      setGameRatingsError(errorMessage(ratingError))
    } finally {
      setSavingRatingNickname(null)
    }
  }

  async function submitAuth(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pin.length < 6) {
      setError('PIN должен содержать не менее 6 символов.')
      return
    }
    setIsAuthenticating(true)
    setError(null)
    try {
      const nextProfile = authMode === 'login'
        ? await signInByNickname(nickname, pin)
        : await registerByNickname(authName, nickname, pin)
      setProfile(nextProfile)
      setAuthUserId(nextProfile.id)
      setNotice(authMode === 'login' ? 'Вы вошли в SportMatch.' : 'Профиль создан.')
      setPin('')
      if (pendingGameId) {
        setActiveTab('games')
        setRefreshKey((value) => value + 1)
      }
    } catch (authError) {
      setError(errorMessage(authError))
    } finally {
      setIsAuthenticating(false)
    }
  }

  async function signInWithGoogle() {
    setIsAuthenticating(true)
    setError(null)
    try {
      const { error: authError } = await getSupabase().auth.signInWithOAuth({
        provider: 'google',
        options: { redirectTo: window.location.origin },
      })
      if (authError) throw authError
    } catch (authError) {
      setError(errorMessage(authError))
      setIsAuthenticating(false)
    }
  }

  async function submitProfileSetup(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!authUserId) return
    const name = profileForm.name.trim()
    const nextNickname = profileForm.nickname.trim()
    const ageValue = profileForm.age.trim()
    const age = ageValue ? Number(ageValue) : null
    if (!name || !nextNickname) {
      setError('Укажите имя и никнейм, чтобы завершить регистрацию.')
      return
    }
    if (name.length > 80) {
      setError('Имя не должно быть длиннее 80 символов.')
      return
    }
    if (nextNickname.length < 3 || nextNickname.length > 32) {
      setError('Никнейм должен содержать от 3 до 32 символов.')
      return
    }
    if (age !== null && (!Number.isInteger(age) || age < 1 || age > 120)) {
      setError('Возраст должен быть целым числом от 1 до 120.')
      return
    }

    setIsSavingProfile(true)
    setError(null)
    try {
      const completedProfile = await completeProfileSetup({
        name,
        nickname: nextNickname,
        age,
        phone: profileForm.phone.trim() || null,
        player_position: profileForm.player_position.trim() || null,
      })
      setProfile(completedProfile)
      setNeedsProfileSetup(false)
      setNotice('Регистрация завершена. Профиль доступен в общих таблицах и рейтинге.')
    } catch (profileError) {
      setError(errorMessage(profileError))
    } finally {
      setIsSavingProfile(false)
    }
  }

  async function handleSignOut() {
    try {
      await signOut()
      setProfile(null)
      setAuthUserId(null)
      setNeedsProfileSetup(false)
      setActiveTab('games')
      setNotice('Вы вышли из профиля.')
    } catch (signOutError) {
      setError(errorMessage(signOutError))
    }
  }

  function beginProfileEdit() {
    if (!profile) return
    setProfileForm({
      name: profile.name || '',
      nickname: profile.nickname || '',
      age: profile.age == null ? '' : String(profile.age),
      phone: profile.phone || '',
      player_position: profile.player_position || '',
    })
    setIsEditingProfile(true)
    setError(null)
  }

  async function submitProfileEdit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!profile) return
    const name = profileForm.name.trim()
    const nickname = profileForm.nickname.trim()
    const ageValue = profileForm.age.trim()
    const age = ageValue ? Number(ageValue) : null
    if (!name || !nickname) {
      setError('Имя и никнейм не должны быть пустыми.')
      return
    }
    if (nickname.length < 3 || nickname.length > 32) {
      setError('Никнейм должен содержать от 3 до 32 символов.')
      return
    }
    if (age !== null && (!Number.isInteger(age) || age < 1 || age > 120)) {
      setError('Возраст должен быть целым числом от 1 до 120.')
      return
    }

    setIsSavingProfile(true)
    setError(null)
    try {
      const updatedProfile = await updateProfile(profile, {
        name,
        nickname,
        age,
        phone: profileForm.phone.trim() || null,
        player_position: profileForm.player_position.trim() || null,
      })
      setProfile(updatedProfile)
      setIsEditingProfile(false)
      setNotice('Профиль обновлён.')
    } catch (profileError) {
      setError(errorMessage(profileError))
    } finally {
      setIsSavingProfile(false)
    }
  }

  async function copyPlayerId(shortId: string) {
    try {
      await navigator.clipboard.writeText(shortId)
    } catch {
      const field = document.createElement('textarea')
      field.value = shortId
      field.style.position = 'fixed'
      field.style.opacity = '0'
      document.body.append(field)
      field.select()
      const copied = document.execCommand('copy')
      field.remove()
      if (!copied) {
        setError('Не удалось скопировать ID. Скопируйте его вручную.')
        return
      }
    }
    setNotice('ID скопирован')
  }

  async function openPlayerDetails(player: LeaderboardEntry) {
    const requestId = ++playerDetailsRequest.current
    setSelectedPlayer(player)
    setPlayerRatings([])
    setPlayerRatingsError(null)
    setIsLoadingPlayerRatings(true)
    try {
      const rows = await fetchPlayerRatings(player.id)
      if (requestId === playerDetailsRequest.current) setPlayerRatings(rows)
    } catch (ratingError) {
      if (requestId === playerDetailsRequest.current) setPlayerRatingsError(errorMessage(ratingError))
    } finally {
      if (requestId === playerDetailsRequest.current) setIsLoadingPlayerRatings(false)
    }
  }

  function closePlayerDetails() {
    playerDetailsRequest.current += 1
    setSelectedPlayer(null)
    setPlayerRatings([])
    setPlayerRatingsError(null)
  }

  function renderGames() {
    return (
      <section className="page-enter space-y-5">
        <div className="flex items-end justify-between gap-3">
          <div>
            <p className="text-xs font-bold uppercase tracking-[0.12em] text-emerald-700">SportMatch / открытые матчи</p>
            <h1 className="mt-1 text-3xl font-extrabold tracking-tight text-slate-950">Игры рядом</h1>
          </div>
          <div className="flex shrink-0 gap-2">
            <button type="button" onClick={openCreateGame} className="rounded-lg bg-emerald-600 px-3 py-2 text-sm font-bold text-white hover:bg-emerald-700">
              + Создать игру
            </button>
            <button type="button" onClick={() => setRefreshKey((value) => value + 1)} className="rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm font-bold text-slate-700 hover:border-emerald-400">
              Обновить
            </button>
          </div>
        </div>

        <label className="flex h-12 items-center gap-3 rounded-lg border border-slate-200 bg-white px-4 shadow-sm">
          <Search size={18} className="shrink-0 text-slate-400" />
          <input value={search} onChange={(event) => setSearch(event.target.value)} className="min-w-0 flex-1 bg-transparent text-sm outline-none placeholder:text-slate-400" placeholder="Игра, спорт или площадка" />
        </label>

        <div className="flex gap-2 overflow-x-auto pb-1">
          {([
            ['all', 'Все'],
            ['mini_football', 'Футбол'],
            ['basketball', 'Баскетбол'],
            ['volleyball', 'Волейбол'],
          ] as Array<[Game['sport'] | 'all', string]>).map(([value, label]) => (
            <button key={value} type="button" onClick={() => setSportFilter(value)} className={`shrink-0 rounded-lg px-4 py-2 text-sm font-bold transition ${sportFilter === value ? 'bg-slate-900 text-white' : 'bg-white text-slate-600 ring-1 ring-slate-200'}`}>
              {label}
            </button>
          ))}
        </div>

        {isLoading && games.length === 0 ? (
          <div className="space-y-3" aria-label="Загрузка игр">
            <div className="skeleton h-44 rounded-lg" />
            <div className="skeleton h-44 rounded-lg" />
          </div>
        ) : filteredGames.length ? (
          <div className="grid gap-3 md:grid-cols-2">
            {filteredGames.map((game) => {
              const free = game.max_players - occupiedSlots(game)
              const isBookedByMe = Boolean(currentProfileHandle && game.participants.some((participant) => participant.nickname === currentProfileHandle))
              return (
                <button key={game.id} type="button" onClick={() => openBooking(game)} className="surface group w-full p-4 text-left transition hover:-translate-y-0.5 hover:border-emerald-300 hover:shadow-md">
                  <div className="flex items-start justify-between gap-3">
                    <div>
                      <span className="inline-flex rounded-md bg-emerald-50 px-2.5 py-1 text-xs font-bold text-emerald-800">{gameSportLabel(game.sport)}</span>
                      <h2 className="mt-3 text-xl font-extrabold text-slate-950">{game.title}</h2>
                    </div>
                    <span className="rounded-md bg-amber-50 px-2.5 py-1 text-xs font-bold text-amber-800">{formatMoney(game.price_per_slot, game.currency)}</span>
                  </div>
                  <div className="mt-4 grid grid-cols-2 gap-3 text-sm text-slate-600">
                    <p className="flex items-center gap-2"><CalendarDays size={16} className="text-emerald-700" />{formatDate(game.match_start_at)} · {formatTime(game.match_start_at)}</p>
                    <p className="flex items-center gap-2"><Users size={16} className="text-emerald-700" />{free} мест свободно</p>
                    <p className="col-span-2 flex items-center gap-2"><MapPin size={16} className="shrink-0 text-emerald-700" />{[game.venue_name, game.venue_address || game.location, game.venue_city].filter(Boolean).join(', ')}</p>
                  </div>
                  <div className="mt-4 flex items-center justify-between border-t border-slate-100 pt-3 text-sm">
                    <span className="text-slate-500">Организатор: {game.admin_name || 'Игрок'}</span>
                    <span className="inline-flex items-center gap-1 font-bold text-emerald-800 group-hover:gap-2">{game.status === 'in_progress' ? 'Игра идёт' : isBookedByMe ? 'Вы записаны' : 'Записаться'} <ChevronRight size={16} /></span>
                  </div>
                </button>
              )
            })}
          </div>
        ) : (
          <EmptyState title="Подходящих игр пока нет" detail="Смените фильтр или загляните позже." icon={Activity} />
        )}
      </section>
    )
  }

  function renderChampionship() {
    return (
      <section className="page-enter space-y-5">
        <div className="flex items-end justify-between gap-3">
          <div>
            <p className="text-xs font-bold uppercase tracking-[0.12em] text-emerald-700">Турниры</p>
            <h1 className="mt-1 text-3xl font-extrabold tracking-tight text-slate-950">Чемпионат</h1>
          </div>
          <button type="button" onClick={() => setRefreshKey((value) => value + 1)} className="rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm font-bold text-slate-700">Обновить</button>
        </div>

        {tournaments.length > 1 && (
          <div className="flex gap-2 overflow-x-auto pb-1">
            {tournaments.map((tournament) => (
              <button key={tournament.id} type="button" onClick={() => setSelectedTournamentId(tournament.id)} className={`shrink-0 rounded-lg px-4 py-2.5 text-sm font-bold ${selectedTournament?.id === tournament.id ? 'bg-emerald-600 text-white' : 'bg-white text-slate-700 ring-1 ring-slate-200'}`}>
                {tournament.title}
              </button>
            ))}
          </div>
        )}

        {!isLoading && tournaments.length === 0 ? (
          <EmptyState title="Турниров пока нет" detail="Новые турниры появятся здесь." icon={Trophy} />
        ) : selectedTournament ? (
          <TournamentPanel
            tournament={selectedTournament}
            registrations={registrations}
            isOwner={Boolean(profile?.is_owner || selectedTournament.created_by === authUserId)}
            onReviewRegistration={(registrationId, approve) => void reviewTournament(registrationId, approve)}
            onRegister={openTournamentRegistration}
          />
        ) : (
          <div className="skeleton h-72 rounded-lg" />
        )}
      </section>
    )
  }

  function renderRating() {
    if (!profile) {
      return (
        <section className="page-enter">
          <div className="mb-5"><p className="text-xs font-bold uppercase tracking-[0.12em] text-emerald-700">Игроки SportMatch</p><h1 className="mt-1 text-3xl font-extrabold tracking-tight text-slate-950">Рейтинг</h1></div>
          <EmptyState title="Войдите, чтобы смотреть рейтинг" detail="Список и статистика игроков доступны участникам SportMatch." icon={ShieldCheck} />
          <button type="button" onClick={() => setActiveTab('profile')} className="mt-4 h-11 w-full rounded-lg bg-emerald-600 font-bold text-white">Перейти ко входу</button>
        </section>
      )
    }

    return (
      <section className="page-enter space-y-4">
        <div className="flex items-end justify-between gap-3">
          <div><p className="text-xs font-bold uppercase tracking-[0.12em] text-emerald-700">Игроки SportMatch</p><h1 className="mt-1 text-3xl font-extrabold tracking-tight text-slate-950">Рейтинг</h1></div>
          <button type="button" onClick={() => setRefreshKey((value) => value + 1)} className="rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm font-bold text-slate-700">Обновить</button>
        </div>
        <p className="text-sm text-slate-500">Нажмите на игрока, чтобы открыть его статистику.</p>
        {isLoading && leaderboard.length === 0 ? (
          <div className="space-y-3" aria-label="Загрузка рейтинга"><div className="skeleton h-24 rounded-lg" /><div className="skeleton h-24 rounded-lg" /></div>
        ) : leaderboard.length ? (
          <div className="space-y-2">
            {leaderboard.map((player, index) => {
              const winRate = player.matches_played > 0 ? Math.round(player.wins * 100 / player.matches_played) : 0
              return (
                <article key={player.id} className="surface flex items-center gap-2 p-3">
                  <button type="button" onClick={() => void openPlayerDetails(player)} className="flex min-w-0 flex-1 items-center gap-3 text-left">
                    <span className={`grid size-9 shrink-0 place-items-center rounded-lg text-xs font-extrabold ${index < 3 ? 'bg-emerald-100 text-emerald-900' : 'bg-slate-100 text-slate-600'}`}>{index + 1}</span>
                    <span className="min-w-0 flex-1">
                      <span className="block truncate font-extrabold text-slate-950">{player.name}{player.id === profile.id ? ' · Вы' : ''}</span>
                      <span className="mt-0.5 block text-xs text-slate-500">{player.matches_played} игр · {player.wins} побед · {winRate}%</span>
                    </span>
                    <span className="shrink-0 rounded-md bg-amber-50 px-2.5 py-1.5 text-sm font-extrabold text-amber-900">★ {player.rating.toFixed(1)}</span>
                  </button>
                  {player.short_id && <CopyIdButton shortId={player.short_id} onCopy={copyPlayerId} />}
                </article>
              )
            })}
          </div>
        ) : !isLoading ? (
          <EmptyState title="Игроков пока нет в рейтинге" detail="Статистика появится после завершённых матчей и оценок." icon={ShieldCheck} />
        ) : null}
      </section>
    )
  }

  function renderMyGames() {
    if (!profile) {
      return <AuthPrompt onOpenProfile={() => setActiveTab('profile')} />
    }
    return (
      <section className="page-enter space-y-4">
        <div className="flex items-end justify-between gap-3">
          <div><p className="text-xs font-bold uppercase tracking-[0.12em] text-emerald-700">Ваш календарь</p><h1 className="mt-1 text-3xl font-extrabold tracking-tight text-slate-950">Мои игры</h1></div>
          <button type="button" onClick={() => setRefreshKey((value) => value + 1)} className="rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm font-bold text-slate-700">Обновить</button>
        </div>
        <div>
          <h2 className="mb-3 text-base font-extrabold text-slate-950">Созданные игры</h2>
          {createdGames.length ? <div className="grid gap-2 md:grid-cols-2">
            {createdGames.map((game) => <button key={game.id} type="button" onClick={() => openGameDetails(game)} className="surface w-full p-4 text-left transition hover:border-emerald-300">
              <div className="flex items-start justify-between gap-3"><div className="min-w-0"><p className="text-xs font-bold text-emerald-700">{gameSportLabel(game.sport)}</p><h3 className="mt-1 truncate text-base font-extrabold text-slate-950">{game.title}</h3></div><span className="shrink-0 rounded-md bg-slate-100 px-2 py-1 text-xs font-bold text-slate-700">{gameStatusLabel(game.status)}</span></div>
              <p className="mt-2 text-sm text-slate-600">{formatDate(game.match_start_at)} · {formatTime(game.match_start_at)} · {occupiedSlots(game)}/{game.max_players} мест</p>
              <p className="mt-1 inline-flex items-center gap-1 text-sm font-bold text-emerald-800">Открыть игру <ChevronRight size={16} /></p>
            </button>)}
          </div> : !isLoading ? <p className="text-sm text-slate-500">Вы ещё не создали ни одной игры.</p> : <div className="skeleton h-24 rounded-lg" />}
        </div>
        <div>
          <h2 className="mb-3 text-base font-extrabold text-slate-950">Мои записи</h2>
        {myBookings.length ? myBookings.map((booking) => (
          <BookingCard key={booking.id} booking={booking} onOpen={booking.games ? () => openGameDetails(booking.games!) : undefined} />
        )) : !isLoading ? <EmptyState title="Записей пока нет" detail="Выберите игру и забронируйте место." icon={CalendarDays} /> : <div className="skeleton h-40 rounded-lg" />}
        </div>
      </section>
    )
  }

  function renderProfile() {
    if (isProfileLoading) return <div className="skeleton h-56 rounded-lg" />
    if (authUserId && needsProfileSetup) {
      return (
        <section className="page-enter mx-auto w-full max-w-md space-y-5">
          <div>
            <p className="text-xs font-bold uppercase tracking-[0.12em] text-emerald-700">Завершение регистрации</p>
            <h1 className="mt-1 text-3xl font-extrabold tracking-tight text-slate-950">Ваш профиль</h1>
            <p className="mt-2 text-sm leading-6 text-slate-600">Укажите никнейм и основные данные, чтобы участвовать в играх и рейтинге SportMatch.</p>
          </div>
          <div className="surface p-5 sm:p-6">
            <form onSubmit={submitProfileSetup} className="space-y-4">
              <Field label="Имя" value={profileForm.name} onChange={(value) => setProfileForm((form) => ({ ...form, name: value }))} autoComplete="name" maxLength={80} required />
              <Field label="Никнейм" value={profileForm.nickname} onChange={(value) => setProfileForm((form) => ({ ...form, nickname: value }))} autoComplete="username" minLength={3} maxLength={32} required />
              <Field label="Возраст" value={profileForm.age} onChange={(value) => setProfileForm((form) => ({ ...form, age: value }))} type="number" min={1} max={120} />
              <Field label="Телефон" value={profileForm.phone} onChange={(value) => setProfileForm((form) => ({ ...form, phone: value }))} type="tel" autoComplete="tel" maxLength={32} />
              <Field label="Позиция" value={profileForm.player_position} onChange={(value) => setProfileForm((form) => ({ ...form, player_position: value }))} maxLength={64} />
              <button type="submit" disabled={isSavingProfile} className="h-12 w-full rounded-lg bg-emerald-600 px-4 font-extrabold text-white disabled:cursor-not-allowed disabled:opacity-50">
                {isSavingProfile ? 'Сохраняем…' : 'Завершить регистрацию'}
              </button>
            </form>
          </div>
        </section>
      )
    }
    if (!profile) {
      return (
        <section className="page-enter mx-auto w-full max-w-md space-y-5">
          <div>
            <p className="text-xs font-bold uppercase tracking-[0.12em] text-emerald-700">SportMatch</p>
            <h1 className="mt-1 text-3xl font-extrabold tracking-tight text-slate-950">{authMode === 'login' ? 'Вход в профиль' : 'Новый профиль'}</h1>
          </div>
          <div className="surface p-5 sm:p-6">
            <div className="mb-5 flex rounded-lg bg-slate-100 p-1">
              <button type="button" onClick={() => { setAuthMode('login'); setError(null) }} className={`flex-1 rounded-md py-2 text-sm font-bold ${authMode === 'login' ? 'bg-white text-slate-950 shadow-sm' : 'text-slate-500'}`}>Войти</button>
              <button type="button" onClick={() => { setAuthMode('register'); setError(null) }} className={`flex-1 rounded-md py-2 text-sm font-bold ${authMode === 'register' ? 'bg-white text-slate-950 shadow-sm' : 'text-slate-500'}`}>Регистрация</button>
            </div>
            <form onSubmit={submitAuth} className="space-y-4">
              {authMode === 'register' && <Field label="Имя" value={authName} onChange={setAuthName} autoComplete="name" required />}
              <Field label="Никнейм" value={nickname} onChange={setNickname} autoComplete="username" minLength={3} required />
              <Field label="PIN (не менее 6 символов)" value={pin} onChange={setPin} type="password" autoComplete={authMode === 'login' ? 'current-password' : 'new-password'} minLength={6} required />
              <button type="submit" disabled={isAuthenticating || !hasSupabaseConfig} className="inline-flex h-12 w-full items-center justify-center gap-2 rounded-lg bg-emerald-600 px-4 font-extrabold text-white transition hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-50">
                {isAuthenticating ? 'Проверяем…' : authMode === 'login' ? 'Войти' : 'Создать профиль'}
              </button>
            </form>
            <div className="my-4 flex items-center gap-3 text-xs font-semibold text-slate-400"><span className="h-px flex-1 bg-slate-200" />или<span className="h-px flex-1 bg-slate-200" /></div>
            <button type="button" onClick={() => void signInWithGoogle()} disabled={isAuthenticating || !hasSupabaseConfig} className="inline-flex h-12 w-full items-center justify-center gap-2 rounded-lg border border-slate-300 bg-white px-4 font-extrabold text-slate-800 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50">
              <span aria-hidden="true" className="text-lg font-black text-blue-600">G</span>
              {isAuthenticating ? 'Переходим к Google…' : 'Войти через Google'}
            </button>
            <p className="mt-4 text-xs leading-5 text-slate-500">Вход использует тот же никнейм и PIN, что и Android-приложение.</p>
          </div>
        </section>
      )
    }
    return (
      <section className="page-enter mx-auto w-full max-w-lg space-y-4">
        <div><p className="text-xs font-bold uppercase tracking-[0.12em] text-emerald-700">Аккаунт</p><h1 className="mt-1 text-3xl font-extrabold tracking-tight text-slate-950">Профиль</h1></div>
        {isEditingProfile ? (
          <div className="surface p-5">
            <form onSubmit={submitProfileEdit} className="space-y-4">
              <Field label="Имя" value={profileForm.name} onChange={(value) => setProfileForm((form) => ({ ...form, name: value }))} autoComplete="name" maxLength={80} required />
              <Field label="Никнейм для входа" value={profileForm.nickname} onChange={(value) => setProfileForm((form) => ({ ...form, nickname: value }))} autoComplete="username" minLength={3} maxLength={32} required />
              <Field label="Возраст" value={profileForm.age} onChange={(value) => setProfileForm((form) => ({ ...form, age: value }))} type="number" min={1} max={120} />
              <Field label="Телефон" value={profileForm.phone} onChange={(value) => setProfileForm((form) => ({ ...form, phone: value }))} type="tel" autoComplete="tel" maxLength={32} />
              <Field label="Позиция" value={profileForm.player_position} onChange={(value) => setProfileForm((form) => ({ ...form, player_position: value }))} maxLength={64} />
              <div className="flex gap-2">
                <button type="button" onClick={() => setIsEditingProfile(false)} className="h-11 flex-1 rounded-lg border border-slate-200 font-bold text-slate-700">Отмена</button>
                <button type="submit" disabled={isSavingProfile} className="h-11 flex-1 rounded-lg bg-emerald-600 font-bold text-white disabled:opacity-50">{isSavingProfile ? 'Сохраняем…' : 'Сохранить'}</button>
              </div>
            </form>
          </div>
        ) : (
        <div className="surface p-5">
          <div className="flex items-center gap-4">
            <div className="grid size-14 place-items-center rounded-lg bg-emerald-100 text-lg font-black text-emerald-800">SM</div>
            <div className="min-w-0"><p className="truncate text-xl font-extrabold text-slate-950">{profile.name || profile.nickname || 'Игрок'}</p><p className="text-sm text-slate-500">{profile.nickname ? `@${profile.nickname}` : 'Профиль SportMatch'}</p></div>
          </div>
          <div className="mt-5 grid grid-cols-2 gap-3">
            <div className="rounded-lg bg-slate-50 p-3">
              <p className="text-xs font-semibold text-slate-500">ID игрока</p>
              <div className="mt-1 flex items-center justify-between gap-2">
                <p className="truncate text-sm font-extrabold text-slate-900">{profile.public_id || 'Назначается'}</p>
                {profile.public_id && <CopyIdButton shortId={profile.public_id} onCopy={copyPlayerId} />}
              </div>
            </div>
            <InfoTile label="Роль" value={profile.is_owner ? 'Владелец' : 'Участник'} />
            <InfoTile label="Возраст" value={profile.age ? `${profile.age} лет` : 'Не указан'} />
            <InfoTile label="Телефон" value={profile.phone || 'Не указан'} />
            <InfoTile label="Позиция" value={profile.player_position || 'Не указана'} />
            <InfoTile label="Рейтинг" value={`${Number(profile.rating || 5).toFixed(1)} / 10`} />
          </div>
          <button type="button" onClick={beginProfileEdit} className="mt-5 h-11 w-full rounded-lg bg-emerald-600 text-sm font-bold text-white hover:bg-emerald-700">Редактировать профиль</button>
          <button type="button" onClick={() => void handleSignOut()} className="mt-2 inline-flex h-11 w-full items-center justify-center gap-2 rounded-lg border border-slate-200 text-sm font-bold text-slate-700 hover:border-rose-300 hover:text-rose-700"><LogOut size={17} />Выйти</button>
        </div>
        )}
      </section>
    )
  }

  return (
    <div className="app-shell">
      <header className="app-header sticky top-0 z-30 flex items-center justify-between border-b border-slate-200/80 bg-white/95 px-4 backdrop-blur-md sm:px-6">
        <button type="button" onClick={() => setActiveTab('games')} className="flex min-w-0 items-center gap-3 text-left" aria-label="SportMatch, игры">
          <span className="grid size-11 shrink-0 place-items-center rounded-lg bg-emerald-600 text-sm font-black text-white shadow-sm">SM</span>
          <span className="min-w-0"><span className="block truncate text-base font-extrabold leading-tight text-slate-950">SportMatch</span><span className="block truncate text-xs text-slate-500">Играй своей командой</span></span>
        </button>
        <button type="button" onClick={() => setActiveTab('profile')} className="inline-flex h-10 shrink-0 items-center gap-2 rounded-lg bg-emerald-50 px-3 text-sm font-bold text-emerald-800">
          <CircleUserRound size={17} />{profile?.nickname || 'Войти'}
        </button>
      </header>

      <main className="main-content">
        {!hasSupabaseConfig && (
          <div className="mb-5 flex items-start gap-3 rounded-lg border border-amber-300 bg-amber-50 p-4 text-sm text-amber-950">
            <CircleAlert size={19} className="mt-0.5 shrink-0" />
            <p>Подключите Supabase: скопируйте <code className="rounded bg-amber-100 px-1.5 py-0.5">.env.example</code> в <code className="rounded bg-amber-100 px-1.5 py-0.5">.env.local</code> и заполните URL и anon key.</p>
          </div>
        )}
        {notice && <div role="status" className="mb-4 flex items-center justify-between gap-3 rounded-lg border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm font-semibold text-emerald-900"><span>{notice}</span><button type="button" onClick={() => setNotice(null)} aria-label="Скрыть сообщение"><X size={17} /></button></div>}
        {error && <div role="alert" className="mb-4 flex items-start justify-between gap-3 rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-900"><span>{error}</span><button type="button" onClick={() => setError(null)} aria-label="Скрыть ошибку"><X size={17} /></button></div>}

        {activeTab === 'games' && renderGames()}
        {activeTab === 'championship' && renderChampionship()}
        {activeTab === 'rating' && renderRating()}
        {activeTab === 'my-games' && renderMyGames()}
        {activeTab === 'profile' && renderProfile()}
      </main>

      <nav className="mobile-tabs fixed inset-x-0 bottom-0 z-40 mx-auto grid w-full max-w-[980px] grid-cols-5 border-t border-slate-200 bg-white/96 px-1 pt-2 shadow-[0_-8px_24px_rgba(27,39,50,0.06)] backdrop-blur-md md:rounded-t-lg" aria-label="Основная навигация">
        {tabs.map(({ id, label, icon: Icon }) => {
          const selected = id === activeTab
          return (
            <button key={id} type="button" aria-current={selected ? 'page' : undefined} onClick={() => { setError(null); setActiveTab(id) }} className={`flex min-w-0 flex-col items-center justify-center gap-1 rounded-md px-1 py-1.5 text-[10px] font-bold leading-tight transition sm:text-xs ${selected ? 'text-emerald-700' : 'text-slate-500 hover:text-slate-800'}`}>
              <Icon size={20} strokeWidth={selected ? 2.5 : 2} />
              <span className="truncate">{label}</span>
            </button>
          )
        })}
      </nav>

      {selectedPlayer && <PlayerDetailsDialog player={selectedPlayer} ratings={playerRatings} isLoading={isLoadingPlayerRatings} error={playerRatingsError} onClose={closePlayerDetails} onCopyId={copyPlayerId} />}

      {isCreateGameOpen && (
        <div className="fixed inset-0 z-50 flex items-end justify-center bg-slate-950/45 p-0 backdrop-blur-[2px] sm:items-center sm:p-4" onMouseDown={(event) => { if (event.target === event.currentTarget) setIsCreateGameOpen(false) }}>
          <section role="dialog" aria-modal="true" aria-labelledby="create-game-title" className="max-h-[92dvh] w-full max-w-xl overflow-y-auto rounded-t-xl bg-white p-5 pb-[calc(20px+env(safe-area-inset-bottom))] shadow-2xl sm:rounded-xl sm:p-6">
            <div className="mb-5 flex items-start justify-between gap-4">
              <div><p className="text-xs font-bold uppercase tracking-[0.12em] text-emerald-700">Новая игра</p><h2 id="create-game-title" className="mt-1 text-2xl font-extrabold text-slate-950">Создать игру</h2></div>
              <button type="button" onClick={() => setIsCreateGameOpen(false)} aria-label="Закрыть" className="grid size-10 shrink-0 place-items-center rounded-lg bg-slate-100 text-slate-700"><X size={19} /></button>
            </div>

            <form onSubmit={submitCreateGame} className="space-y-4">
              <label className="block space-y-1.5"><span className="text-sm font-bold text-slate-700">Вид спорта</span><select value={createGameForm.sport} onChange={(event) => setCreateGameForm((form) => ({ ...form, sport: event.target.value as Game['sport'] }))} className="h-12 w-full rounded-lg border border-slate-300 bg-white px-3.5 text-base text-slate-950"><option value="mini_football">Мини-футбол</option><option value="basketball">Баскетбол</option><option value="volleyball">Волейбол</option></select></label>
              <Field label="Название" value={createGameForm.title} onChange={(value) => { setCreateGameForm((form) => ({ ...form, title: value })); setCreateGameError(null) }} maxLength={100} required />
              <div className="grid gap-4 sm:grid-cols-2">
                <Field label="Дата и время начала" value={createGameForm.matchStartAt} onChange={(value) => setCreateGameForm((form) => ({ ...form, matchStartAt: value }))} type="datetime-local" required />
                <Field label="Дедлайн записи" value={createGameForm.registrationDeadline} onChange={(value) => setCreateGameForm((form) => ({ ...form, registrationDeadline: value }))} type="datetime-local" />
              </div>
              <Field label="Площадка" value={createGameForm.venueName} onChange={(value) => { setCreateGameForm((form) => ({ ...form, venueName: value })); setCreateGameError(null) }} maxLength={100} required />
              <Field label="Адрес" value={createGameForm.venueAddress} onChange={(value) => { setCreateGameForm((form) => ({ ...form, venueAddress: value })); setCreateGameError(null) }} maxLength={160} required />
              <Field label="Город" value={createGameForm.venueCity} onChange={(value) => { setCreateGameForm((form) => ({ ...form, venueCity: value })); setCreateGameError(null) }} maxLength={80} required />
              {createRequiredMissing && <p role="alert" className="text-sm font-semibold text-rose-700">Заполните название, площадку, адрес и город игры.</p>}
              <div className="grid gap-4 sm:grid-cols-3">
                <Field label="Число мест" value={createGameForm.maxPlayers} onChange={(value) => setCreateGameForm((form) => ({ ...form, maxPlayers: value }))} type="number" min={2} required />
                <Field label="Стоимость за место" value={createGameForm.pricePerSlot} onChange={(value) => setCreateGameForm((form) => ({ ...form, pricePerSlot: value }))} type="number" min={0} />
                <label className="block space-y-1.5"><span className="text-sm font-bold text-slate-700">Валюта</span><select value={createGameForm.currency} onChange={(event) => setCreateGameForm((form) => ({ ...form, currency: event.target.value }))} className="h-12 w-full rounded-lg border border-slate-300 bg-white px-3.5 text-base text-slate-950"><option value="сом">сом</option><option value="₽">₽</option><option value="USD">USD</option><option value="EUR">EUR</option></select></label>
              </div>
              <Field label="Реквизиты организатора" value={createGameForm.adminCardNumber} onChange={(value) => setCreateGameForm((form) => ({ ...form, adminCardNumber: value }))} maxLength={128} />
              {creationFeeRequired && <div className="space-y-2 rounded-lg border border-amber-200 bg-amber-50 p-3">
                <p className="text-sm font-extrabold text-slate-900">Комиссия за создание: {formatMoney(creationSettings?.fee || 0, creationSettings?.currency)}</p>
                <p className="rounded-md bg-white p-2.5 font-mono text-sm text-slate-800">{creationSettings?.cardNumber || 'Реквизиты не настроены'}</p>
                <label className="flex cursor-pointer items-center justify-center gap-2 rounded-lg border border-dashed border-slate-300 bg-white px-4 py-3 text-sm font-bold text-slate-700 hover:border-emerald-500"><FileUp size={18} />{creationReceipt ? creationReceipt.name : 'Прикрепить чек комиссии'}<input type="file" accept="image/jpeg,image/png,image/webp" required className="sr-only" onChange={(event) => { setCreationReceipt(event.target.files?.[0] || null); setCreateGameError(null) }} /></label>
                <p className="text-xs text-slate-600">JPG, PNG или WebP, до 8 МБ. Без чека игра не будет создана.</p>
              </div>}
              {isLoadingCreationSettings && <p className="text-sm text-slate-500">Проверяем условия создания игры…</p>}
              {createGameError && <p role="alert" className="rounded-lg bg-rose-50 p-3 text-sm font-semibold text-rose-800">{createGameError}</p>}
              <button type="submit" disabled={isCreatingGame || isLoadingCreationSettings || !creationSettings || createRequiredMissing || (creationFeeRequired && !creationReceipt)} className="h-12 w-full rounded-lg bg-emerald-600 px-4 font-extrabold text-white hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-50">{isCreatingGame ? 'Создаём…' : 'Создать игру'}</button>
            </form>
          </section>
        </div>
      )}

      {isTournamentRegisterOpen && selectedTournament && (
        <div className="fixed inset-0 z-50 flex items-end justify-center bg-slate-950/45 p-0 backdrop-blur-[2px] sm:items-center sm:p-4" onMouseDown={(event) => { if (event.target === event.currentTarget) setIsTournamentRegisterOpen(false) }}>
          <section role="dialog" aria-modal="true" aria-labelledby="tournament-register-title" className="max-h-[92dvh] w-full max-w-xl overflow-y-auto rounded-t-xl bg-white p-5 pb-[calc(20px+env(safe-area-inset-bottom))] shadow-2xl sm:rounded-xl sm:p-6">
            <div className="mb-5 flex items-start justify-between gap-4">
              <div><p className="text-xs font-bold uppercase tracking-[0.12em] text-emerald-700">Регистрация команды</p><h2 id="tournament-register-title" className="mt-1 text-2xl font-extrabold text-slate-950">{selectedTournament.title}</h2></div>
              <button type="button" onClick={() => setIsTournamentRegisterOpen(false)} aria-label="Закрыть" className="grid size-10 shrink-0 place-items-center rounded-lg bg-slate-100 text-slate-700"><X size={19} /></button>
            </div>
            <form onSubmit={submitTournamentRegistration} className="space-y-4">
              <Field label="Название команды" value={tournamentTeamName} onChange={setTournamentTeamName} maxLength={40} required />
              <label className="block space-y-1.5"><span className="text-sm font-bold text-slate-700">Состав игроков</span><textarea value={tournamentPlayers} onChange={(event) => setTournamentPlayers(event.target.value)} rows={5} className="w-full resize-y rounded-lg border border-slate-300 px-3.5 py-3 text-base text-slate-950" placeholder="Имена или короткие ID игроков через запятую" required /></label>
              {(selectedTournament.team_slots || []).length > 0 && <label className="block space-y-1.5"><span className="text-sm font-bold text-slate-700">Слот команды</span><select value={tournamentSlotNumber ?? ''} onChange={(event) => setTournamentSlotNumber(event.target.value ? Number(event.target.value) : null)} className="h-12 w-full rounded-lg border border-slate-300 bg-white px-3.5 text-base text-slate-950"><option value="">Любой свободный слот</option>{(selectedTournament.team_slots || []).filter((slot) => !slot.team_name?.trim() && !slot.reserved).map((slot) => <option key={slot.number} value={slot.number}>Слот {slot.number}</option>)}</select></label>}
              {selectedTournament.entry_fee > 0 && <div className="space-y-2 rounded-lg border border-amber-200 bg-amber-50 p-3">
                <p className="text-sm font-extrabold text-slate-900">Взнос: {formatMoney(selectedTournament.entry_fee, selectedTournament.currency)}</p>
                <label className="flex cursor-pointer items-center justify-center gap-2 rounded-lg border border-dashed border-slate-300 bg-white px-4 py-3 text-sm font-bold text-slate-700 hover:border-emerald-500"><FileUp size={18} />{tournamentReceipt ? tournamentReceipt.name : 'Прикрепить чек взноса'}<input type="file" accept="image/jpeg,image/png,image/webp" required className="sr-only" onChange={(event) => setTournamentReceipt(event.target.files?.[0] || null)} /></label>
              </div>}
              {tournamentRegisterError && <p role="alert" className="rounded-lg bg-rose-50 p-3 text-sm font-semibold text-rose-700">{tournamentRegisterError}</p>}
              <button type="submit" disabled={isRegisteringTournament} className="h-12 w-full rounded-lg bg-emerald-600 px-4 font-extrabold text-white disabled:cursor-not-allowed disabled:opacity-50">{isRegisteringTournament ? 'Отправляем заявку…' : 'Заявить команду'}</button>
            </form>
          </section>
        </div>
      )}

      {selectedGame && (
        <BookingSheet
          game={selectedGame}
          slots={slots}
          guestName={guestName}
          friend={friend}
          friendMessage={friendMessage}
          isLookingUpFriend={isLookingUpFriend}
          receipt={receipt}
          isSignedIn={Boolean(profile)}
          isOwnGame={isOwnGame}
          needsReceipt={needsReceipt}
          availableSlots={availableSlots}
          canBook={canBook}
          isAlreadyBooked={isAlreadyBooked}
          isBooking={isBooking}
          canRateGame={canRateSelectedGame}
          currentRaterNickname={currentProfileHandle || ''}
          gameRatings={gameRatings}
          selectedGameWinners={selectedGameWinners}
          isLoadingGameRatings={isLoadingGameRatings}
          gameRatingsError={gameRatingsError}
          gameActionError={gameActionError}
          isUpdatingGameStatus={isUpdatingGameStatus}
          savingRatingNickname={savingRatingNickname}
          isSavingGameWinners={isSavingGameWinners}
          ratingScores={ratingScores}
          isEditingGame={isEditingGame}
          editForm={editGameForm}
          editError={editGameError}
          isSavingGame={isSavingGame}
          onClose={() => { setSelectedGame(null); setIsEditingGame(false) }}
          onStartEdit={() => beginGameEdit(selectedGame)}
          onCancelEdit={() => { setIsEditingGame(false); setEditGameError(null) }}
          onEditFormChange={(key, value) => setEditGameForm((form) => ({ ...form, [key]: value }))}
          onSubmitEdit={submitGameEdit}
          onStartMatch={() => void changeGameStatus('in_progress')}
          onFinishMatch={() => void changeGameStatus('completed')}
          onRatingScoreChange={(nickname, score) => setRatingScores((scores) => ({ ...scores, [nickname]: score }))}
          onRateParticipant={(nickname, score) => void submitGameRating(nickname, score)}
          onReviewBooking={(bookingId, approve) => void reviewBooking(bookingId, approve)}
          onToggleGameWinner={(nickname) => setSelectedGameWinners((winners) => {
            const next = new Set(winners)
            if (next.has(nickname)) next.delete(nickname)
            else next.add(nickname)
            return next
          })}
          onSaveGameWinners={() => void saveGameWinners()}
          onSlotsChange={setSlots}
          onGuestChange={setGuestName}
          onReceiptChange={setReceipt}
          onSubmit={submitBooking}
        />
      )}
    </div>
  )
}

function EmptyState({ title, detail, icon: Icon }: { title: string; detail: string; icon: LucideIcon }) {
  return (
    <div className="surface flex min-h-52 flex-col items-center justify-center px-6 py-10 text-center">
      <span className="mb-4 grid size-12 place-items-center rounded-lg bg-emerald-50 text-emerald-700"><Icon size={23} /></span>
      <h2 className="text-lg font-extrabold text-slate-950">{title}</h2>
      <p className="mt-1 max-w-xs text-sm leading-6 text-slate-500">{detail}</p>
    </div>
  )
}

function AuthPrompt({ onOpenProfile }: { onOpenProfile: () => void }) {
  return <div className="page-enter"><div className="mb-5"><p className="text-xs font-bold uppercase tracking-[0.12em] text-emerald-700">Ваш календарь</p><h1 className="mt-1 text-3xl font-extrabold tracking-tight text-slate-950">Мои игры</h1></div><EmptyState title="Войдите, чтобы посмотреть записи" detail="Ваши брони и статусы оплаты доступны в профиле." icon={CalendarDays} /><button type="button" onClick={onOpenProfile} className="mt-4 h-11 w-full rounded-lg bg-emerald-600 font-bold text-white">Перейти ко входу</button></div>
}

function Field({ label, value, onChange, type = 'text', autoComplete, minLength, maxLength, min, max, required }: {
  label: string
  value: string
  onChange: (value: string) => void
  type?: string
  autoComplete?: string
  minLength?: number
  maxLength?: number
  min?: number
  max?: number
  required?: boolean
}) {
  return <label className="block space-y-1.5"><span className="text-sm font-bold text-slate-700">{label}{required && <span className="text-rose-600"> *</span>}</span><input type={type} value={value} onChange={(event) => onChange(event.target.value)} autoComplete={autoComplete} minLength={minLength} maxLength={maxLength} min={min} max={max} required={required} className="h-12 w-full rounded-lg border border-slate-300 bg-white px-3.5 text-base text-slate-950 placeholder:text-slate-400" /></label>
}

function InfoTile({ label, value }: { label: string; value: string }) {
  return <div className="rounded-lg bg-slate-50 p-3"><p className="text-xs font-semibold text-slate-500">{label}</p><p className="mt-1 truncate text-sm font-extrabold text-slate-900">{value}</p></div>
}

function CopyIdButton({ shortId, onCopy }: { shortId: string; onCopy: (value: string) => void | Promise<void> }) {
  return (
    <button type="button" title="Скопировать ID" aria-label={`Скопировать ID ${shortId}`} onClick={(event) => { event.stopPropagation(); void onCopy(shortId) }} className="grid size-9 shrink-0 place-items-center rounded-lg border border-slate-200 bg-white text-emerald-800 hover:border-emerald-400 hover:bg-emerald-50">
      <Copy size={16} />
    </button>
  )
}

function PlayerDetailsDialog({ player, ratings, isLoading, error, onClose, onCopyId }: {
  player: LeaderboardEntry
  ratings: PlayerRating[]
  isLoading: boolean
  error: string | null
  onClose: () => void
  onCopyId: (value: string) => void | Promise<void>
}) {
  const winRate = player.matches_played > 0 ? Math.round(player.wins * 100 / player.matches_played) : 0
  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center bg-slate-950/45 p-0 backdrop-blur-[2px] sm:items-center sm:p-4" onMouseDown={(event) => { if (event.target === event.currentTarget) onClose() }}>
      <section role="dialog" aria-modal="true" aria-labelledby="player-stat-title" className="max-h-[88dvh] w-full max-w-lg overflow-y-auto rounded-t-xl bg-white p-5 pb-[calc(20px+env(safe-area-inset-bottom))] shadow-2xl sm:rounded-xl sm:p-6">
        <div className="flex items-start justify-between gap-4">
          <div className="min-w-0">
            <p className="text-xs font-bold uppercase tracking-[0.12em] text-emerald-700">Статистика игрока</p>
            <h2 id="player-stat-title" className="mt-1 truncate text-2xl font-extrabold text-slate-950">{player.name}</h2>
            {player.short_id && <div className="mt-2 flex items-center gap-2"><span className="font-mono text-sm font-bold text-emerald-800">{player.short_id}</span><CopyIdButton shortId={player.short_id} onCopy={onCopyId} /></div>}
          </div>
          <button type="button" onClick={onClose} aria-label="Закрыть статистику" className="grid size-10 shrink-0 place-items-center rounded-lg bg-slate-100 text-slate-700"><X size={19} /></button>
        </div>

        <div className="mt-5 grid grid-cols-3 gap-2">
          <InfoTile label="Рейтинг" value={`${player.rating.toFixed(1)} / 10`} />
          <InfoTile label="Матчей" value={String(player.matches_played)} />
          <InfoTile label="Побед" value={`${player.wins} · ${winRate}%`} />
        </div>

        <div className="mt-5">
          <h3 className="mb-3 text-sm font-extrabold text-slate-900">Полученные оценки</h3>
          {isLoading ? <div className="skeleton h-20 rounded-lg" /> : error ? <p role="alert" className="rounded-lg bg-rose-50 p-3 text-sm text-rose-800">{error}</p> : ratings.length ? (
            <div className="space-y-2">
              {ratings.map((rating) => <div key={rating.id} className="flex items-center justify-between rounded-lg bg-slate-50 px-3 py-2.5"><span className="text-sm text-slate-600">{rating.created_at ? formatFullDate(rating.created_at) : 'Оценка'}</span><strong className="text-sm text-emerald-800">{rating.score} / 10</strong></div>)}
            </div>
          ) : <p className="rounded-lg bg-slate-50 p-3 text-sm text-slate-500">Оценок пока нет.</p>}
        </div>
      </section>
    </div>
  )
}

function BookingCard({ booking, onOpen }: { booking: MyBooking; onOpen?: () => void }) {
  const game = booking.games
  const statusLabel = booking.payment_status === 'confirmed'
    ? 'Подтверждена'
    : booking.payment_status === 'rejected' ? 'Отклонена' : 'На проверке'
  const statusColor = booking.payment_status === 'confirmed'
    ? 'bg-emerald-50 text-emerald-800'
    : booking.payment_status === 'rejected' ? 'bg-rose-50 text-rose-800' : 'bg-amber-50 text-amber-800'
  return (
    <article className="surface p-4">
      <div className="flex items-start justify-between gap-3">
        <div><p className="text-xs font-bold text-emerald-700">{game ? gameSportLabel(game.sport) : 'Матч'}</p><h2 className="mt-1 text-lg font-extrabold text-slate-950">{game?.title || 'Игра'}</h2></div>
        <span className={`shrink-0 rounded-md px-2.5 py-1 text-xs font-bold ${statusColor}`}>{statusLabel}</span>
      </div>
      <div className="mt-3 flex flex-wrap gap-x-4 gap-y-2 text-sm text-slate-600"><span className="inline-flex items-center gap-1.5"><CalendarDays size={15} />{game ? formatDate(game.match_start_at) : 'Дата уточняется'}</span><span className="inline-flex items-center gap-1.5"><Users size={15} />{booking.slots_count} {booking.slots_count === 1 ? 'место' : 'места'}</span><span>{formatMoney(booking.amount, booking.currency || game?.currency || 'сом')}</span></div>
      {onOpen && <button type="button" onClick={onOpen} className="mt-3 inline-flex items-center gap-1 text-sm font-bold text-emerald-800">Открыть игру <ChevronRight size={16} /></button>}
    </article>
  )
}

function TournamentPanel({ tournament, registrations, isOwner, onReviewRegistration, onRegister }: { tournament: Tournament; registrations: TournamentRegistration[]; isOwner: boolean; onReviewRegistration: (registrationId: string, approve: boolean) => void; onRegister: () => void }) {
  const slots = tournament.team_slots || []
  const teams = slots.filter((slot) => Boolean(slot.team_name?.trim()))
  const capacity = tournament.teams_count || slots.length
  const visibleRegistrations = registrations.filter((item) => item.tournament_id === tournament.id)
  const approved = visibleRegistrations.filter((item) => ['approved', 'confirmed'].includes(item.status))
  const byId = new Map(approved.map((item) => [item.id, item]))
  const rosters = teams.map((slot) => {
    const registration = (slot.registration_id ? byId.get(slot.registration_id) : undefined) ||
      approved.find((item) => item.team_name.toLowerCase() === slot.team_name?.toLowerCase())
    return { name: slot.team_name || 'Команда', players: registration?.squad_players || [] }
  })
  const [resolvedRosterNames, setResolvedRosterNames] = useState<Record<string, string>>({})
  const rosterValues = [...new Set(rosters.flatMap((team) => team.players))]
  useEffect(() => {
    let active = true
    const shortIds = rosterValues.filter((value) => /^[a-z]{2}\d{4}$/i.test(value.trim()))
    if (!shortIds.length) {
      setResolvedRosterNames({})
      return
    }
    void Promise.all(shortIds.map(async (value) => {
      const friend = await lookupFriend(value)
      return [value.trim().toUpperCase(), friend?.name?.trim() || value.trim()] as const
    })).then((entries) => {
      if (active) setResolvedRosterNames(Object.fromEntries(entries))
    }).catch(() => {
      if (active) setResolvedRosterNames({})
    })
    return () => { active = false }
  }, [rosterValues.join('|')])
  const displayRoster = (values: string[]) => values.map((value) => {
    const key = value.trim().toUpperCase()
    return resolvedRosterNames[key] || value.trim()
  })
  const statusLabel = tournament.status === 'completed' ? 'Завершён' : tournament.status === 'active' ? 'Идёт' : 'Регистрация'
  const standings = tournamentStandings(tournament)
  const playoffChampion = tournament.playoff_bracket?.at(-1)?.matches?.[0]
  const champion = playoffChampion?.bye
    ? playoffChampion.team_a
    : playoffChampion && playoffChampion.score_a !== null && playoffChampion.score_b !== null
      ? playoffChampion.score_a > playoffChampion.score_b ? playoffChampion.team_a : playoffChampion.team_b
      : null

  return (
    <article className="page-enter space-y-4">
      <div className="surface overflow-hidden">
        <div className="h-1.5 bg-emerald-500" />
        <div className="p-4 sm:p-5">
          <div className="flex items-start justify-between gap-3"><div><span className="inline-flex rounded-md bg-emerald-50 px-2.5 py-1 text-xs font-bold text-emerald-800">{tournamentSportLabel(tournament.sport_type)}</span><h2 className="mt-3 text-2xl font-extrabold leading-tight text-slate-950">{tournament.title}</h2></div><span className="rounded-md bg-slate-100 px-2.5 py-1 text-xs font-bold text-slate-700">{statusLabel}</span></div>
          <div className="mt-4 grid grid-cols-2 gap-2 rounded-lg bg-slate-50 p-3 sm:grid-cols-4">
            <InfoTile label="Команд" value={`${teams.length} / ${capacity || '—'}`} />
            <InfoTile label="Старт" value={formatFullDate(tournament.start_date)} />
            <InfoTile label="Взнос" value={formatMoney(tournament.entry_fee, tournament.currency)} />
            <InfoTile label="Площадок" value={String(tournament.courts_count)} />
          </div>
          {tournament.venue && <p className="mt-4 flex items-center gap-2 text-sm text-slate-600"><MapPin size={16} />{tournament.venue}</p>}
        </div>
      </div>

      <div className="surface p-4 sm:p-5">
        <div className="mb-3 flex items-center justify-between"><h3 className="text-base font-extrabold text-slate-950">Слоты команд</h3><span className="text-xs font-semibold text-slate-500">{slots.length} мест</span></div>
        {slots.length ? <div className="grid gap-2 sm:grid-cols-2">
          {slots.map((slot) => {
            const registration = slot.registration_id ? visibleRegistrations.find((item) => item.id === slot.registration_id) : null
            const name = slot.team_name || (slot.reserved ? slot.pending_team || 'Заявка на проверке' : 'Свободно')
            return <div key={slot.number} className={`rounded-lg px-3 py-3 ${slot.team_name ? 'bg-emerald-50' : slot.reserved ? 'bg-amber-50' : 'bg-slate-50'}`}>
              <div className="flex items-center justify-between gap-2"><span className="text-sm font-bold text-slate-800">{slot.number}. {name}</span>{slot.team_name ? <Check size={16} className="shrink-0 text-emerald-700" /> : null}</div>
              {slot.team_name && registration?.squad_players?.length ? <p className="mt-1.5 text-xs leading-5 text-slate-600">{displayRoster(registration.squad_players).join(', ')}</p> : null}
            </div>
          })}
        </div> : <p className="text-sm text-slate-500">Слоты ещё не опубликованы.</p>}
      </div>

      {tournament.status !== 'completed' && tournament.status !== 'active' && (slots.some((slot) => !slot.team_name?.trim() && !slot.reserved) || !slots.length) && <button type="button" onClick={onRegister} className="h-12 w-full rounded-lg bg-emerald-600 px-4 font-extrabold text-white hover:bg-emerald-700">Заявить команду</button>}

      {isOwner && visibleRegistrations.some((item) => item.status === 'pending') && <div className="surface p-4 sm:p-5">
        <h3 className="mb-3 text-base font-extrabold text-slate-950">Заявки команд на проверке</h3>
        <div className="space-y-2">
          {visibleRegistrations.filter((item) => item.status === 'pending').map((registration) => <div key={registration.id} className="rounded-lg border border-amber-200 bg-amber-50 p-3">
            <p className="font-extrabold text-slate-900">Команда «{registration.team_name}»</p>
            {registration.squad_players.length > 0 && <p className="mt-1 text-sm text-slate-600">Состав: {displayRoster(registration.squad_players).join(', ')}</p>}
            <p className="mt-1 text-sm font-bold text-slate-700">Взнос: {formatMoney(registration.fee_paid || 0, registration.currency || tournament.currency)}</p>
            <div className="mt-3 grid grid-cols-2 gap-2">
              <button type="button" onClick={() => onReviewRegistration(registration.id, true)} className="h-10 rounded-lg bg-emerald-700 px-3 text-sm font-bold text-white">Подтвердить</button>
              <button type="button" onClick={() => onReviewRegistration(registration.id, false)} className="h-10 rounded-lg border border-rose-300 bg-white px-3 text-sm font-bold text-rose-700">Отклонить</button>
            </div>
          </div>)}
        </div>
      </div>}

      {rosters.some((item) => item.players.length > 0) && (
        <div className="surface p-4 sm:p-5">
          <h3 className="mb-3 text-base font-extrabold text-slate-950">Составы команд</h3>
          <div className="space-y-2">
            {rosters.filter((item) => item.players.length > 0).map((team) => <div key={team.name} className="rounded-lg border border-slate-100 p-3"><p className="font-bold text-slate-900">{team.name}</p><p className="mt-1 text-sm leading-6 text-slate-600">{displayRoster(team.players).join(', ')}</p></div>)}
          </div>
        </div>
      )}

      {tournament.status === 'completed' && (
        <div className="surface p-4 sm:p-5">
          <h3 className="mb-3 text-base font-extrabold text-slate-950">Итоги турнира</h3>
          {champion && <p className="mb-3 rounded-lg bg-emerald-50 px-3 py-3 font-extrabold text-emerald-900">Чемпион: {champion}</p>}
          {tournament.format !== 'knockout' && standings.length > 0 && (
            <div className="space-y-2">
              {standings.map((row, index) => <div key={row.team} className="grid grid-cols-[2rem_minmax(0,1fr)_auto_auto] items-center gap-2 rounded-lg bg-slate-50 px-3 py-2.5 text-sm">
                <strong className={index === 0 ? 'text-emerald-700' : 'text-slate-500'}>{index + 1}</strong>
                <span className="truncate font-bold text-slate-900">{row.team}</span>
                <span className="text-xs text-slate-500">{row.wins}-{row.draws}-{row.losses}</span>
                <strong className="text-slate-900">{row.points} очк.</strong>
              </div>)}
            </div>
          )}
          {tournament.playoff_bracket?.map((round) => <div key={round.name} className="mt-4">
            <h4 className="mb-2 text-sm font-bold uppercase text-slate-500">{round.name}</h4>
            <div className="space-y-2">{round.matches.map((match) => <div key={match.id} className="flex items-center justify-between gap-2 rounded-lg bg-slate-50 px-3 py-3 text-sm">
              <span className="min-w-0 truncate font-semibold">{match.team_a || 'Ожидается'} <span className="text-slate-400">—</span> {match.team_b || 'Ожидается'}</span>
              <strong className="shrink-0">{match.bye ? 'проход' : match.score_a ?? '·'}{match.bye ? '' : ` : ${match.score_b ?? '·'}`}</strong>
            </div>)}</div>
          </div>)}
        </div>
      )}

      {tournament.matches?.length > 0 && <div className="surface p-4 sm:p-5"><h3 className="mb-3 text-base font-extrabold text-slate-950">Матчи</h3><div className="space-y-2">{tournament.matches.map((match) => <div key={match.id} className="flex items-center justify-between gap-2 rounded-lg bg-slate-50 px-3 py-3 text-sm"><span className="min-w-0 truncate font-semibold">{match.team_a || 'Команда'} <span className="text-slate-400">—</span> {match.team_b || 'Команда'}</span><strong className="shrink-0">{match.score_a ?? '·'} : {match.score_b ?? '·'}</strong></div>)}</div></div>}
    </article>
  )
}

function BookingSheet({ game, slots, guestName, friend, friendMessage, isLookingUpFriend, receipt, isSignedIn, isOwnGame, needsReceipt, availableSlots, canBook, isAlreadyBooked, isBooking, canRateGame, currentRaterNickname, gameRatings, selectedGameWinners, isLoadingGameRatings, gameRatingsError, gameActionError, isUpdatingGameStatus, savingRatingNickname, isSavingGameWinners, ratingScores, isEditingGame, editForm, editError, isSavingGame, onClose, onStartMatch, onFinishMatch, onRatingScoreChange, onRateParticipant, onReviewBooking, onToggleGameWinner, onSaveGameWinners, onStartEdit, onCancelEdit, onEditFormChange, onSubmitEdit, onSlotsChange, onGuestChange, onReceiptChange, onSubmit }: {
  game: Game
  slots: 1 | 2
  guestName: string
  friend: MatchFriend | null
  friendMessage: string | null
  isLookingUpFriend: boolean
  receipt: File | null
  isSignedIn: boolean
  isOwnGame: boolean
  needsReceipt: boolean
  availableSlots: number
  canBook: boolean
  isAlreadyBooked: boolean
  isBooking: boolean
  canRateGame: boolean
  currentRaterNickname: string
  gameRatings: GameRating[]
  selectedGameWinners: Set<string>
  isLoadingGameRatings: boolean
  gameRatingsError: string | null
  gameActionError: string | null
  isUpdatingGameStatus: boolean
  savingRatingNickname: string | null
  isSavingGameWinners: boolean
  ratingScores: Record<string, number>
  isEditingGame: boolean
  editForm: GameEditForm
  editError: string | null
  isSavingGame: boolean
  onClose: () => void
  onStartMatch: () => void
  onFinishMatch: () => void
  onRatingScoreChange: (nickname: string, score: number) => void
  onRateParticipant: (nickname: string, score: number) => void
  onReviewBooking: (bookingId: string, approve: boolean) => void
  onToggleGameWinner: (nickname: string) => void
  onSaveGameWinners: () => void
  onStartEdit: () => void
  onCancelEdit: () => void
  onEditFormChange: (key: keyof GameEditForm, value: string) => void
  onSubmitEdit: (event: FormEvent<HTMLFormElement>) => void
  onSlotsChange: (value: 1 | 2) => void
  onGuestChange: (value: string) => void
  onReceiptChange: (value: File | null) => void
  onSubmit: (event: FormEvent<HTMLFormElement>) => void
}) {
  const shortId = /^[a-z]{2}\d{4}$/i.test(guestName.trim())
  const editRequiredMissing = [editForm.title, editForm.venueName, editForm.venueAddress, editForm.venueCity].some((value) => !value.trim())
  const rateableParticipants = game.participants.filter((participant) =>
    participant.status === 'confirmed' && participant.nickname && participant.nickname !== currentRaterNickname)
  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center bg-slate-950/45 p-0 backdrop-blur-[2px] sm:items-center sm:p-4" onMouseDown={(event) => { if (event.target === event.currentTarget) onClose() }}>
      <section role="dialog" aria-modal="true" aria-labelledby="booking-title" className="max-h-[92dvh] w-full max-w-xl overflow-y-auto rounded-t-xl bg-white p-5 pb-[calc(20px+env(safe-area-inset-bottom))] shadow-2xl sm:rounded-xl sm:p-6">
        <div className="mb-5 flex items-start justify-between gap-4"><div><p className="text-xs font-bold uppercase tracking-[0.12em] text-emerald-700">{isEditingGame ? 'Настройки матча' : 'Запись на матч'}</p><h2 id="booking-title" className="mt-1 text-2xl font-extrabold text-slate-950">{isEditingGame ? 'Редактировать игру' : game.title}</h2>{!isEditingGame && <p className="mt-1 text-sm text-slate-500">{formatDate(game.match_start_at)} · {formatTime(game.match_start_at)} · {game.location}</p>}</div><button type="button" onClick={onClose} aria-label="Закрыть" className="grid size-10 shrink-0 place-items-center rounded-lg bg-slate-100 text-slate-700"><X size={19} /></button></div>

        {!isEditingGame && <div className="mb-4 space-y-2">
          {game.status !== 'open' && <p className="rounded-lg bg-slate-100 p-3 text-sm font-bold text-slate-700">Статус игры: {gameStatusLabel(game.status)}</p>}
          {isOwnGame && (game.status === 'open' || game.status === 'closed') && <button type="button" onClick={onStartMatch} disabled={isUpdatingGameStatus || !game.participants.some((participant) => participant.status === 'confirmed')} className="h-11 w-full rounded-lg bg-emerald-700 px-4 font-extrabold text-white disabled:cursor-not-allowed disabled:opacity-50">{isUpdatingGameStatus ? 'Запускаем…' : game.participants.some((participant) => participant.status === 'confirmed') ? 'Начать игру' : 'Нет подтверждённых участников'}</button>}
          {isOwnGame && game.status === 'in_progress' && <button type="button" onClick={onFinishMatch} disabled={isUpdatingGameStatus} className="h-11 w-full rounded-lg bg-slate-900 px-4 font-extrabold text-white disabled:cursor-not-allowed disabled:opacity-50">{isUpdatingGameStatus ? 'Завершаем…' : 'Завершить игру'}</button>}
          {gameActionError && <p role="alert" className="rounded-lg bg-rose-50 p-3 text-sm font-semibold text-rose-800">{gameActionError}</p>}
        </div>}

        {isEditingGame ? <form onSubmit={onSubmitEdit} className="space-y-4">
          <Field label="Название" value={editForm.title} onChange={(value) => onEditFormChange('title', value)} maxLength={100} required />
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Дата и время начала" value={editForm.matchStartAt} onChange={(value) => onEditFormChange('matchStartAt', value)} type="datetime-local" required />
            <Field label="Дедлайн записи" value={editForm.registrationDeadline} onChange={(value) => onEditFormChange('registrationDeadline', value)} type="datetime-local" required />
          </div>
          <Field label="Площадка" value={editForm.venueName} onChange={(value) => onEditFormChange('venueName', value)} maxLength={100} required />
          <Field label="Адрес" value={editForm.venueAddress} onChange={(value) => onEditFormChange('venueAddress', value)} maxLength={160} required />
          <Field label="Город" value={editForm.venueCity} onChange={(value) => onEditFormChange('venueCity', value)} maxLength={80} required />
          <div className="grid gap-4 sm:grid-cols-3">
            <Field label="Число мест" value={editForm.maxPlayers} onChange={(value) => onEditFormChange('maxPlayers', value)} type="number" min={2} required />
            <Field label="Стоимость за место" value={editForm.pricePerSlot} onChange={(value) => onEditFormChange('pricePerSlot', value)} type="number" min={0} required />
            <label className="block space-y-1.5"><span className="text-sm font-bold text-slate-700">Валюта</span><select value={editForm.currency} onChange={(event) => onEditFormChange('currency', event.target.value)} className="h-12 w-full rounded-lg border border-slate-300 bg-white px-3.5 text-base text-slate-950"><option value="сом">сом</option><option value="₽">₽</option><option value="USD">USD</option><option value="EUR">EUR</option></select></label>
          </div>
          <Field label="Реквизиты организатора" value={editForm.adminCardNumber} onChange={(value) => onEditFormChange('adminCardNumber', value)} maxLength={128} />
          {editRequiredMissing && <p role="alert" className="text-sm font-semibold text-rose-700">Заполните название, площадку, адрес и город игры.</p>}
          {editError && <p role="alert" className="rounded-lg bg-rose-50 p-3 text-sm font-semibold text-rose-800">{editError}</p>}
          <div className="grid grid-cols-2 gap-2">
            <button type="button" onClick={onCancelEdit} className="h-12 rounded-lg border border-slate-300 bg-white px-3 font-bold text-slate-700">Отмена</button>
            <button type="submit" disabled={isSavingGame || editRequiredMissing} className="h-12 rounded-lg bg-emerald-600 px-3 font-extrabold text-white disabled:cursor-not-allowed disabled:opacity-50">{isSavingGame ? 'Сохраняем…' : 'Сохранить'}</button>
          </div>
        </form> : <form onSubmit={onSubmit} className="space-y-5">
          {isOwnGame && <button type="button" onClick={onStartEdit} className="h-11 w-full rounded-lg border border-emerald-700 bg-emerald-50 px-4 font-bold text-emerald-900 hover:bg-emerald-100">Редактировать игру</button>}
          {game.participants.length > 0 && <section className="rounded-lg bg-slate-50 p-3"><h3 className="mb-2 text-sm font-extrabold text-slate-800">Участники игры</h3><div className="space-y-2">{game.participants.map((participant, index) => <div key={`${participant.booking_id || participant.nickname || participant.participant_name}-${index}`} className="flex items-center justify-between gap-3 text-sm"><span className="min-w-0 truncate text-slate-700">{participant.participant_name}{participant.nickname ? ` · @${participant.nickname}` : ''}</span><div className="flex shrink-0 items-center gap-2"><span className={`text-xs font-semibold ${participant.status === 'confirmed' ? 'text-emerald-700' : 'text-amber-700'}`}>{participant.status === 'confirmed' ? 'Подтверждена' : 'Ожидает подтверждения'}</span>{isOwnGame && participant.status === 'pending' && participant.booking_id && <><button type="button" onClick={() => onReviewBooking(participant.booking_id!, true)} className="h-8 rounded-md bg-emerald-700 px-2 text-xs font-bold text-white">Подтвердить</button><button type="button" onClick={() => onReviewBooking(participant.booking_id!, false)} className="h-8 rounded-md border border-rose-300 px-2 text-xs font-bold text-rose-700">Отклонить</button></>}</div></div>)}</div></section>}
          {canRateGame && (game.status === 'in_progress' || game.status === 'completed') && <section className="space-y-3 rounded-lg border border-slate-200 p-3">
            <h3 className="text-sm font-extrabold text-slate-900">Оценки игроков</h3>
            {gameRatingsError && <p role="alert" className="text-sm font-semibold text-rose-700">{gameRatingsError}</p>}
            {isLoadingGameRatings ? <p className="text-sm text-slate-500">Загружаем оценки…</p> : rateableParticipants.length ? rateableParticipants.map((participant) => {
              const nickname = participant.nickname!
              const savedRating = gameRatings.find((rating) =>
                rating.rater_nickname?.toLowerCase() === currentRaterNickname.toLowerCase() &&
                rating.rated_nickname?.toLowerCase() === nickname.toLowerCase())
              const score = ratingScores[nickname] ?? 10
              return <div key={nickname} className="space-y-2 rounded-md bg-slate-50 p-3">
                <div className="flex items-center justify-between gap-3"><strong className="min-w-0 truncate text-sm text-slate-800">{participant.participant_name}</strong>{savedRating ? <span className="shrink-0 text-sm font-extrabold text-emerald-800">Ваша оценка: {savedRating.score} / 10</span> : <span className="shrink-0 text-sm font-bold text-slate-700">{score} / 10</span>}</div>
                {!savedRating && <>
                  <input type="range" min={1} max={10} step={1} value={score} aria-label={`Оценка игрока ${participant.participant_name}`} onChange={(event) => onRatingScoreChange(nickname, Number(event.target.value))} disabled={savingRatingNickname !== null} className="w-full accent-emerald-700" />
                  <button type="button" onClick={() => onRateParticipant(nickname, score)} disabled={savingRatingNickname !== null} className="h-10 w-full rounded-lg bg-emerald-700 px-3 text-sm font-bold text-white disabled:cursor-not-allowed disabled:opacity-50">{savingRatingNickname === nickname ? 'Сохраняем оценку…' : 'Выставить оценку'}</button>
                </>}
              </div>
            }) : <p className="text-sm text-slate-500">Нет подтверждённых игроков для оценки.</p>}
          </section>}
          {isOwnGame && game.status === 'completed' && <section className="space-y-3 rounded-lg border border-slate-200 p-3">
            <h3 className="text-sm font-extrabold text-slate-900">Победители игры</h3>
            {game.participants.filter((participant) => participant.status === 'confirmed' && participant.nickname).length ? game.participants
              .filter((participant) => participant.status === 'confirmed' && participant.nickname)
              .filter((participant, index, items) => items.findIndex((item) => item.nickname === participant.nickname) === index)
              .map((participant) => {
                const nickname = participant.nickname!
                return <label key={nickname} className="flex items-center gap-2 rounded-md bg-slate-50 p-3 text-sm font-bold text-slate-800">
                  <input type="checkbox" checked={selectedGameWinners.has(nickname)} onChange={() => onToggleGameWinner(nickname)} disabled={isSavingGameWinners} className="size-4 accent-emerald-700" />
                  {participant.participant_name} · @{nickname}
                </label>
              }) : <p className="text-sm text-slate-500">Нет подтверждённых участников для выбора победителей.</p>}
            <button type="button" onClick={onSaveGameWinners} disabled={isSavingGameWinners} className="h-10 w-full rounded-lg bg-slate-900 px-3 text-sm font-bold text-white disabled:cursor-not-allowed disabled:opacity-50">{isSavingGameWinners ? 'Сохраняем победителей…' : 'Сохранить победителей'}</button>
          </section>}
          <fieldset><legend className="mb-2 text-sm font-extrabold text-slate-800">Формат участия</legend><div className="grid grid-cols-2 gap-2">
            <SlotChoice selected={slots === 1} title="Только я" detail={formatMoney(game.price_per_slot, game.currency)} onClick={() => onSlotsChange(1)} />
            <SlotChoice selected={slots === 2} title="Я + Друг" detail={formatMoney(game.price_per_slot * 2, game.currency)} onClick={() => onSlotsChange(2)} />
          </div></fieldset>

          {slots === 2 && <div className="space-y-2"><label htmlFor="guest-name" className="text-sm font-extrabold text-slate-800">Имя друга или короткий ID</label><input id="guest-name" value={guestName} onChange={(event) => onGuestChange(event.target.value)} maxLength={64} className="h-12 w-full rounded-lg border border-slate-300 px-3.5 text-base" placeholder="Например: Алексей или SM1234" />
            {isLookingUpFriend && <p className="text-sm text-slate-500">Ищем игрока по ID…</p>}
            {friend && <p className="flex items-center gap-2 text-sm font-semibold text-emerald-800"><Check size={16} />{friend.name} · {friend.public_id}</p>}
            {!friend && friendMessage && <p className={`text-sm ${shortId ? 'text-rose-700' : 'text-slate-500'}`}>{friendMessage}</p>}
            {!shortId && guestName.trim() && <p className="text-sm text-slate-500">Текстовое имя будет добавлено как гость без профиля.</p>}
          </div>}

          <div className="rounded-lg bg-slate-50 p-3.5 text-sm">
            <div className="flex items-center justify-between gap-3"><span className="text-slate-600">Свободно мест</span><strong className={availableSlots < slots ? 'text-rose-700' : 'text-slate-950'}>{availableSlots}</strong></div>
            <div className="mt-2 flex items-center justify-between gap-3"><span className="text-slate-600">Итого</span><strong className="text-base text-slate-950">{formatMoney(game.price_per_slot * slots, game.currency)}</strong></div>
          </div>

          {isOwnGame ? <p className="rounded-lg bg-emerald-50 p-3 text-sm font-semibold text-emerald-900">Вы организатор этой игры, оплата не требуется.</p> : needsReceipt && <div className="space-y-2"><p className="text-sm font-bold text-slate-800">Оплата организатору</p><p className="rounded-lg border border-slate-200 bg-white p-3 font-mono text-sm text-slate-800">{game.admin_card_number || 'Реквизиты не указаны'}</p><label className="flex cursor-pointer items-center justify-center gap-2 rounded-lg border border-dashed border-slate-300 bg-slate-50 px-4 py-3 text-sm font-bold text-slate-700 hover:border-emerald-500"><FileUp size={18} />{receipt ? receipt.name : 'Прикрепить чек'}<input type="file" accept="image/jpeg,image/png,image/webp" className="sr-only" onChange={(event) => onReceiptChange(event.target.files?.[0] || null)} /></label><p className="text-xs text-slate-500">JPG, PNG или WebP, до 8 МБ.</p>{!receipt && <p role="alert" className="text-sm font-semibold text-rose-700">Прикрепите чек, чтобы отправить заявку владельцу на подтверждение оплаты.</p>}</div>}

          {!isSignedIn && <p className="rounded-lg bg-amber-50 p-3 text-sm text-amber-900">Перед записью войдите в профиль.</p>}
          <button type="submit" disabled={!canBook} className="h-12 w-full rounded-lg bg-emerald-600 px-4 font-extrabold text-white transition hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-45">{isBooking ? 'Записываем…' : isAlreadyBooked ? 'Вы уже записаны' : isOwnGame || !needsReceipt ? 'Записаться' : 'Оплатил, записаться'}</button>
        </form>}
      </section>
    </div>
  )
}

function SlotChoice({ selected, title, detail, onClick }: { selected: boolean; title: string; detail: string; onClick: () => void }) {
  return <button type="button" aria-pressed={selected} onClick={onClick} className={`min-h-[72px] rounded-lg border px-3 py-3 text-left transition ${selected ? 'border-emerald-600 bg-emerald-600 text-white' : 'border-slate-200 bg-white text-slate-800 hover:border-emerald-300'}`}><span className="block text-sm font-extrabold">{title}</span><span className={`mt-1 block text-xs ${selected ? 'text-emerald-50' : 'text-slate-500'}`}>{detail}</span></button>
}

export default App
