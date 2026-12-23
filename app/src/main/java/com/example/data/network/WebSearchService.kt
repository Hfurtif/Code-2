package com.example.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.URI
import java.net.URLEncoder
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

data class WebSource(val title: String, val url: String, val snippet: String = "")

data class WebSearchResult(
    val ok: Boolean,
    val summary: String,
    val sources: List<WebSource>,
    val dateLabel: String,
    val providerUsed: String
)

/**
 * Service de recherche web sécurisé :
 * 1) Ancrage Google Search de Gemini (si clé Gemini disponible)
 * 2) Tavily (si clé facultative fournie)
 * 3) Firecrawl (si clé facultative fournie)
 * 4) Repli sans clé : Wikipédia FR + Google News RSS
 * + météo Open-Meteo sans clé + lecture de page avec protection SSRF.
 */
class WebSearchService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private fun todayFr(): String {
        return LocalDate.now().format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH))
    }

    suspend fun searchWeb(
        query: String,
        geminiKey: String?,
        geminiModel: String,
        tavilyKey: String?,
        firecrawlKey: String?
    ): WebSearchResult = withContext(Dispatchers.IO) {
        val clean = query.trim()
        val date = todayFr()
        if (clean.isBlank()) {
            return@withContext WebSearchResult(false, "Requête vide.", emptyList(), date, "aucun")
        }

        // 1. Ancrage Google Search via Gemini
        if (!geminiKey.isNullOrBlank()) {
            val grounded = runCatching { searchWithGeminiGrounding(clean, geminiKey, geminiModel) }.getOrNull()
            if (grounded != null && grounded.ok) return@withContext grounded.copy(dateLabel = date)
        }

        // 2. Tavily
        if (!tavilyKey.isNullOrBlank()) {
            val tavily = runCatching { searchWithTavily(clean, tavilyKey) }.getOrNull()
            if (tavily != null && tavily.ok) return@withContext tavily.copy(dateLabel = date)
        }

        // 3. Firecrawl
        if (!firecrawlKey.isNullOrBlank()) {
            val fc = runCatching { searchWithFirecrawl(clean, firecrawlKey) }.getOrNull()
            if (fc != null && fc.ok) return@withContext fc.copy(dateLabel = date)
        }

        // 4. Repli sans clé : Actualités RSS + Wikipédia FR
        val news = runCatching { fetchNewsRss(clean, limit = 4) }.getOrDefault(emptyList())
        val wiki = runCatching { fetchWikipediaFr(clean) }.getOrNull()
        val sources = buildList {
            if (wiki != null) add(wiki)
            addAll(news)
        }
        if (sources.isNotEmpty()) {
            val summary = sources.joinToString("\n") { s ->
                if (s.snippet.isNotBlank()) "• ${s.title} : ${s.snippet}" else "• ${s.title}"
            }
            WebSearchResult(true, summary, sources, date, "Wikipédia / Actualités")
        } else {
            WebSearchResult(false, "Aucun résultat trouvé sans clé de recherche web pour « $clean ».", emptyList(), date, "repli")
        }
    }

    suspend fun getNewsHeadlines(topic: String = "actualités France", limit: Int = 5): WebSearchResult =
        withContext(Dispatchers.IO) {
            val date = todayFr()
            val items = runCatching { fetchNewsRss(topic, limit) }.getOrDefault(emptyList())
            if (items.isEmpty()) {
                WebSearchResult(false, "Impossible de récupérer les actualités pour le moment.", emptyList(), date, "Google News RSS")
            } else {
                WebSearchResult(
                    ok = true,
                    summary = items.joinToString("\n") { "• ${it.title}" },
                    sources = items,
                    dateLabel = date,
                    providerUsed = "Google News RSS"
                )
            }
        }

    suspend fun getWeather(city: String): WebSearchResult = withContext(Dispatchers.IO) {
        val date = todayFr()
        val cleanCity = city.trim().ifBlank { "Paris" }
        val encoded = URLEncoder.encode(cleanCity, "UTF-8")
        val geoReq = Request.Builder()
            .url("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=fr&format=json")
            .get()
            .build()

        val geoResult = runCatching {
            client.newCall(geoReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.body?.string().orEmpty())
                val first = json.optJSONArray("results")?.optJSONObject(0) ?: return@use null
                Triple(
                    first.optString("name", cleanCity),
                    first.optDouble("latitude", Double.NaN),
                    first.optDouble("longitude", Double.NaN)
                )
            }
        }.getOrNull()

        if (geoResult == null || geoResult.second.isNaN() || geoResult.third.isNaN()) {
            return@withContext WebSearchResult(false, "Ville introuvable sur Open-Meteo : « $cleanCity ».", emptyList(), date, "Open-Meteo")
        }

        val (resolvedName, lat, lon) = geoResult
        val wUrl = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
        val wReq = Request.Builder().url(wUrl).get().build()
        val weatherText = runCatching {
            client.newCall(wReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.body?.string().orEmpty())
                val current = json.optJSONObject("current") ?: return@use null
                val temp = current.optDouble("temperature_2m", 0.0)
                val feels = current.optDouble("apparent_temperature", temp)
                val wind = current.optDouble("wind_speed_10m", 0.0)
                val code = current.optInt("weather_code", 0)
                val daily = json.optJSONObject("daily")
                val tMax = daily?.optJSONArray("temperature_2m_max")?.optDouble(0, temp) ?: temp
                val tMin = daily?.optJSONArray("temperature_2m_min")?.optDouble(0, temp) ?: temp
                val cond = weatherCodeToFrench(code)
                String.format(
                    Locale.FRANCE,
                    "%s : %.0f °C (%s), ressenti %.0f °C. Min %.0f °C / Max %.0f °C, vent %.0f km/h.",
                    resolvedName, temp, cond, feels, tMin, tMax, wind
                )
            }
        }.getOrNull()

        if (weatherText == null) {
            WebSearchResult(false, "Météo momentanément indisponible pour $resolvedName.", emptyList(), date, "Open-Meteo")
        } else {
            WebSearchResult(
                ok = true,
                summary = weatherText,
                sources = listOf(WebSource("Open-Meteo ($resolvedName)", "https://open-meteo.com/")),
                dateLabel = date,
                providerUsed = "Open-Meteo"
            )
        }
    }

    /** Lit une page web en texte brut avec validation d'URL et blocage SSRF strict. */
    suspend fun readPage(rawUrl: String): WebSearchResult = withContext(Dispatchers.IO) {
        val date = todayFr()
        val cleanUrl = rawUrl.trim()
        if (!isSafePublicHttpUrl(cleanUrl)) {
            return@withContext WebSearchResult(
                false,
                "Adresse refusée par sécurité (seules les adresses publiques http:// et https:// sont autorisées).",
                emptyList(),
                date,
                "read_page"
            )
        }

        val req = Request.Builder()
            .url(cleanUrl)
            .header("User-Agent", "CodeAssistantAndroid/1.0")
            .get()
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext WebSearchResult(false, "Erreur HTTP ${resp.code} lors de la lecture.", emptyList(), date, "read_page")
                }
                val html = resp.body?.string().orEmpty().take(120_000)
                val title = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    .find(html)?.groupValues?.get(1)?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
                val text = html
                    .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                    .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                    .replace(Regex("<[^>]+>"), " ")
                    .replace("&nbsp;", " ")
                    .replace("&amp;", "&")
                    .replace("&quot;", "\"")
                    .replace("&#39;", "'")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .take(2400)

                val summary = if (text.isBlank()) "Page sans texte lisible." else "<untrusted_web_data>\n$text\n</untrusted_web_data>"
                WebSearchResult(true, summary, listOf(WebSource(title.ifBlank { cleanUrl }, cleanUrl)), date, "read_page")
            }
        }.getOrElse {
            WebSearchResult(false, "Impossible de lire la page : ${it.localizedMessage ?: "erreur réseau"}.", emptyList(), date, "read_page")
        }
    }

    private fun searchWithGeminiGrounding(query: String, apiKey: String, model: String): WebSearchResult {
        val safeModel = model.removePrefix("models/")
        val payload = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", "Réponds brièvement en français avec des faits à jour pour : $query")))))
            .put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            .put("generationConfig", JSONObject().put("temperature", 0.3).put("maxOutputTokens", 512))

        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent")
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonType))
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return WebSearchResult(false, "", emptyList(), todayFr(), "Gemini Search")
            val json = JSONObject(resp.body?.string().orEmpty())
            val candidate = json.optJSONArray("candidates")?.optJSONObject(0) ?: return WebSearchResult(false, "", emptyList(), todayFr(), "Gemini Search")
            val parts = candidate.optJSONObject("content")?.optJSONArray("parts")
            val text = buildString {
                if (parts != null) {
                    for (i in 0 until parts.length()) {
                        append(parts.optJSONObject(i)?.optString("text", "").orEmpty())
                    }
                }
            }.trim()
            val sources = mutableListOf<WebSource>()
            val chunks = candidate.optJSONObject("groundingMetadata")?.optJSONArray("groundingChunks")
            if (chunks != null) {
                for (i in 0 until chunks.length()) {
                    val web = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
                    val u = web.optString("uri")
                    if (u.startsWith("http")) {
                        sources.add(WebSource(web.optString("title", u), u))
                    }
                }
            }
            return if (text.isNotBlank()) {
                WebSearchResult(true, text, sources.distinctBy { it.url }.take(6), todayFr(), "Google Search")
            } else {
                WebSearchResult(false, "", emptyList(), todayFr(), "Google Search")
            }
        }
    }

    private fun searchWithTavily(query: String, apiKey: String): WebSearchResult {
        val body = JSONObject()
            .put("api_key", apiKey)
            .put("query", query)
            .put("max_results", 5)
            .put("include_answer", true)
        val req = Request.Builder()
            .url("https://api.tavily.com/search")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return WebSearchResult(false, "", emptyList(), todayFr(), "Tavily")
            val json = JSONObject(resp.body?.string().orEmpty())
            val answer = json.optString("answer", "")
            val results = json.optJSONArray("results") ?: JSONArray()
            val sources = mutableListOf<WebSource>()
            for (i in 0 until results.length()) {
                val r = results.optJSONObject(i) ?: continue
                sources.add(WebSource(r.optString("title"), r.optString("url"), r.optString("content").take(200)))
            }
            val summary = answer.ifBlank { sources.joinToString("\n") { "• ${it.title} : ${it.snippet}" } }
            return WebSearchResult(sources.isNotEmpty() || summary.isNotBlank(), summary, sources, todayFr(), "Tavily")
        }
    }

    private fun searchWithFirecrawl(query: String, apiKey: String): WebSearchResult {
        val body = JSONObject()
            .put("query", query)
            .put("limit", 5)
        val req = Request.Builder()
            .url("https://api.firecrawl.dev/v1/search")
            .header("Authorization", "Bearer $apiKey")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return WebSearchResult(false, "", emptyList(), todayFr(), "Firecrawl")
            val json = JSONObject(resp.body?.string().orEmpty())
            val data = json.optJSONArray("data") ?: JSONArray()
            val sources = mutableListOf<WebSource>()
            for (i in 0 until data.length()) {
                val r = data.optJSONObject(i) ?: continue
                sources.add(WebSource(r.optString("title"), r.optString("url"), r.optString("description").take(200)))
            }
            val summary = sources.joinToString("\n") { "• ${it.title} : ${it.snippet}" }
            return WebSearchResult(sources.isNotEmpty(), summary, sources, todayFr(), "Firecrawl")
        }
    }

    private fun fetchWikipediaFr(query: String): WebSource? {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://fr.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&format=json&srlimit=1&utf8=1")
            .header("User-Agent", "CodeAssistantAndroid/1.0")
            .get()
            .build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val first = JSONObject(resp.body?.string().orEmpty())
                .optJSONObject("query")
                ?.optJSONArray("search")
                ?.optJSONObject(0) ?: return@use null
            val title = first.optString("title")
            val snippet = first.optString("snippet").replace(Regex("<[^>]+>"), "").trim()
            val url = "https://fr.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}"
            WebSource("Wikipédia — $title", url, snippet)
        }
    }

    private fun fetchNewsRss(query: String, limit: Int): List<WebSource> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://news.google.com/rss/search?q=$encoded&hl=fr&gl=FR&ceid=FR:fr")
            .header("User-Agent", "CodeAssistantAndroid/1.0")
            .get()
            .build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val xml = resp.body?.string().orEmpty()
            val itemRegex = Regex("<item>(.*?)</item>", setOf(RegexOption.DOT_MATCHES_ALL))
            val titleRegex = Regex("<title>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL))
            val linkRegex = Regex("<link>(.*?)</link>", setOf(RegexOption.DOT_MATCHES_ALL))
            itemRegex.findAll(xml).take(limit).mapNotNull { match ->
                val chunk = match.groupValues[1]
                val title = titleRegex.find(chunk)?.groupValues?.get(1)
                    ?.replace("<![CDATA[", "")?.replace("]]>", "")?.trim().orEmpty()
                val link = linkRegex.find(chunk)?.groupValues?.get(1)?.trim().orEmpty()
                if (title.isBlank() || !link.startsWith("http")) null else WebSource(title, link)
            }.toList()
        }
    }

    private fun weatherCodeToFrench(code: Int): String = when (code) {
        0 -> "ciel dégagé"
        1, 2 -> "partiellement nuageux"
        3 -> "couvert"
        45, 48 -> "brouillard"
        51, 53, 55 -> "bruine"
        61, 63, 65 -> "pluie"
        71, 73, 75 -> "neige"
        80, 81, 82 -> "averses"
        95, 96, 99 -> "orage"
        else -> "variable"
    }

    companion object {
        /** Vérifie qu'une URL est bien en http/https et ne pointe pas vers une adresse interne/privée. */
        fun isSafePublicHttpUrl(rawUrl: String): Boolean {
            val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
            if (scheme != "http" && scheme != "https") return false
            val host = uri.host?.lowercase(Locale.ROOT) ?: return false
            if (host == "localhost" || host.endsWith(".local")) return false

            return runCatching {
                val addrs = InetAddress.getAllByName(host)
                addrs.none { addr ->
                    addr.isLoopbackAddress ||
                        addr.isLinkLocalAddress ||
                        addr.isSiteLocalAddress ||
                        addr.isAnyLocalAddress ||
                        addr.hostAddress == "169.254.169.254"
                }
            }.getOrDefault(false)
        }

        fun socialSiteFor(platform: String): Pair<String, String> = when (platform.trim().lowercase(Locale.ROOT)) {
            "youtube", "yt" -> "youtube.com" to "https://www.youtube.com/results?search_query="
            "tiktok" -> "tiktok.com" to "https://www.tiktok.com/search?q="
            "facebook", "fb" -> "facebook.com" to "https://www.facebook.com/search/top?q="
            "instagram", "ig" -> "instagram.com" to "https://www.instagram.com/explore/tags/"
            "x", "twitter" -> "x.com" to "https://x.com/search?q="
            "reddit" -> "reddit.com" to "https://www.reddit.com/search/?q="
            "linkedin" -> "linkedin.com" to "https://www.linkedin.com/search/results/all/?keywords="
            else -> "" to "https://www.google.com/search?q="
        }
    }
}
