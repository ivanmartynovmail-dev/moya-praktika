package ru.moyapraktika.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Public client settings only. The publishable key is designed for client apps.
 * Never place a service_role or secret key here.
 */
object SupabaseConfig {
    const val PROJECT_URL = "https://frmgkchcqywywrexnhmo.supabase.co"
    const val PUBLISHABLE_KEY = "sb_publishable_j_pzArHcT3l1bKcQCGzmVg_McHEZaac"

    suspend fun checkConnection(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL("$PROJECT_URL/rest/v1/profiles?select=id&limit=1").openConnection() as HttpURLConnection)
            try {
                connection.requestMethod = "GET"
                connection.connectTimeout = 10000
                connection.readTimeout = 10000
                connection.setRequestProperty("apikey", PUBLISHABLE_KEY)
                connection.setRequestProperty("Authorization", "Bearer $PUBLISHABLE_KEY")
                connection.setRequestProperty("Accept", "application/json")
                val code = connection.responseCode
                if (code !in 200..299) {
                    val message = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    error("Supabase HTTP $code: $message")
                }
            } finally {
                connection.disconnect()
            }
        }
    }
}
