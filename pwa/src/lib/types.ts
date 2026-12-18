export type Profile = {
  id: string
  name: string | null
  nickname: string | null
  public_id: string | null
  is_owner: boolean
  age: number | null
  phone: string | null
  player_position: string | null
  rating: number
  matches_played: number
  wins: number
}

export type Booking = {
  id: string
  game_id: string
  user_id: string
  user_name: string | null
  guest_name: string | null
  slots_count: number
  payment_status: 'pending' | 'confirmed' | 'rejected'
  amount: number
  currency: string | null
  receipt_url: string | null
}

export type Game = {
  id: string
  admin_id: string
  admin_name: string
  sport: 'mini_football' | 'basketball' | 'volleyball'
  title: string
  location: string
  match_start_at: string
  registration_deadline: string
  max_players: number
  total_cost: number
  price_per_slot: number
  admin_card_number: string
  currency: string
  status: string
  venue_name: string | null
  venue_address: string | null
  venue_city: string | null
  participants: GameParticipant[]
}

export type GameParticipant = {
  booking_id: string | null
  user_id: string | null
  game_id: string
  participant_name: string
  nickname: string | null
  status: Booking['payment_status']
  receipt_url: string | null
}

export type ProfileUpdate = {
  name: string
  nickname: string
  age: number | null
  phone: string | null
  player_position: string | null
}

export type MatchFriend = {
  user_id: string
  name: string
  public_id: string
}

export type CreateGameInput = {
  sport: Game['sport']
  title: string
  matchStartAt: string
  registrationDeadline: string
  venueName: string
  venueAddress: string
  venueCity: string
  maxPlayers: number
  pricePerSlot: number
  totalCost: number
  currency: string
  adminCardNumber: string
}

export type UpdateGameInput = Omit<CreateGameInput, 'sport'>

export type GameCreationSettings = {
  fee: number
  currency: string
  cardNumber: string
}

export type TournamentSlot = {
  number: number
  team_name?: string | null
  registration_id?: string | null
  reserved?: boolean
  pending_team?: string | null
}

export type TournamentRegistration = {
  id: string
  tournament_id: string
  user_id: string
  team_name: string
  squad_players: string[]
  slot_number: number | null
  fee_paid: number
  currency: string
  receipt_url: string | null
  status: string
}

export type Tournament = {
  id: string
  title: string
  sport_type: 'football' | 'basketball' | 'volleyball'
  format: 'league' | 'knockout' | 'groups_knockout'
  status: 'draft' | 'active' | 'completed'
  courts_count: number
  match_duration_min: number
  start_date: string | null
  registration_deadline: string | null
  teams_count: number | null
  created_by: string | null
  venue: string
  team_slots: TournamentSlot[] | null
  entry_fee: number
  currency: string
  matches: Array<{
    id: string
    round: string
    team_a: string | null
    team_b: string | null
    score_a: number | null
    score_b: number | null
    bye?: boolean
  }>
  playoff_bracket: Array<{
    name: string
    matches: Array<{
      id: string
      round: string
      team_a: string | null
      team_b: string | null
      score_a: number | null
      score_b: number | null
      bye?: boolean
    }>
  }> | null
}

export type LeaderboardEntry = {
  id: string
  name: string
  rating: number
  matches_played: number
  wins: number
  short_id: string | null
}

export type PlayerRating = {
  id: string
  game_id: string
  score: number
  created_at: string | null
}

export type GameRating = {
  id: string
  game_id: string
  rater_nickname: string | null
  rated_nickname: string | null
  score: number
  created_at: string | null
}

export type MyBooking = Pick<Booking, 'id' | 'game_id' | 'slots_count' | 'payment_status' | 'amount' | 'currency'> & {
  games: Game | null
}
