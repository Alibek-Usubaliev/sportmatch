import { createClient, type SupabaseClient } from '@supabase/supabase-js'

const supabaseUrl = import.meta.env.VITE_SUPABASE_URL?.trim()
const supabaseAnonKey = import.meta.env.VITE_SUPABASE_ANON_KEY?.trim()

export const hasSupabaseConfig = Boolean(
  supabaseUrl && supabaseAnonKey && !supabaseUrl.includes('YOUR_PROJECT') && !supabaseAnonKey.includes('YOUR_'),
)

const client = createClient(
  supabaseUrl || 'https://placeholder.supabase.co',
  supabaseAnonKey || 'placeholder-anon-key',
  {
    auth: {
      autoRefreshToken: true,
      detectSessionInUrl: true,
      persistSession: true,
    },
  },
)

export function getSupabase(): SupabaseClient {
  if (!hasSupabaseConfig) {
    throw new Error('Скопируйте .env.example в .env.local и укажите URL и anon key проекта Supabase.')
  }
  return client
}
