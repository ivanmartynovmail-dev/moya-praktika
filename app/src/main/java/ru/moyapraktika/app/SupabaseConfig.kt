package ru.moyapraktika.app

/**
 * Public Supabase client settings.
 * Never place a service_role or secret key in the Android app.
 */
object SupabaseConfig {
    const val PROJECT_URL = "https://frmgkchcqywywrexnhmo.supabase.co"
    const val PUBLISHABLE_KEY = "sb_publishable_j_pzArHcT3l1bKcQCGzmVg_McHEZaac"

    suspend fun checkConnection(): Result<Unit> = MPSupabase.checkConnection()
}
