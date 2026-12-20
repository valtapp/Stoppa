package fr.valtapp.stoppa.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import fr.valtapp.stoppa.data.StoppaStore
import fr.valtapp.stoppa.engine.BlockEngine
import fr.valtapp.stoppa.engine.Prefs
import fr.valtapp.stoppa.engine.SiteRules
import android.os.Handler
import android.os.Looper

/**
 * Service d'accessibilité : observe quelle application est au premier plan,
 * lit l'adresse dans les navigateurs et affiche l'écran de blocage si nécessaire.
 */
class StoppaAccessibilityService : AccessibilityService() {

    private var overlay: BlockOverlay? = null
    private val handler = Handler(Looper.getMainLooper())
    private var lastPkg: String? = null
    private var lastEvaluation = 0L
    private var blockedPkg: String? = null
    private var lastPage: BlockEngine.PageInfo? = null
    private var lastPagePkg: String? = null

    private val debounce = Runnable {
        try {
            evaluateCurrent()
        } catch (_: Exception) {
        }
    }

    /** Vérification régulière pendant l'utilisation, pour bloquer dès que le temps d'affilé est atteint. */
    private val periodicCheck = object : Runnable {
        override fun run() {
            try {
                if (lastPkg != null && overlay?.visible() != true) evaluateCurrent(force = true, reusePage = true)
            } catch (_: Exception) {
            } finally {
                handler.postDelayed(this, 2000)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        overlay = BlockOverlay(this) { performGlobalAction(GLOBAL_ACTION_HOME) }.also { ov ->
            ov.onTick = { if (ov.visible()) evaluateCurrent(force = true) }
        }
        StoppaMonitorService.start(this)
        handler.removeCallbacks(periodicCheck)
        handler.postDelayed(periodicCheck, 2000)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                lastPkg = pkg
                handler.removeCallbacks(debounce)
                handler.postDelayed(debounce, 90)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (pkg == lastPkg) {
                    handler.removeCallbacks(debounce)
                    handler.postDelayed(debounce, 220)
                }
            }
        }
    }

    private fun evaluateCurrent(force: Boolean = false, reusePage: Boolean = false) {
        val pkg = lastPkg ?: return
        if (pkg == packageName) return
        val now = System.currentTimeMillis()
        if (!force && now - lastEvaluation < 150) return
        lastEvaluation = now

        val ov = overlay ?: return
        // Quand l'écran de blocage est affiché, il est au premier plan : on réutilise la page
        // déjà lue pour ne pas prendre le texte de Stoppa pour celui du navigateur.
        val overlayShowing = ov.visible() && blockedPkg == pkg
        val page: BlockEngine.PageInfo? = when {
            overlayShowing -> lastPage
            BlockEngine.isBrowser(this, pkg) -> {
                if (reusePage && lastPagePkg == pkg) {
                    lastPage
                } else {
                    readPage().also {
                        lastPage = it
                        lastPagePkg = pkg
                    }
                }
            }
            else -> null.also {
                lastPage = null
                lastPagePkg = null
            }
        }
        val decision = try {
            BlockEngine.evaluate(this, pkg, page, now)
        } catch (_: Exception) {
            return
        }

        if (decision.blocked) {
            // Un seul événement par blocage continu, pour que le compteur soit juste.
            val isNewBlock = blockedPkg != pkg
            ov.show(decision)
            blockedPkg = pkg
            if (isNewBlock) {
                try {
                    StoppaStore.get(this).logEvent(pkg, decision.title.ifEmpty { "Appli bloquée" }, decision.reason)
                } catch (_: Exception) {
                }
            }
        } else {
            if (blockedPkg != null || ov.visible()) {
                ov.hide()
                blockedPkg = null
            }
        }
    }

    /** Lit l'adresse et le titre de la page affichée dans le navigateur. */
    private fun readPage(): BlockEngine.PageInfo? {
        val root = try {
            rootInActiveWindow
        } catch (e: Exception) {
            null
        } ?: return null
        var url: String? = null
        var explicitTitle: String? = null
        val texts = ArrayList<String>()
        var visited = 0

        fun visit(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 22 || visited > 180) return
            visited++
            val id = node.viewIdResourceName?.lowercase()
            val txt = node.text?.toString()?.trim()
            if (id != null && !txt.isNullOrEmpty()) {
                if (url == null && (id.contains("url_bar") || id.contains("url_view") || id.contains("address_bar") ||
                        id.contains("toolbar_url") || id.contains("location_bar") || id.contains("omnibox") ||
                        id.contains("search_or_url") || id.contains("url_text"))
                ) {
                    url = txt
                }
                if (explicitTitle == null && (id.endsWith(":id/title") || id.contains("page_title") || id.contains("site_title"))) {
                    explicitTitle = txt
                }
            }
            if (url == null && !txt.isNullOrEmpty() && txt.length < 300 && !txt.contains(' ') && txt != "localhost") {
                val looksLikeUrl = txt.contains("://") || txt.startsWith("www.") ||
                    (txt.contains('.') && SiteRules.hostFrom(txt) != null)
                if (looksLikeUrl && !txt.contains('@')) url = txt
            }
            if (!txt.isNullOrEmpty() && texts.size < 30) texts.add(txt)
            val count = node.childCount
            for (i in 0 until count) {
                val child = try {
                    node.getChild(i)
                } catch (e: Exception) {
                    null
                }
                visit(child, depth + 1)
            }
        }

        try {
            visit(root, 0)
        } catch (_: Exception) {
        }

        if (url == null && explicitTitle == null && texts.isEmpty()) return null
        val title = explicitTitle ?: texts.take(8).joinToString(" · ").take(400)
        return BlockEngine.PageInfo(url, title)
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        handler.removeCallbacksAndMessages(null)
        overlay?.destroy()
        overlay = null
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        overlay?.destroy()
        overlay = null
        if (instance === this) instance = null
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        @Volatile
        var instance: StoppaAccessibilityService? = null
            private set

        /** Referme l'écran de blocage (appelé quand une session s'arrête). */
        fun dismissBlock() {
            instance?.let {
                it.overlay?.hide()
                it.blockedPkg = null
            }
        }

        /** Relance une vérification immédiate de l'écran affiché. */
        fun refresh() {
            instance?.let {
                it.handler.post { it.evaluateCurrent(force = true) }
            }
        }
    }
}
