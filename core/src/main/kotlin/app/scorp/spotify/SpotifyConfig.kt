package app.scorp.spotify

/**
 * Public-client configuration.
 *
 * Scorp is a desktop app, so it uses PKCE with no client secret. The client id
 * is not a secret: it identifies the app, and the user owns the account. It is
 * stored in settings, never compiled in.
 */
data class SpotifyConfig(
    val clientId: String,
    val redirectPort: Int = 43821,
) {
    val redirectUri: String get() = "http://127.0.0.1:$redirectPort/callback"

    val scopes: List<String> = listOf(
        "playlist-read-private",
        "playlist-read-collaborative",
    )

    fun isValid(): Boolean = clientId.isNotBlank() && clientId.length in 16..64
}
