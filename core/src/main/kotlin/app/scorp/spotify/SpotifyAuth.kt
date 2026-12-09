package app.scorp.spotify

import app.scorp.security.RateLimiter
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant

@Serializable
data class SpotifyTokens(
    @SerialName("access_token") val accessToken: String,
    @SerialName("token_type") val tokenType: String = "Bearer",
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresInSeconds: Long = 3600,
    val scopes: String? = null,
) {
    fun expiresAt(): Instant = Instant.now().plusSeconds(expiresInSeconds)
    fun isExpired(): Boolean = Instant.now().isAfter(expiresAt().minusSeconds(60))
}

class SpotifyAuthException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Authorization Code flow with PKCE and a loopback redirect.
 *
 * The browser is opened by the user's default handler; the callback lands on a
 * listener bound to 127.0.0.1 only, accepts a single request, verifies the
 * state parameter, and shuts down. Nothing is exposed to the network.
 */
class SpotifyAuth(
    private val config: SpotifyConfig,
    private val http: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .followRedirects(HttpClient.Redirect.NEVER)
        .build(),
    private val limiter: RateLimiter = RateLimiter(capacity = 5, refillPerSecond = 5.0 / 60.0),
) {

    private val json = Json { ignoreUnknownKeys = true }

    data class AuthRequest(val url: String, val verifier: String, val state: String)

    fun buildRequest(): AuthRequest {
        if (!config.isValid()) throw SpotifyAuthException("Add a Spotify client id in Settings first.")
        if (!limiter.tryAcquire()) {
            val wait = limiter.nextAvailableInMs() / 1000
            throw SpotifyAuthException("Too many attempts. Try again in ${wait}s.")
        }

        val pkce = Pkce.generate()
        val state = Pkce.state()
        val query = listOf(
            "client_id" to config.clientId,
            "response_type" to "code",
            "redirect_uri" to config.redirectUri,
            "code_challenge_method" to "S256",
            "code_challenge" to pkce.challenge,
            "state" to state,
            "scope" to config.scopes.joinToString(" "),
        ).joinToString("&") { (key, value) -> "$key=${URLEncoder.encode(value, Charsets.UTF_8)}" }

        return AuthRequest(
            url = "https://accounts.spotify.com/authorize?$query",
            verifier = pkce.verifier,
            state = state,
        )
    }

    /** Waits for the browser to come back. Returns the authorization code. */
    suspend fun awaitCallback(request: AuthRequest, timeout: Duration = Duration.ofMinutes(3)): String =
        withContext(Dispatchers.IO) {
            val result = CompletableDeferred<Result<String>>()
            val server = try {
                HttpServer.create(InetSocketAddress("127.0.0.1", config.redirectPort), 0)
            } catch (e: Exception) {
                throw SpotifyAuthException(
                    "Port ${config.redirectPort} is busy. Close the other app or change the port.",
                    e,
                )
            }

            server.createContext("/callback") { exchange -> handleCallback(exchange, request.state, result) }
            server.executor = null
            server.start()

            try {
                val outcome = withTimeoutOrNull(timeout.toMillis()) { result.await() }
                    ?: throw SpotifyAuthException("Sign-in timed out. Start it again from Import.")
                outcome.getOrThrow()
            } finally {
                server.stop(0)
            }
        }

    private fun handleCallback(
        exchange: HttpExchange,
        expectedState: String,
        result: CompletableDeferred<Result<String>>,
    ) {
        try {
            val params = parseQuery(exchange.requestURI.rawQuery)
            val error = params["error"]
            val state = params["state"]
            val code = params["code"]

            val body = when {
                error != null -> "Spotify returned an error. Close this tab and try again in Scorp."
                state != expectedState -> "This sign-in response did not match the request."
                code.isNullOrBlank() -> "No authorization code was returned."
                else -> "Scorp is connected. You can close this tab."
            }
            val ok = error == null && state == expectedState && !code.isNullOrBlank()

            val bytes = MINIMAL_HTML.replace("%BODY%", body).toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
            exchange.responseHeaders.add("Cache-Control", "no-store")
            exchange.responseHeaders.add("X-Content-Type-Options", "nosniff")
            exchange.responseHeaders.add("Referrer-Policy", "no-referrer")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }

            if (ok) {
                result.complete(Result.success(code!!))
            } else {
                result.complete(Result.failure(SpotifyAuthException(body)))
            }
        } catch (e: Exception) {
            result.complete(Result.failure(SpotifyAuthException("The sign-in callback failed.", e)))
        } finally {
            exchange.close()
        }
    }

    suspend fun exchangeCode(code: String, verifier: String): SpotifyTokens =
        tokenRequest(
            mapOf(
                "grant_type" to "authorization_code",
                "code" to code,
                "redirect_uri" to config.redirectUri,
                "client_id" to config.clientId,
                "code_verifier" to verifier,
            ),
        )

    suspend fun refresh(tokens: SpotifyTokens): SpotifyTokens {
        val refreshToken = tokens.refreshToken
            ?: throw SpotifyAuthException("The saved session cannot be refreshed. Connect again.")
        val refreshed = tokenRequest(
            mapOf(
                "grant_type" to "refresh_token",
                "refresh_token" to refreshToken,
                "client_id" to config.clientId,
            ),
        )
        return refreshed.copy(refreshToken = refreshed.refreshToken ?: refreshToken)
    }

    private suspend fun tokenRequest(form: Map<String, String>): SpotifyTokens {
        val body = form.entries.joinToString("&") { (k, v) ->
            "$k=${URLEncoder.encode(v, Charsets.UTF_8)}"
        }
        val request = HttpRequest.newBuilder(URI.create("https://accounts.spotify.com/api/token"))
            .timeout(Duration.ofSeconds(30))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("Accept", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build()

        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() !in 200..299) {
            throw SpotifyAuthException("Spotify rejected the token request (${response.statusCode()}).")
        }
        return runCatching { json.decodeFromString<SpotifyTokens>(response.body()) }
            .getOrElse { throw SpotifyAuthException("Spotify returned an unreadable token response.", it) }
    }

    private fun parseQuery(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split('&').mapNotNull { pair ->
            val index = pair.indexOf('=')
            if (index <= 0) return@mapNotNull null
            val key = java.net.URLDecoder.decode(pair.substring(0, index), Charsets.UTF_8)
            val value = java.net.URLDecoder.decode(pair.substring(index + 1), Charsets.UTF_8)
            key to value
        }.toMap()
    }

    companion object {
        private const val MINIMAL_HTML = """
<!doctype html>
<html lang="en"><head><meta charset="utf-8"><title>Scorp</title>
<style>body{background:#111113;color:#e8e4dc;font:16px/1.6 system-ui;display:grid;place-items:center;height:100vh;margin:0}main{max-width:32ch;text-align:center}</style>
</head><body><main><p>%BODY%</p></main></body></html>
"""
    }
}
