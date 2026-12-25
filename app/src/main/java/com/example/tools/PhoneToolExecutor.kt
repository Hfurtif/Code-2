package com.example.tools

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.accessibility.CodeAccessibilityService
import com.example.data.network.WebSearchService
import com.example.data.network.WebSource
import com.example.security.AllowedAppsPolicy
import org.json.JSONObject
import java.net.URLEncoder
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

data class ToolResult(
    val toolName: String,
    val ok: Boolean,
    val summary: String,
    val detail: String,
    val missingPermission: String? = null,
    val sources: List<WebSource> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject()
        .put("ok", ok)
        .put("summary", summary)
        .put("detail", detail)
        .apply {
            if (!missingPermission.isNullOrBlank()) {
                put("missing_permission", missingPermission)
            }
        }
}

data class PendingConfirmation(
    val id: String,
    val toolName: String,
    val args: JSONObject,
    val title: String,
    val description: String,
    val confirmLabel: String = "Confirmer"
)

class PhoneToolExecutor(
    private val context: Context,
    private val allowedPackagesProvider: () -> Set<String> = { emptySet() }
) {

    /** Retourne une demande de confirmation à l'écran pour toute action sensible. */
    fun checkConfirmationRequired(toolName: String, args: JSONObject, id: String): PendingConfirmation? {
        return when (toolName) {
            "call" -> {
                val target = args.optString("target").trim()
                if (target.isBlank()) null else PendingConfirmation(
                    id = id, toolName = toolName, args = args,
                    title = "Confirmer l'appel",
                    description = "Ouvrir l'appel vers : $target",
                    confirmLabel = "Appeler"
                )
            }
            "draft_sms" -> PendingConfirmation(
                id = id, toolName = toolName, args = args,
                title = "Confirmer le SMS",
                description = "Destinataire : ${args.optString("phone").trim()}\nMessage : « ${args.optString("message").trim()} »",
                confirmLabel = "Préparer le SMS"
            )
            "draft_whatsapp" -> {
                val phone = args.optString("phone").trim()
                val dest = if (phone.isNotBlank()) "À : $phone\n" else ""
                PendingConfirmation(
                    id = id, toolName = toolName, args = args,
                    title = "Confirmer WhatsApp",
                    description = "${dest}Message : « ${args.optString("message").trim()} »",
                    confirmLabel = "Ouvrir WhatsApp"
                )
            }
            "open_settings" -> {
                if (args.optString("section").equals("security", ignoreCase = true)) {
                    PendingConfirmation(
                        id = id, toolName = toolName, args = args,
                        title = "Ouvrir les réglages de sécurité",
                        description = "Souhaitez-vous ouvrir les paramètres de sécurité du téléphone ?",
                        confirmLabel = "Ouvrir"
                    )
                } else null
            }
            "tap", "long_press", "swipe" -> {
                val svc = CodeAccessibilityService.instance ?: return null
                val query = if (toolName == "swipe") "" else args.optString("text")
                val x = if (toolName == "swipe") args.optDouble("x1", -1.0).toFloat() else args.optDouble("x", -1.0).toFloat()
                val y = if (toolName == "swipe") args.optDouble("y1", -1.0).toFloat() else args.optDouble("y", -1.0).toFloat()
                val x2 = if (toolName == "swipe") args.optDouble("x2", -1.0).toFloat() else -1f
                val y2 = if (toolName == "swipe") args.optDouble("y2", -1.0).toFloat() else -1f
                val check = svc.inspectActionTarget(toolName, query, x, y, x2, y2)
                if (!check.requiresConfirmation) null else {
                    val actionFr = when (toolName) {
                        "long_press" -> "l'appui long"
                        "swipe" -> "le balayage"
                        else -> "l'appui"
                    }
                    PendingConfirmation(
                        id = id,
                        toolName = toolName,
                        args = args,
                        title = "Confirmer $actionFr",
                        description = "${check.reasonFr}\nCible : ${check.targetSummary}",
                        confirmLabel = "Confirmer"
                    )
                }
            }
            else -> null
        }
    }

    fun execute(toolName: String, args: JSONObject): ToolResult {
        return try {
            when (toolName) {
                "open_app" -> openApp(args.optString("name"))
                "open_settings" -> openSettings(args.optString("section"), args.optString("app_name"))
                "open_url" -> openUrl(args.optString("url"))
                "youtube_search" -> youtubeSearch(args.optString("query"))
                "maps_navigate" -> mapsNavigate(args.optString("destination"))
                "set_alarm" -> setAlarm(args.optInt("hour", -1), args.optInt("minute", -1), args.optString("label"))
                "set_timer" -> setTimer(args.optInt("seconds", -1), args.optString("label"))
                "create_event" -> createEvent(args)
                "get_agenda" -> getAgenda(args.optInt("days", 7))
                "find_contact" -> findContact(args.optString("name"))
                "call" -> callTarget(args.optString("target"))
                "draft_sms" -> draftSms(args.optString("phone"), args.optString("message"))
                "draft_whatsapp" -> draftWhatsapp(args.optString("phone"), args.optString("message"))
                "flashlight" -> setFlashlight(args.optBoolean("enabled", true))
                "set_volume" -> setVolume(args.optString("stream"), args.optInt("percent", -1))
                "media_control" -> mediaControl(args.optString("command"))
                "set_brightness" -> setBrightness(args.optInt("percent", -1))
                "take_photo" -> takePhoto()
                "share_text" -> shareText(args.optString("text"))
                "read_clipboard" -> readClipboard()
                "get_battery" -> getBattery()
                "get_location" -> getLocation()
                "social_search" -> socialSearch(args.optString("platform"), args.optString("query"))
                // Accessibilité (Phase 4)
                "read_screen" -> withAccessibility("read_screen") {
                    ToolResult("read_screen", true, "Écran lu", "<screen_data>\n${it.readScreenSummary(60)}\n</screen_data>")
                }
                "tap" -> withAccessibility("tap") {
                    val (ok, msg) = it.tapByQuery(args.optString("text"), args.optDouble("x", -1.0).toFloat(), args.optDouble("y", -1.0).toFloat())
                    ToolResult("tap", ok, if (ok) "Appui effectué" else "Appui échoué", msg)
                }
                "long_press" -> withAccessibility("long_press") {
                    val (ok, msg) = it.longPressByQuery(
                        args.optString("text"),
                        args.optDouble("x", -1.0).toFloat(),
                        args.optDouble("y", -1.0).toFloat()
                    )
                    ToolResult("long_press", ok, if (ok) "Appui long effectué" else "Échec appui long", msg)
                }
                "type_text" -> withAccessibility("type_text") {
                    val (ok, msg) = it.typeText(args.optString("text"), args.optString("target"))
                    ToolResult("type_text", ok, if (ok) "Texte saisi" else "Saisie refusée", msg)
                }
                "scroll" -> withAccessibility("scroll") {
                    val (ok, msg) = it.scrollDirection(args.optString("direction", "down"))
                    ToolResult("scroll", ok, if (ok) "Défilement effectué" else "Défilement échoué", msg)
                }
                "swipe" -> withAccessibility("swipe") {
                    val (ok, msg) = it.swipe(
                        args.optDouble("x1").toFloat(),
                        args.optDouble("y1").toFloat(),
                        args.optDouble("x2").toFloat(),
                        args.optDouble("y2").toFloat()
                    )
                    ToolResult("swipe", ok, if (ok) "Balayage effectué" else "Balayage échoué", msg)
                }
                "press_back" -> withAccessibility("press_back") {
                    val (ok, msg) = it.globalNav(AccessibilityService.GLOBAL_ACTION_BACK, "Retour")
                    ToolResult("press_back", ok, "Retour", msg)
                }
                "press_home" -> withAccessibility("press_home") {
                    val (ok, msg) = it.globalNav(AccessibilityService.GLOBAL_ACTION_HOME, "Accueil")
                    ToolResult("press_home", ok, "Accueil", msg)
                }
                "open_recents" -> withAccessibility("open_recents") {
                    val (ok, msg) = it.globalNav(AccessibilityService.GLOBAL_ACTION_RECENTS, "Applications récentes")
                    ToolResult("open_recents", ok, "Récentes", msg)
                }
                "open_notifications" -> withAccessibility("open_notifications") {
                    val (ok, msg) = it.globalNav(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "Notifications")
                    ToolResult("open_notifications", ok, "Notifications", msg)
                }
                "open_quick_settings" -> withAccessibility("open_quick_settings") {
                    val (ok, msg) = it.globalNav(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, "Réglages rapides")
                    ToolResult("open_quick_settings", ok, "Réglages rapides", msg)
                }
                else -> ToolResult(toolName, false, "Action inconnue", "Outil non pris en charge : $toolName.")
            }
        } catch (e: SecurityException) {
            ToolResult(toolName, false, "Permission refusée", e.localizedMessage ?: "Permission Android requise.")
        } catch (e: Exception) {
            ToolResult(toolName, false, "Action impossible", e.localizedMessage ?: "Erreur inattendue.")
        }
    }

    private fun withAccessibility(
        toolName: String,
        requireAllowedApp: Boolean = toolName in APP_SCOPED_ACCESSIBILITY_TOOLS,
        block: (CodeAccessibilityService) -> ToolResult
    ): ToolResult {
        val svc = CodeAccessibilityService.instance
            ?: return ToolResult(
                toolName,
                false,
                "Accessibilité désactivée",
                "Activez « Contrôle de Code » dans Réglages > Contrôle du téléphone pour utiliser cette action.",
                missingPermission = "accessibility"
            )
        if (requireAllowedApp) {
            val pkg = svc.getForegroundPackageName()
            if (!AllowedAppsPolicy.isPackageAllowed(pkg, allowedPackagesProvider(), context.packageName)) {
                return ToolResult(
                    toolName,
                    false,
                    "Application non autorisée",
                    AllowedAppsPolicy.unauthorizedAppMessageFr(pkg.orEmpty()),
                    missingPermission = "allowed_apps"
                )
            }
        }
        return block(svc)
    }

    private sealed class IntentLaunchOutcome {
        data class Launched(val packageName: String, val label: String) : IntentLaunchOutcome()
        data class NoHandler(val toolName: String) : IntentLaunchOutcome()
        data class Failed(val result: ToolResult) : IntentLaunchOutcome()
    }

    private fun resolveIntentCandidates(intent: Intent): List<AllowedAppsPolicy.IntentTargetCandidate> {
        val pm = context.packageManager
        val resolved = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        val rawPkg = resolved?.activityInfo?.packageName
        if (!rawPkg.isNullOrBlank() && rawPkg != "android") {
            val label = resolved.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { rawPkg }
            return listOf(AllowedAppsPolicy.IntentTargetCandidate(rawPkg, label))
        }
        return pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).mapNotNull { info ->
            val pkg = info.activityInfo?.packageName?.takeIf { it.isNotBlank() && it != "android" }
                ?: return@mapNotNull null
            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
            AllowedAppsPolicy.IntentTargetCandidate(pkg, label)
        }.distinctBy { it.packageName }
    }

    private fun resolveAndLaunchAllowedIntent(
        toolName: String,
        intent: Intent,
        preferredDeniedLabel: String? = null
    ): IntentLaunchOutcome {
        val candidates = resolveIntentCandidates(intent)
        return when (val decision = AllowedAppsPolicy.selectAllowedHandler(candidates, allowedPackagesProvider(), context.packageName)) {
            is AllowedAppsPolicy.IntentTargetDecision.NoHandler -> IntentLaunchOutcome.NoHandler(toolName)
            is AllowedAppsPolicy.IntentTargetDecision.Denied -> {
                val appLabel = preferredDeniedLabel?.takeIf { it.isNotBlank() } ?: decision.candidate.label
                IntentLaunchOutcome.Failed(
                    ToolResult(
                        toolName = toolName,
                        ok = false,
                        summary = "Application non autorisée",
                        detail = AllowedAppsPolicy.unauthorizedAppMessageFr(appLabel),
                        missingPermission = "allowed_apps"
                    )
                )
            }
            is AllowedAppsPolicy.IntentTargetDecision.Allowed -> {
                intent.setPackage(decision.candidate.packageName)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val launched = runCatching { context.startActivity(intent) }.isSuccess
                if (launched) {
                    IntentLaunchOutcome.Launched(decision.candidate.packageName, decision.candidate.label)
                } else {
                    IntentLaunchOutcome.Failed(
                        ToolResult(
                            toolName = toolName,
                            ok = false,
                            summary = "Ouverture impossible",
                            detail = "Impossible d'ouvrir ${decision.candidate.label}."
                        )
                    )
                }
            }
        }
    }

    fun listAllowedAppLabels(): List<String> {
        val allowed = allowedPackagesProvider()
        if (allowed.isEmpty()) return emptyList()
        val pm = context.packageManager
        val labels = mutableListOf<String>()
        listInstalledApps().forEach { app ->
            if (app.packageName in allowed && app.packageName != context.packageName) {
                labels.add(app.label)
            }
        }
        val settingsPkg = resolveSettingsPackageName()
        if (settingsPkg != null && settingsPkg in allowed && labels.none { it.equals("Paramètres", ignoreCase = true) }) {
            labels.add("Paramètres")
        }
        return labels.distinct().sortedBy { it.lowercase(Locale.FRENCH) }
    }

    fun resolveSettingsPackageName(): String? {
        val pm = context.packageManager
        val intent = Intent(Settings.ACTION_SETTINGS)
        return pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo
            ?.packageName
            ?.takeIf { it.isNotBlank() && it != "android" }
    }

    fun isSettingsPackageAllowed(): Boolean {
        val pkg = resolveSettingsPackageName() ?: return false
        return AllowedAppsPolicy.isPackageAllowed(pkg, allowedPackagesProvider(), context.packageName)
    }

    private fun socialSearch(platform: String, query: String): ToolResult {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return ToolResult("social_search", false, "Requête vide", "Précisez quoi rechercher.")
        val (_, baseUrl) = WebSearchService.socialSiteFor(platform)
        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        val targetUrl = "$baseUrl$encoded"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl))
        return when (val outcome = resolveAndLaunchAllowedIntent("social_search", intent)) {
            is IntentLaunchOutcome.Launched -> ToolResult(
                "social_search",
                true,
                "Recherche $platform ouverte",
                "« $cleanQuery » ouvert dans ${outcome.label} (lecture seule, aucune publication automatique).",
                sources = listOf(WebSource("$platform : $cleanQuery", targetUrl))
            )
            is IntentLaunchOutcome.Failed -> outcome.result
            is IntentLaunchOutcome.NoHandler -> ToolResult(
                "social_search",
                false,
                "Application introuvable",
                "Aucune application compatible trouvée pour ouvrir $platform."
            )
        }
    }

    private data class LaunchableApp(val label: String, val normalizedLabel: String, val packageName: String)

    private fun listInstalledApps(): List<LaunchableApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0).map { info ->
            val label = info.loadLabel(pm)?.toString().orEmpty()
            LaunchableApp(label, normalize(label), info.activityInfo.packageName)
        }.distinctBy { it.packageName }
    }

    private fun openApp(requestedName: String): ToolResult {
        val query = normalize(requestedName)
        if (query.isBlank()) return ToolResult("open_app", false, "Nom d'application manquant", "Indiquez quelle application ouvrir.")
        val apps = listInstalledApps()
        val match = matchApp(apps, query)
            ?: return ToolResult("open_app", false, "Application introuvable", "Aucune application proche de « $requestedName » n'a été trouvée.")
        if (!AllowedAppsPolicy.isPackageAllowed(match.packageName, allowedPackagesProvider(), context.packageName)) {
            return ToolResult(
                "open_app",
                false,
                "Application non autorisée",
                AllowedAppsPolicy.unauthorizedAppMessageFr(match.label),
                missingPermission = "allowed_apps"
            )
        }
        val launchIntent = context.packageManager.getLaunchIntentForPackage(match.packageName)
            ?: return ToolResult("open_app", false, "Ouverture impossible", "${match.label} ne dispose pas d'écran de lancement.")
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        return ToolResult("open_app", true, "${match.label} ouvert", "L'application ${match.label} a été lancée.")
    }

    private fun matchApp(apps: List<LaunchableApp>, normalizedQuery: String): LaunchableApp? {
        return apps.firstOrNull { it.normalizedLabel == normalizedQuery }
            ?: apps.firstOrNull { it.normalizedLabel.contains(normalizedQuery) || normalizedQuery.contains(it.normalizedLabel) }
            ?: apps.minByOrNull { levenshtein(it.normalizedLabel, normalizedQuery) }?.takeIf {
                levenshtein(it.normalizedLabel, normalizedQuery) <= maxOf(2, normalizedQuery.length / 3)
            }
    }

    private fun openSettings(sectionRaw: String, appName: String): ToolResult {
        val section = normalize(sectionRaw)
        val action = when (section) {
            "wifi", "wi-fi" -> Settings.Panel.ACTION_WIFI
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "data", "donnees mobiles", "donnees" -> Settings.ACTION_DATA_ROAMING_SETTINGS
            "airplane", "mode avion", "avion" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            "display", "affichage", "ecran" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound", "son", "volume" -> Settings.ACTION_SOUND_SETTINGS
            "battery", "batterie" -> Intent.ACTION_POWER_USAGE_SUMMARY
            "storage", "stockage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "apps", "applications" -> Settings.ACTION_APPLICATION_SETTINGS
            "location", "localisation", "gps" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "notifications" -> Settings.ACTION_APP_NOTIFICATION_SETTINGS
            "accessibility", "accessibilite" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "date", "heure", "date et heure" -> Settings.ACTION_DATE_SETTINGS
            "language", "langue" -> Settings.ACTION_LOCALE_SETTINGS
            "security", "securite" -> Settings.ACTION_SECURITY_SETTINGS
            "hotspot", "point d'acces", "partage" -> Settings.ACTION_WIRELESS_SETTINGS
            "app_info" -> {
                val target = listInstalledApps().firstOrNull {
                    val q = normalize(appName)
                    q.isNotBlank() && (it.normalizedLabel.contains(q) || q.contains(it.normalizedLabel))
                }
                val pkg = target?.packageName ?: context.packageName
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
                return when (val outcome = resolveAndLaunchAllowedIntent("open_settings", intent, preferredDeniedLabel = "Paramètres")) {
                    is IntentLaunchOutcome.Launched -> ToolResult(
                        "open_settings",
                        true,
                        "Fiche d'application ouverte",
                        "Paramètres ouverts pour ${target?.label ?: "Code"}."
                    )
                    is IntentLaunchOutcome.Failed -> outcome.result
                    is IntentLaunchOutcome.NoHandler -> ToolResult(
                        "open_settings",
                        false,
                        "Paramètres indisponibles",
                        "Impossible de trouver l'application Paramètres sur cet appareil."
                    )
                }
            }
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).apply {
            if (action == Settings.ACTION_APP_NOTIFICATION_SETTINGS) putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        return when (val outcome = resolveAndLaunchAllowedIntent("open_settings", intent, preferredDeniedLabel = "Paramètres")) {
            is IntentLaunchOutcome.Launched -> {
                val note = if (section == "wifi" || section == "bluetooth") {
                    "Panneau ouvert. Sur Android 10+, vous devez activer ou couper l'interrupteur manuellement (ou via l'accessibilité)."
                } else "Section « ${sectionRaw.ifBlank { "paramètres" }} » ouverte dans ${outcome.label}."
                ToolResult("open_settings", true, "Paramètres ouverts", note)
            }
            is IntentLaunchOutcome.Failed -> outcome.result
            is IntentLaunchOutcome.NoHandler -> {
                when (val fallback = resolveAndLaunchAllowedIntent("open_settings", Intent(Settings.ACTION_SETTINGS), preferredDeniedLabel = "Paramètres")) {
                    is IntentLaunchOutcome.Launched -> ToolResult(
                        "open_settings",
                        true,
                        "Paramètres généraux ouverts",
                        "La section exacte n'est pas disponible sur cet appareil."
                    )
                    is IntentLaunchOutcome.Failed -> fallback.result
                    is IntentLaunchOutcome.NoHandler -> ToolResult(
                        "open_settings",
                        false,
                        "Paramètres indisponibles",
                        "Impossible de trouver l'application Paramètres sur cet appareil."
                    )
                }
            }
        }
    }

    private fun openUrl(rawUrl: String): ToolResult {
        val url = rawUrl.trim()
        val parsed = runCatching { Uri.parse(url) }.getOrNull()
        val scheme = parsed?.scheme?.lowercase(Locale.ROOT)
        if (parsed == null || (scheme != "http" && scheme != "https")) {
            return ToolResult("open_url", false, "URL refusée", "Seuls les liens http:// et https:// sont autorisés.")
        }
        val intent = Intent(Intent.ACTION_VIEW, parsed)
        return when (val outcome = resolveAndLaunchAllowedIntent("open_url", intent)) {
            is IntentLaunchOutcome.Launched -> ToolResult("open_url", true, "Lien ouvert (${outcome.label})", url)
            is IntentLaunchOutcome.Failed -> outcome.result
            is IntentLaunchOutcome.NoHandler -> ToolResult("open_url", false, "Application introuvable", "Aucun navigateur compatible n'est disponible pour ouvrir ce lien.")
        }
    }

    private fun youtubeSearch(query: String): ToolResult {
        val clean = query.trim()
        if (clean.isBlank()) return ToolResult("youtube_search", false, "Requête vide", "Précisez quoi chercher sur YouTube.")
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val url = "https://www.youtube.com/results?search_query=$encoded"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        return when (val outcome = resolveAndLaunchAllowedIntent("youtube_search", intent)) {
            is IntentLaunchOutcome.Launched -> ToolResult(
                "youtube_search",
                true,
                "Recherche YouTube ouverte",
                "« $clean » ouvert dans ${outcome.label}.",
                sources = listOf(WebSource("YouTube : $clean", url))
            )
            is IntentLaunchOutcome.Failed -> outcome.result
            is IntentLaunchOutcome.NoHandler -> ToolResult(
                "youtube_search",
                false,
                "Application introuvable",
                "Aucune application compatible trouvée pour ouvrir YouTube."
            )
        }
    }

    private fun mapsNavigate(destination: String): ToolResult {
        val dest = destination.trim()
        if (dest.isBlank()) return ToolResult("maps_navigate", false, "Destination manquante", "Indiquez un lieu ou une adresse.")
        val encoded = URLEncoder.encode(dest, "UTF-8")
        val navIntent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$encoded"))
        return when (val outcome = resolveAndLaunchAllowedIntent("maps_navigate", navIntent)) {
            is IntentLaunchOutcome.Launched -> ToolResult(
                "maps_navigate",
                true,
                "Itinéraire lancé (${outcome.label})",
                "Navigation ouverte vers $dest."
            )
            is IntentLaunchOutcome.Failed -> outcome.result
            is IntentLaunchOutcome.NoHandler -> {
                val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded"))
                when (val geoOutcome = resolveAndLaunchAllowedIntent("maps_navigate", geoIntent)) {
                    is IntentLaunchOutcome.Launched -> ToolResult(
                        "maps_navigate",
                        true,
                        "Itinéraire lancé (${geoOutcome.label})",
                        "Navigation ouverte vers $dest."
                    )
                    is IntentLaunchOutcome.Failed -> geoOutcome.result
                    is IntentLaunchOutcome.NoHandler -> ToolResult(
                        "maps_navigate",
                        false,
                        "Application introuvable",
                        "Aucune application de cartes compatible n'a été trouvée."
                    )
                }
            }
        }
    }

    private fun setAlarm(hour: Int, minute: Int, label: String): ToolResult {
        if (hour !in 0..23 || minute !in 0..59) return ToolResult("set_alarm", false, "Heure invalide", "Indiquez une heure entre 00:00 et 23:59.")
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ToolResult("set_alarm", true, String.format(Locale.FRANCE, "Alarme préparée (%02d:%02d)", hour, minute), label.ifBlank { "Ouverture de l'horloge." })
    }

    private fun setTimer(seconds: Int, label: String): ToolResult {
        if (seconds <= 0) return ToolResult("set_timer", false, "Durée invalide", "Indiquez une durée positive en secondes.")
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ToolResult("set_timer", true, "Minuteur lancé (${seconds}s)", label.ifBlank { "Ouverture de l'horloge." })
    }

    private fun createEvent(args: JSONObject): ToolResult {
        val title = args.optString("title").trim()
        if (title.isBlank()) return ToolResult("create_event", false, "Titre manquant", "Précisez le titre de l'événement.")
        val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).apply {
            putExtra(CalendarContract.Events.TITLE, title)
            args.optLong("start_millis", 0L).takeIf { it > 0L }?.let { putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, it) }
            args.optLong("end_millis", 0L).takeIf { it > 0L }?.let { putExtra(CalendarContract.EXTRA_EVENT_END_TIME, it) }
            args.optString("location").takeIf { it.isNotBlank() }?.let { putExtra(CalendarContract.Events.EVENT_LOCATION, it) }
            args.optString("description").takeIf { it.isNotBlank() }?.let { putExtra(CalendarContract.Events.DESCRIPTION, it) }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ToolResult("create_event", true, "Événement préparé", "Validez « $title » dans votre calendrier.")
    }

    fun getAgendaSummary(days: Int = 7): String {
        return getAgenda(days).detail
    }

    private fun getAgenda(days: Int): ToolResult {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return ToolResult("get_agenda", false, "Permission agenda manquante", "Accordez l'accès au calendrier pour lire vos événements.", Manifest.permission.READ_CALENDAR)
        }
        val now = System.currentTimeMillis()
        val end = now + days.coerceIn(1, 30) * 86_400_000L
        val fmt = SimpleDateFormat("EEE d MMM HH:mm", Locale.FRENCH)
        val items = mutableListOf<String>()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().appendPath(now.toString()).appendPath(end.toString()).build()
        context.contentResolver.query(uri, arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN), null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
            while (c.moveToNext() && items.size < 12) {
                items.add("${fmt.format(Date(c.getLong(1)))} — ${c.getString(0) ?: "Sans titre"}")
            }
        }
        return if (items.isEmpty()) ToolResult("get_agenda", true, "Agenda libre", "Aucun événement sur les $days prochains jours.")
        else ToolResult("get_agenda", true, "${items.size} événement(s)", items.joinToString("\n"))
    }

    private fun findContact(name: String): ToolResult {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return ToolResult("find_contact", false, "Permission contacts manquante", "Accordez l'accès aux contacts pour rechercher un numéro.", Manifest.permission.READ_CONTACTS)
        }
        val clean = name.trim()
        if (clean.isBlank()) return ToolResult("find_contact", false, "Nom manquant", "Précisez le nom du contact.")
        val matches = mutableListOf<String>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$clean%"),
            null
        )?.use { c ->
            while (c.moveToNext() && matches.size < 5) matches.add("${c.getString(0)} : ${c.getString(1)}")
        }
        return if (matches.isEmpty()) ToolResult("find_contact", false, "Contact introuvable", "Aucun contact correspondant à « $clean ».")
        else ToolResult("find_contact", true, "${matches.size} contact(s) trouvé(s)", matches.joinToString("\n"))
    }

    private fun callTarget(target: String): ToolResult {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(target.trim())}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return ToolResult("call", true, "Composeur ouvert", "Prêt à appeler $target.")
    }

    private fun draftSms(phone: String, message: String): ToolResult {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(phone.trim())}")).apply {
            putExtra("sms_body", message)
        }
        return when (val outcome = resolveAndLaunchAllowedIntent("draft_sms", intent)) {
            is IntentLaunchOutcome.Launched -> ToolResult("draft_sms", true, "SMS préparé (${outcome.label})", "Message prêt pour $phone.")
            is IntentLaunchOutcome.Failed -> outcome.result
            is IntentLaunchOutcome.NoHandler -> ToolResult("draft_sms", false, "SMS indisponible", "Aucune application SMS compatible n'a été trouvée.")
        }
    }

    private fun draftWhatsapp(phone: String, message: String): ToolResult {
        val digits = phone.filter { it.isDigit() }
        val encodedMsg = URLEncoder.encode(message, "UTF-8")
        val uri = if (digits.isNotEmpty()) Uri.parse("https://wa.me/$digits?text=$encodedMsg") else Uri.parse("https://api.whatsapp.com/send?text=$encodedMsg")
        val intent = Intent(Intent.ACTION_VIEW, uri)
        return when (val outcome = resolveAndLaunchAllowedIntent("draft_whatsapp", intent)) {
            is IntentLaunchOutcome.Launched -> ToolResult(
                "draft_whatsapp",
                true,
                "WhatsApp ouvert (${outcome.label})",
                "Message prêt à être envoyé après relecture."
            )
            is IntentLaunchOutcome.Failed -> outcome.result
            is IntentLaunchOutcome.NoHandler -> ToolResult("draft_whatsapp", false, "WhatsApp indisponible", "Impossible d'ouvrir WhatsApp.")
        }
    }

    private fun setFlashlight(enabled: Boolean): ToolResult {
        val cam = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return ToolResult("flashlight", false, "Caméra indisponible", "Service inaccessible.")
        val torchId = cam.cameraIdList.firstOrNull { cam.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            ?: return ToolResult("flashlight", false, "Pas de flash", "Aucun flash détecté.")
        cam.setTorchMode(torchId, enabled)
        return ToolResult("flashlight", true, if (enabled) "Lampe torche allumée" else "Lampe torche éteinte", "État du flash mis à jour.")
    }

    private fun setVolume(streamRaw: String, percent: Int): ToolResult {
        if (percent !in 0..100) return ToolResult("set_volume", false, "Pourcentage invalide", "Indiquez 0 à 100.")
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return ToolResult("set_volume", false, "Audio indisponible", "Service inaccessible.")
        val (streamType, label) = when (normalize(streamRaw)) {
            "ring", "sonnerie" -> AudioManager.STREAM_RING to "sonnerie"
            "alarm", "alarme" -> AudioManager.STREAM_ALARM to "alarme"
            "notification", "notif" -> AudioManager.STREAM_NOTIFICATION to "notifications"
            "call", "appel" -> AudioManager.STREAM_VOICE_CALL to "appel"
            else -> AudioManager.STREAM_MUSIC to "média"
        }
        val max = am.getStreamMaxVolume(streamType)
        val target = ((percent / 100f) * max).toInt().coerceIn(0, max)
        am.setStreamVolume(streamType, target, AudioManager.FLAG_SHOW_UI)
        return ToolResult("set_volume", true, "Volume $label à $percent %", "Niveau $target / $max.")
    }

    private fun mediaControl(commandRaw: String): ToolResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return ToolResult("media_control", false, "Audio indisponible", "Impossible.")
        val (code, label) = when (normalize(commandRaw)) {
            "play", "lecture" -> KeyEvent.KEYCODE_MEDIA_PLAY to "Lecture"
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE to "Pause"
            "next", "suivant" -> KeyEvent.KEYCODE_MEDIA_NEXT to "Suivant"
            "previous", "precedent" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS to "Précédent"
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE to "Lecture / Pause"
        }
        val now = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0))
        return ToolResult("media_control", true, "Média : $label", "Commande envoyée.")
    }

    private fun setBrightness(percent: Int): ToolResult {
        if (percent !in 0..100) return ToolResult("set_brightness", false, "Valeur invalide", "Indiquez 0 à 100.")
        if (!Settings.System.canWrite(context)) {
            runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return ToolResult("set_brightness", false, "Autorisation requise", "Autorisez « Modifier les paramètres système ».", Manifest.permission.WRITE_SETTINGS)
        }
        val value = ((percent / 100f) * 255f).toInt().coerceIn(5, 255)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
        return ToolResult("set_brightness", true, "Luminosité à $percent %", "Réglage appliqué.")
    }

    private fun takePhoto(): ToolResult {
        val ok = runCatching { context.startActivity(Intent(MediaStore.ACTION_IMAGE_CAPTURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        return if (ok) ToolResult("take_photo", true, "Appareil photo ouvert", "Prêt à prendre une photo.")
        else ToolResult("take_photo", false, "Indisponible", "Aucune application photo trouvée.")
    }

    private fun shareText(text: String): ToolResult {
        if (text.isBlank()) return ToolResult("share_text", false, "Texte vide", "Indiquez un contenu.")
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        return when (val outcome = resolveAndLaunchAllowedIntent("share_text", intent)) {
            is IntentLaunchOutcome.Launched -> ToolResult("share_text", true, "Partagé via ${outcome.label}", text.take(80))
            is IntentLaunchOutcome.Failed -> outcome.result
            is IntentLaunchOutcome.NoHandler -> ToolResult("share_text", false, "Partage indisponible", "Aucune application compatible n'a été trouvée pour partager ce texte.")
        }
    }

    private fun readClipboard(): ToolResult {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ToolResult("read_clipboard", false, "Inaccessible", "Presse-papiers indisponible.")
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        return if (text.isBlank()) ToolResult("read_clipboard", true, "Presse-papiers vide", "Aucun texte copié.")
        else ToolResult("read_clipboard", true, "Presse-papiers lu", text.take(500))
    }

    private fun getBattery(): ToolResult {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        return if (pct >= 0) ToolResult("get_battery", true, "Batterie à $pct %", if (charging) "En charge." else "Sur batterie.")
        else ToolResult("get_battery", false, "Inconnu", "Impossible de lire le niveau.")
    }

    @SuppressLint("MissingPermission")
    private fun getLocation(): ToolResult {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return ToolResult("get_location", false, "Permission localisation manquante", "Accordez l'accès à la localisation.", Manifest.permission.ACCESS_COARSE_LOCATION)
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return ToolResult("get_location", false, "GPS inaccessible", "Service indisponible.")
        val loc = lm.getProviders(true).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        return if (loc != null) ToolResult("get_location", true, "Position obtenue", String.format(Locale.FRANCE, "Lat %.4f, Lon %.4f (±%d m)", loc.latitude, loc.longitude, loc.accuracy.toInt()))
        else ToolResult("get_location", false, "Aucune position récente", "Activez la localisation et réessayez.")
    }

    companion object {
        private val APP_SCOPED_ACCESSIBILITY_TOOLS = setOf(
            "read_screen", "tap", "long_press", "type_text", "scroll", "swipe"
        )

        fun normalize(input: String): String {
            val nfd = Normalizer.normalize(input.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
            return nfd.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        }

        fun levenshtein(a: String, b: String): Int {
            if (a == b) return 0
            if (a.isEmpty()) return b.length
            if (b.isEmpty()) return a.length
            val dp = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                var prev = dp[0]
                dp[0] = i
                for (j in 1..b.length) {
                    val temp = dp[j]
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                    prev = temp
                }
            }
            return dp[b.length]
        }
    }
}
