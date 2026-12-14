package com.example.data.remote

import android.util.Base64
import com.example.data.model.HomeAtaControlUpdate
import com.example.data.model.HomeUserContextDto
import com.example.data.model.OAuthTokenResponse
import com.example.data.model.ParResponse
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

class MelCloudHomeAuthException(message: String) : Exception(message)

class MelCloudHomeUnauthorizedException(message: String = "Session expired") : Exception(message)

class MelCloudHomeApiException(message: String) : Exception(message)

interface MelCloudHomeService {
  suspend fun login(email: String, password: String): HomeTokenBundle
  suspend fun refreshToken(refreshToken: String): HomeTokenBundle
  suspend fun getContext(accessToken: String): HomeUserContextDto
  suspend fun updateAtaUnit(accessToken: String, unitId: String, update: HomeAtaControlUpdate)
}

data class HomeTokenBundle(
  val accessToken: String,
  val refreshToken: String?,
  val expiresAtEpochSec: Long,
)

private class InMemoryCookieJar : CookieJar {
  private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

  override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
    if (cookies.isEmpty()) return
    val now = System.currentTimeMillis()
    val host = url.host
    val existing = store.getOrPut(host) { mutableListOf() }
    synchronized(existing) {
      cookies.forEach { incoming ->
        existing.removeAll { it.name == incoming.name && it.path == incoming.path }
        if (incoming.expiresAt > now) {
          existing.add(incoming)
        }
      }
    }
  }

  override fun loadForRequest(url: HttpUrl): List<Cookie> {
    val now = System.currentTimeMillis()
    val matching = mutableListOf<Cookie>()
    store.forEach { (_, list) ->
      synchronized(list) {
        list.removeAll { it.expiresAt <= now }
        list.filterTo(matching) { it.matches(url) }
      }
    }
    return matching
  }

  fun clear() {
    store.clear()
  }
}

class OkHttpMelCloudHomeService : MelCloudHomeService {

  private val moshi: Moshi = Moshi.Builder()
    .addLast(KotlinJsonAdapterFactory())
    .build()

  private val parAdapter = moshi.adapter(ParResponse::class.java)
  private val tokenAdapter = moshi.adapter(OAuthTokenResponse::class.java)
  private val contextAdapter = moshi.adapter(HomeUserContextDto::class.java)

  private val cookieJar = InMemoryCookieJar()

  private val authHttpClient: OkHttpClient = OkHttpClient.Builder()
    .cookieJar(cookieJar)
    .followRedirects(false)
    .followSslRedirects(false)
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .writeTimeout(20, TimeUnit.SECONDS)
    .build()

  private val bffHttpClient: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .writeTimeout(20, TimeUnit.SECONDS)
    .build()

  override suspend fun login(email: String, password: String): HomeTokenBundle =
    withContext(Dispatchers.IO) {
      cookieJar.clear()

      val (codeVerifier, codeChallenge) = generatePkcePair()
      val state = randomUrlSafeToken(16)

      // Step 1: Pushed Authorization Request (PAR)
      val parBody = FormBody.Builder()
        .add("response_type", "code")
        .add("state", state)
        .add("code_challenge", codeChallenge)
        .add("code_challenge_method", "S256")
        .add("client_id", OAUTH_CLIENT_ID)
        .add("scope", OAUTH_SCOPES)
        .add("redirect_uri", OAUTH_REDIRECT_URI)
        .build()

      val parRequest = Request.Builder()
        .url("$AUTH_BASE_URL/connect/par")
        .header("User-Agent", MOBILE_USER_AGENT)
        .post(parBody)
        .build()

      val requestUri = authHttpClient.newCall(parRequest).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (resp.code >= 500) {
          throw MelCloudHomeApiException("MELCloud Home auth server unavailable (${resp.code}).")
        }
        if (resp.code != 201 && resp.code != 200) {
          throw MelCloudHomeAuthException("Unable to initiate login (HTTP ${resp.code}).")
        }
        parAdapter.fromJson(raw)?.requestUri
          ?: throw MelCloudHomeAuthException("Missing authorization request URI.")
      }

      // Step 2: Authorize — follow redirects to Cognito login page or direct callback
      val encodedRequestUri = URLEncoder.encode(requestUri, Charsets.UTF_8.name())
      val authorizeUrl =
        "$AUTH_BASE_URL/connect/authorize?client_id=$OAUTH_CLIENT_ID&request_uri=$encodedRequestUri"

      val step2 = followHttpRedirects(
        Request.Builder()
          .url(authorizeUrl)
          .header("User-Agent", MOBILE_USER_AGENT)
          .get()
          .build()
      )

      var authCode: String? = extractCodeFromUrlOrBody(step2.finalUrl, step2.body)
      var callbackQuery = extractCallbackQuery(step2.body)

      if (authCode == null && callbackQuery == null) {
        val parsedHost = step2.finalUrl.toHttpUrlOrNull()?.host.orEmpty()
        if (!parsedHost.endsWith(COGNITO_DOMAIN_SUFFIX) || !step2.finalUrl.contains("/login")) {
          throw MelCloudHomeAuthException("Unexpected MELCloud Home login redirect.")
        }

        val csrfToken = extractCsrfToken(step2.body)
          ?: throw MelCloudHomeAuthException("Could not initialize MELCloud Home login form.")

        val formActionUrl = resolveFormAction(step2.finalUrl, step2.body)
        val cognitoOrigin = "https://$parsedHost"

        // Step 3: Submit credentials to Cognito
        val loginForm = FormBody.Builder()
          .add("_csrf", csrfToken)
          .add("username", email)
          .add("password", password)
          .add("cognitoAsfData", "")
          .build()

        val step3 = followHttpRedirects(
          Request.Builder()
            .url(formActionUrl)
            .header("User-Agent", COGNITO_WEB_USER_AGENT)
            .header("Origin", cognitoOrigin)
            .header("Referer", step2.finalUrl)
            .post(loginForm)
            .build()
        )

        val step3Host = step3.finalUrl.toHttpUrlOrNull()?.host.orEmpty()
        if (step3Host.endsWith(COGNITO_DOMAIN_SUFFIX)) {
          val errorMsg = extractCognitoError(step3.body)
            ?: "Invalid MELCloud Home email or password."
          throw MelCloudHomeAuthException(errorMsg)
        }

        authCode = extractCodeFromUrlOrBody(step3.finalUrl, step3.body)
        if (authCode == null) {
          callbackQuery = extractCallbackQuery(step3.body)
        }
      }

      if (authCode == null && callbackQuery != null) {
        // Step 4/5: Follow IdentityServer callback to capture melcloudhome://?code=...
        val cleanQs = callbackQuery.replace("&amp;", "&")
        val callbackUrl = "$AUTH_BASE_URL/connect/authorize/callback?$cleanQs"
        val cbResult = followHttpRedirects(
          Request.Builder()
            .url(callbackUrl)
            .header("User-Agent", MOBILE_USER_AGENT)
            .get()
            .build()
        )
        authCode = extractCodeFromUrlOrBody(cbResult.finalUrl, cbResult.body)
      }

      val finalCode = authCode
        ?: throw MelCloudHomeAuthException("Failed to complete MELCloud Home authorization.")

      // Step 6: Exchange code for OAuth Bearer tokens
      exchangeCodeForTokens(finalCode, codeVerifier)
    }

  private fun exchangeCodeForTokens(authCode: String, codeVerifier: String): HomeTokenBundle {
    val body = FormBody.Builder()
      .add("grant_type", "authorization_code")
      .add("code", authCode)
      .add("redirect_uri", OAUTH_REDIRECT_URI)
      .add("code_verifier", codeVerifier)
      .add("client_id", OAUTH_CLIENT_ID)
      .build()

    val req = Request.Builder()
      .url("$AUTH_BASE_URL/connect/token")
      .header("User-Agent", MOBILE_USER_AGENT)
      .post(body)
      .build()

    return authHttpClient.newCall(req).execute().use { resp ->
      val raw = resp.body?.string().orEmpty()
      if (resp.code >= 500) {
        throw MelCloudHomeApiException("MELCloud Home token service unavailable (${resp.code}).")
      }
      if (resp.code != 200) {
        throw MelCloudHomeAuthException("Token exchange failed (HTTP ${resp.code}).")
      }
      val parsed = tokenAdapter.fromJson(raw)
        ?: throw MelCloudHomeAuthException("Invalid token response from MELCloud Home.")
      val access = parsed.accessToken?.takeIf { it.isNotBlank() }
        ?: throw MelCloudHomeAuthException("Missing access token in response.")
      val expiresAt = (System.currentTimeMillis() / 1000L) + (parsed.expiresIn ?: 3600L)
      HomeTokenBundle(
        accessToken = access,
        refreshToken = parsed.refreshToken,
        expiresAtEpochSec = expiresAt,
      )
    }
  }

  override suspend fun refreshToken(refreshToken: String): HomeTokenBundle =
    withContext(Dispatchers.IO) {
      val body = FormBody.Builder()
        .add("grant_type", "refresh_token")
        .add("refresh_token", refreshToken)
        .add("client_id", OAUTH_CLIENT_ID)
        .build()

      val req = Request.Builder()
        .url("$AUTH_BASE_URL/connect/token")
        .header("User-Agent", MOBILE_USER_AGENT)
        .post(body)
        .build()

      authHttpClient.newCall(req).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (resp.code == 400 || resp.code == 401 || resp.code == 403) {
          throw MelCloudHomeUnauthorizedException("Your MELCloud Home session expired.")
        }
        if (resp.code != 200) {
          throw MelCloudHomeApiException("Token refresh failed (HTTP ${resp.code}).")
        }
        val parsed = tokenAdapter.fromJson(raw)
          ?: throw MelCloudHomeAuthException("Invalid refresh response.")
        val access = parsed.accessToken?.takeIf { it.isNotBlank() }
          ?: throw MelCloudHomeAuthException("Missing refreshed access token.")
        val expiresAt = (System.currentTimeMillis() / 1000L) + (parsed.expiresIn ?: 3600L)
        HomeTokenBundle(
          accessToken = access,
          refreshToken = parsed.refreshToken ?: refreshToken,
          expiresAtEpochSec = expiresAt,
        )
      }
    }

  override suspend fun getContext(accessToken: String): HomeUserContextDto =
    withContext(Dispatchers.IO) {
      val req = Request.Builder()
        .url("$BFF_BASE_URL/context")
        .header("Authorization", "Bearer $accessToken")
        .header("User-Agent", MOBILE_USER_AGENT)
        .header("Accept", "application/json")
        .get()
        .build()

      bffHttpClient.newCall(req).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (resp.code == 401 || resp.code == 403) {
          throw MelCloudHomeUnauthorizedException()
        }
        if (!resp.isSuccessful) {
          throw MelCloudHomeApiException("Could not load units (HTTP ${resp.code}).")
        }
        contextAdapter.fromJson(raw)
          ?: throw MelCloudHomeApiException("Empty response from MELCloud Home.")
      }
    }

  override suspend fun updateAtaUnit(
    accessToken: String,
    unitId: String,
    update: HomeAtaControlUpdate,
  ) = withContext(Dispatchers.IO) {
    // MELCloud Home requires all 8 fields present, with unchanged fields explicitly set to null.
    val payload = JSONObject().apply {
      put("power", update.power ?: JSONObject.NULL)
      put("operationMode", update.operationMode ?: JSONObject.NULL)
      put("setFanSpeed", update.setFanSpeed ?: JSONObject.NULL)
      put("vaneHorizontalDirection", update.vaneHorizontalDirection ?: JSONObject.NULL)
      put("vaneVerticalDirection", update.vaneVerticalDirection ?: JSONObject.NULL)
      put("setTemperature", update.setTemperature ?: JSONObject.NULL)
      put("temperatureIncrementOverride", JSONObject.NULL)
      put("inStandbyMode", JSONObject.NULL)
    }.toString()

    val req = Request.Builder()
      .url("$BFF_BASE_URL/monitor/ataunit/$unitId")
      .header("Authorization", "Bearer $accessToken")
      .header("User-Agent", MOBILE_USER_AGENT)
      .header("Accept", "application/json")
      .put(payload.toRequestBody(JSON_MEDIA_TYPE))
      .build()

    bffHttpClient.newCall(req).execute().use { resp ->
      if (resp.code == 401 || resp.code == 403) {
        throw MelCloudHomeUnauthorizedException()
      }
      if (!resp.isSuccessful) {
        val errBody = resp.body?.string().orEmpty()
        val msg = runCatching { JSONObject(errBody).optString("message") }
          .getOrNull()
          ?.takeIf { it.isNotBlank() }
        throw MelCloudHomeApiException(msg ?: "Failed to update unit (HTTP ${resp.code}).")
      }
    }
  }

  private data class RedirectResult(val finalUrl: String, val body: String)

  private fun followHttpRedirects(initialRequest: Request): RedirectResult {
    var currentRequest = initialRequest
    repeat(12) {
      authHttpClient.newCall(currentRequest).execute().use { resp ->
        if (resp.code >= 500) {
          throw MelCloudHomeApiException("MELCloud Home server error (HTTP ${resp.code}).")
        }
        val location = resp.header("Location")
        if (resp.isRedirect && !location.isNullOrBlank()) {
          if (location.startsWith(OAUTH_REDIRECT_URI, ignoreCase = true)) {
            return RedirectResult(finalUrl = location, body = "")
          }
          val resolved = resp.request.url.resolve(location)
            ?: throw MelCloudHomeAuthException("Invalid redirect target.")
          val nextBuilder = Request.Builder()
            .url(resolved)
            .header("User-Agent", currentRequest.header("User-Agent") ?: MOBILE_USER_AGENT)
          currentRequest = if (resp.code == 307 || resp.code == 308) {
            nextBuilder.method(currentRequest.method, currentRequest.body).build()
          } else {
            nextBuilder.get().build()
          }
        } else {
          val bodyText = resp.body?.string().orEmpty()
          return RedirectResult(finalUrl = resp.request.url.toString(), body = bodyText)
        }
      }
    }
    throw MelCloudHomeAuthException("Too many redirects during MELCloud Home sign-in.")
  }

  private fun generatePkcePair(): Pair<String, String> {
    val verifier = randomUrlSafeToken(32)
    val digest = MessageDigest.getInstance("SHA-256")
      .digest(verifier.toByteArray(Charsets.US_ASCII))
    val challenge = Base64.encodeToString(
      digest,
      Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
    )
    return verifier to challenge
  }

  private fun randomUrlSafeToken(byteCount: Int): String {
    val bytes = ByteArray(byteCount)
    SecureRandom().nextBytes(bytes)
    return Base64.encodeToString(
      bytes,
      Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
    )
  }

  private fun extractCsrfToken(html: String): String? {
    val p1 = Regex("""<input[^>]+name=["']_csrf["'][^>]+value=["']([^"']+)["']""")
    p1.find(html)?.groupValues?.getOrNull(1)?.let { return it }
    val p2 = Regex("""<input[^>]+value=["']([^"']+)["'][^>]+name=["']_csrf["']""")
    p2.find(html)?.groupValues?.getOrNull(1)?.let { return it }
    val p3 = Regex("""name=["']_csrf["']\s+value=["']([^"']+)["']""")
    return p3.find(html)?.groupValues?.getOrNull(1)
  }

  private fun resolveFormAction(pageUrl: String, html: String): String {
    val action = Regex("""<form[^>]+action=["']([^"']+)["']""")
      .find(html)
      ?.groupValues
      ?.getOrNull(1)
      ?.replace("&amp;", "&")
      ?: return pageUrl
    val resolved = pageUrl.toHttpUrlOrNull()?.resolve(action)?.toString()
    return resolved ?: pageUrl
  }

  private fun extractCognitoError(html: String): String? {
    val match = Regex(
      """id=["']loginErrorMessage["'][^>]*>(.*?)</p>""",
      setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    ).find(html)
    val raw = match?.groupValues?.getOrNull(1)
      ?.replace(Regex("<[^>]+>"), " ")
      ?.replace(Regex("\\s+"), " ")
      ?.trim()
    return raw?.takeIf { it.isNotBlank() }
  }

  private fun extractCodeFromUrlOrBody(url: String, body: String): String? {
    val codeRegex = Regex("""[?&]code=([^&"'\s<]+)""")
    codeRegex.find(url)?.groupValues?.getOrNull(1)?.let { return it }
    return codeRegex.find(body)?.groupValues?.getOrNull(1)
  }

  private fun extractCallbackQuery(body: String): String? {
    return Regex("""/connect/authorize/callback\?([^"'\s<]+)""")
      .find(body)
      ?.groupValues
      ?.getOrNull(1)
  }

  companion object {
    private const val AUTH_BASE_URL = "https://auth.melcloudhome.com"
    private const val BFF_BASE_URL = "https://mobile.bff.melcloudhome.com"
    private const val OAUTH_CLIENT_ID = "homemobile"
    private const val OAUTH_REDIRECT_URI = "melcloudhome://"
    private const val OAUTH_SCOPES = "openid profile email offline_access IdentityServerApi"
    private const val COGNITO_DOMAIN_SUFFIX = ".amazoncognito.com"
    private const val MOBILE_USER_AGENT =
      "MonitorAndControl.App.Mobile/52 CFNetwork/3860.400.51 Darwin/25.3.0"
    private const val COGNITO_WEB_USER_AGENT =
      "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/22F76"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
  }
}
