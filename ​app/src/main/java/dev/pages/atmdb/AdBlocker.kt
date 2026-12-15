package dev.pages.atmdb

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

object AdBlocker {

    private val blockedHosts = ConcurrentHashMap.newKeySet<String>()

    // Never block your own site, TMDB metadata/images, or core CDNs
    private val safeHosts = setOf(
        "atmdb.pages.dev",
        "tmdb.org",
        "themoviedb.org",
        "cdnjs.cloudflare.com",
        "fonts.googleapis.com",
        "fonts.gstatic.com"
    )

    // Built-in list targeting popunder, banner, and streaming embed ad networks
    private val builtInAdHosts = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "adservice.google.com", "pagead2.googlesyndication.com",
        "popads.net", "popcash.net", "propellerads.com", "propellerclick.com",
        "adsterra.com", "highperformanceformat.com", "topcreativeformat.com",
        "effectivegatecpm.com", "profitablegatecpm.com", "monetag.com",
        "exoclick.com", "exosrv.com", "realsrv.com", "juicyads.com",
        "trafficjunky.net", "hilltopads.net", "hilltopads.com",
        "clickadu.com", "onclicka.com", "ad-maven.com", "admaven.com",
        "a-ads.com", "mgid.com", "taboola.com", "outbrain.com",
        "adnxs.com", "rubiconproject.com", "pubmatic.com", "criteo.com",
        "histats.com", "amung.us", "acscdn.com", "acint.net",
        "alwingulla.com", "bet365.com", "1xbet.com", "mc.yandex.ru",
        "pushame.com", "notifpush.com", "twinrdsrv.com", "tsyndicate.com",
        "chaturbate.com", "stripchat.com", "bongacams.com", "livejasmin.com"
    )

    // URL path/keyword patterns commonly used by rotating ad domains
    private val adUrlKeywords = listOf(
        "/popunder", "/popup.js", "/adserver", "/vast.xml", "/vpaid",
        "doubleclick", "googlesyndication", "popads", "adsterra",
        "propellerads", "exoclick", "monetag", "hilltopads", "clickadu",
        "pagead/js", "adsense", "banner_ad", "preroll"
    )

    fun init(context: Context) {
        blockedHosts.addAll(builtInAdHosts)
        val cacheFile = File(context.filesDir, "adblock_hosts.txt")

        // Load cached list immediately if it exists
        if (cacheFile.exists()) {
            thread { loadHostsFromText(cacheFile.readText()) }
        }

        // Refresh list in background (3,500+ ad/tracking servers)
        thread {
            try {
                val listUrl = "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=plain&showintro=0&mimetype=plaintext"
                val content = URL(listUrl).readText()
                if (content.length > 1000) {
                    cacheFile.writeText(content)
                    loadHostsFromText(content)
                }
            } catch (_: Exception) {
                // Fallback silently to built-in + cached list
            }
        }
    }

    private fun loadHostsFromText(text: String) {
        text.lineSequence()
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .forEach { blockedHosts.add(it) }
    }

    fun isAd(url: String): Boolean {
        val uri = try { Uri.parse(url) } catch (_: Exception) { return false }
        val host = uri.host?.lowercase() ?: return false

        // Always allow safelisted domains
        if (safeHosts.any { host == it || host.endsWith(".$it") }) {
            return false
        }

        // Check host and all parent domains (e.g., sub.ads.net -> ads.net)
        var currentHost = host
        while (currentHost.contains(".")) {
            if (blockedHosts.contains(currentHost)) return true
            currentHost = currentHost.substringAfter(".")
        }

        // Check rotating ad URL patterns
        val lowerUrl = url.lowercase()
        return adUrlKeywords.any { lowerUrl.contains(it) }
    }

    fun createEmptyResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            ByteArrayInputStream(ByteArray(0))
        )
    }
}
