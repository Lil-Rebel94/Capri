package dev.capri.companion

import android.content.Context

/**
 * Shared gateway settings used by the UI and the persistent runtime.
 * The bearer token is only retained when the owner explicitly enables
 * encrypted storage; session-only credentials are never copied here.
 */
internal object CapriGatewayCredentials {
    const val PREFS = "capri_gateway_settings"
    const val KEY_URL = "gateway_url"
    const val KEY_REMEMBER = "remember_gateway_token"
    const val KEY_ENCRYPTED_TOKEN = "encrypted_gateway_token"

    data class Saved(val endpoint: String, val token: String)

    fun readSaved(context: Context): Saved? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val endpoint = prefs.getString(KEY_URL, null)?.trim().orEmpty()
        if (endpoint.isBlank()) return null
        val parsed = runCatching { java.net.URI(endpoint) }.getOrNull() ?: return null
        if (!parsed.scheme.equals("https", ignoreCase = true) || parsed.host.isNullOrBlank()) return null
        if (!prefs.getBoolean(KEY_REMEMBER, false)) return null
        val encrypted = prefs.getString(KEY_ENCRYPTED_TOKEN, null)?.takeIf { it.isNotBlank() } ?: return null
        val token = runCatching { CapriChatCipher.decrypt(encrypted, "gateway") }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: return null
        return Saved(endpoint, token)
    }
}
