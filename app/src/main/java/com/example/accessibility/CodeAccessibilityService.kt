package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Service d'accessibilité « Contrôle de Code » (désactivé par défaut).
 * Sécurité stricte : ne lit et ne saisit JAMAIS dans un champ mot de passe, code PIN ou carte bancaire.
 */
class CodeAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Lecture uniquement à la demande explicite de l'utilisateur ou en mode agent actif.
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun readScreenSummary(maxItems: Int = 60): String {
        val root = rootInActiveWindow ?: return "Écran inaccessible (application protégée ou écran verrouillé)."
        val pkg = root.packageName?.toString().orEmpty()
        val lines = mutableListOf<String>()
        lines.add("app=$pkg")
        collectNodes(root, lines, maxItems)
        return lines.joinToString("\n")
    }

    private fun collectNodes(node: AccessibilityNodeInfo?, out: MutableList<String>, maxItems: Int) {
        if (node == null || out.size >= maxItems) return
        // Protection absolue des champs sensibles
        if (isSensitiveNode(node)) {
            out.add("[champ_sensible_masqué]")
            return
        }
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val id = node.viewIdResourceName?.substringAfter(":id/").orEmpty()
        val clickable = node.isClickable
        if (text.isNotEmpty() || desc.isNotEmpty() || (clickable && id.isNotEmpty())) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val label = buildString {
                if (text.isNotEmpty()) append("«${text.take(80)}»")
                if (desc.isNotEmpty()) append(if (isNotEmpty()) " " else "").append("desc=«${desc.take(60)}»")
                if (id.isNotEmpty()) append(" id=$id")
                if (clickable) append(" [cliquable]")
                if (node.isEditable) append(" [saisie]")
                append(" (${rect.centerX()},${rect.centerY()})")
            }
            out.add(label)
        }
        for (i in 0 until node.childCount) {
            collectNodes(node.getChild(i), out, maxItems)
            if (out.size >= maxItems) break
        }
    }

    fun tapByQuery(query: String, x: Float = -1f, y: Float = -1f): Pair<Boolean, String> {
        val root = rootInActiveWindow
        if (root != null && query.isNotBlank()) {
            val node = findNode(root, query.trim(), needClickable = false)
            if (node != null) {
                if (isSensitiveNode(node)) return false to "Refus de toucher un champ sensible."
                val target = findClickableAncestor(node) ?: node
                if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true to "Appuyé sur « $query »."
                }
                val r = Rect()
                target.getBoundsInScreen(r)
                val dispatched = dispatchTapGesture(r.centerX().toFloat(), r.centerY().toFloat())
                return dispatched to if (dispatched) "Touché aux coordonnées de « $query »." else "Impossible de simuler l'appui."
            }
        }
        if (x >= 0f && y >= 0f) {
            val ok = dispatchTapGesture(x, y)
            return ok to if (ok) "Touché en (${x.toInt()}, ${y.toInt()})." else "Échec du geste d'appui."
        }
        return false to "Élément « $query » introuvable à l'écran."
    }

    fun longPressByQuery(query: String, x: Float = -1f, y: Float = -1f): Pair<Boolean, String> {
        val root = rootInActiveWindow
        if (root != null && query.isNotBlank()) {
            val node = findNode(root, query.trim(), needClickable = false)
            if (node != null) {
                if (isSensitiveNode(node)) return false to "Refus d'appui long sur un champ sensible."
                if (node.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) {
                    return true to "Appui long sur « $query »."
                }
                val r = Rect()
                node.getBoundsInScreen(r)
                val ok = dispatchTapGesture(r.centerX().toFloat(), r.centerY().toFloat(), 700L)
                return ok to if (ok) "Appui long simulé sur « $query »." else "Échec de l'appui long."
            }
        }
        if (x >= 0f && y >= 0f) {
            val ok = dispatchTapGesture(x, y, 700L)
            return ok to if (ok) "Appui long en (${x.toInt()}, ${y.toInt()})." else "Échec du geste."
        }
        return false to "Élément « $query » introuvable."
    }

    fun typeText(text: String, targetQuery: String = ""): Pair<Boolean, String> {
        val root = rootInActiveWindow ?: return false to "Écran inaccessible."
        val target = if (targetQuery.isNotBlank()) {
            findNode(root, targetQuery, needClickable = false)
        } else {
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findFirstEditable(root)
        } ?: return false to "Aucun champ de saisie trouvé à l'écran."

        if (isSensitiveNode(target)) {
            return false to "Sécurité : Code ne saisit jamais de mot de passe, code PIN ou numéro de carte."
        }

        val bundle = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, bundle)
        return ok to if (ok) "Texte saisi dans le champ." else "Impossible de saisir le texte dans ce champ."
    }

    fun scrollDirection(direction: String): Pair<Boolean, String> {
        val dir = direction.trim().lowercase(Locale.ROOT)
        val dm = resources.displayMetrics
        val cx = dm.widthPixels * 0.5f
        val cy = dm.heightPixels * 0.5f
        val (x1, y1, x2, y2) = when (dir) {
            "up", "haut" -> listOf(cx, dm.heightPixels * 0.30f, cx, dm.heightPixels * 0.78f)
            "left", "gauche" -> listOf(dm.widthPixels * 0.22f, cy, dm.widthPixels * 0.80f, cy)
            "right", "droite" -> listOf(dm.widthPixels * 0.80f, cy, dm.widthPixels * 0.22f, cy)
            else -> listOf(cx, dm.heightPixels * 0.78f, cx, dm.heightPixels * 0.26f)
        }
        val ok = dispatchSwipeGesture(x1, y1, x2, y2, 320L)
        return ok to if (ok) "Défilement $dir effectué." else "Impossible de faire défiler l'écran."
    }

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 320L): Pair<Boolean, String> {
        val ok = dispatchSwipeGesture(x1, y1, x2, y2, durationMs.coerceIn(80L, 1500L))
        return ok to if (ok) "Balayage effectué." else "Échec du balayage."
    }

    fun globalNav(action: Int, label: String): Pair<Boolean, String> {
        val ok = performGlobalAction(action)
        return ok to if (ok) "$label effectué." else "Action $label refusée."
    }

    suspend fun waitForText(expected: String, timeoutMs: Long = 5000L): Pair<Boolean, String> {
        val deadline = System.currentTimeMillis() + timeoutMs.coerceIn(500L, 15000L)
        while (System.currentTimeMillis() < deadline) {
            val screen = readScreenSummary(80)
            if (screen.contains(expected, ignoreCase = true)) {
                return true to "Texte « $expected » détecté à l'écran."
            }
            delay(400L)
        }
        return false to "Délai dépassé : « $expected » n'est pas apparu."
    }

    suspend fun takeScreenshotToCache(): Pair<Boolean, String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return false to "La capture d'écran via accessibilité nécessite Android 11 ou supérieur."
        }
        return suspendCancellableCoroutine { cont ->
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        val savedPath = runCatching {
                            val hw = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                            val soft = hw?.copy(Bitmap.Config.ARGB_8888, false)
                            result.hardwareBuffer.close()
                            if (soft == null) return@runCatching null
                            val file = File(cacheDir, "code_screen_capture.jpg")
                            FileOutputStream(file).use { out ->
                                soft.compress(Bitmap.CompressFormat.JPEG, 78, out)
                            }
                            soft.recycle()
                            file.absolutePath
                        }.getOrNull()
                        if (savedPath != null) cont.resume(true to savedPath)
                        else cont.resume(false to "Impossible d'enregistrer la capture d'écran.")
                    }

                    override fun onFailure(errorCode: Int) {
                        cont.resume(false to "Capture d'écran impossible (code $errorCode).")
                    }
                }
            )
        }
    }

    private fun dispatchTapGesture(x: Float, y: Float, durationMs: Long = 60L): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun dispatchSwipeGesture(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun findNode(node: AccessibilityNodeInfo?, query: String, needClickable: Boolean): AccessibilityNodeInfo? {
        if (node == null) return null
        val q = query.lowercase(Locale.ROOT)
        val text = node.text?.toString()?.lowercase(Locale.ROOT).orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase(Locale.ROOT).orEmpty()
        val id = node.viewIdResourceName?.lowercase(Locale.ROOT).orEmpty()
        val matches = text.contains(q) || desc.contains(q) || id.endsWith(":id/$q") || id == q
        if (matches && (!needClickable || node.isClickable)) return node
        for (i in 0 until node.childCount) {
            val found = findNode(node.getChild(i), query, needClickable)
            if (found != null) return found
        }
        return null
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && !isSensitiveNode(node)) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditable(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = node
        repeat(4) {
            if (cur == null) return null
            if (cur!!.isClickable) return cur
            cur = cur?.parent
        }
        return null
    }

    companion object {
        @Volatile
        var instance: CodeAccessibilityService? = null
            private set

        fun isEnabled(): Boolean = instance != null

        fun isSensitiveNode(node: AccessibilityNodeInfo): Boolean {
            if (node.isPassword) return true
            val hint = node.hintText?.toString().orEmpty()
            val id = node.viewIdResourceName.orEmpty()
            val desc = node.contentDescription?.toString().orEmpty()
            return isSensitiveFieldHint("$hint $id $desc")
        }

        /** Règle testable : bloque les mots de passe, codes PIN, codes SMS/OTP et cartes bancaires. */
        fun isSensitiveFieldHint(combined: String): Boolean {
            val lower = combined.lowercase(Locale.ROOT)
            val keywords = listOf(
                "password", "mot de passe", "passwd", "pin", "code secret",
                "otp", "verification code", "code sms", "card number",
                "numéro de carte", "cvv", "cvc", "iban"
            )
            return keywords.any { lower.contains(it) }
        }
    }
}
