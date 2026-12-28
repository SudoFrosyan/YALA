package org.serenityos.ladybird

import android.content.Context
import java.util.TimeZone

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var jit: Boolean
        get() = prefs.getBoolean("jit", true)
        set(value) = save("jit", value)

    var cpuPainting: Boolean
        get() = prefs.getBoolean("cpuPainting", false)
        set(value) = save("cpuPainting", value)

    var unsandboxedGpu: Boolean
        get() = prefs.getBoolean("unsandboxedGpu", false)
        set(value) = save("unsandboxedGpu", value)

    var webgl: Boolean
        get() = prefs.getBoolean("webgl", true)
        set(value) = save("webgl", value)

    var av1: Boolean
        get() = prefs.getBoolean("av1", false)
        set(value) = save("av1", value)

    var saveMemory: Boolean
        get() = prefs.getBoolean("saveMemory", false)
        set(value) = save("saveMemory", value)

    var debugLog: Boolean
        get() = prefs.getBoolean("debugLog", false)
        set(value) = save("debugLog", value)

    var devTools: Boolean
        get() = prefs.getBoolean("devTools", false)
        set(value) = save("devTools", value)

    var noiseCanvas: Boolean
        get() = prefs.getBoolean("noiseCanvas", true)
        set(value) = save("noiseCanvas", value)

    var noiseWebgl: Boolean
        get() = prefs.getBoolean("noiseWebgl", true)
        set(value) = save("noiseWebgl", value)

    var noiseMetrics: Boolean
        get() = prefs.getBoolean("noiseMetrics", true)
        set(value) = save("noiseMetrics", value)

    var noiseAudio: Boolean
        get() = prefs.getBoolean("noiseAudio", true)
        set(value) = save("noiseAudio", value)

    var hideGpu: Boolean
        get() = prefs.getBoolean("hideGpu", false)
        set(value) = save("hideGpu", value)

    var webrtc: WebRtc
        get() = WebRtc.entries.firstOrNull { it.name == prefs.getString("webrtc", null) } ?: WebRtc.HIDE_IP
        set(value) {
            prefs.edit().putString("webrtc", value.name).commit()
        }

    var stripTracking: Boolean
        get() = prefs.getBoolean("stripTracking", true)
        set(value) = save("stripTracking", value)

    var blockThirdPartyCookies: Boolean
        get() = prefs.getBoolean("blockThirdPartyCookies", true)
        set(value) = save("blockThirdPartyCookies", value)

    var httpsOnly: Boolean
        get() = prefs.getBoolean("httpsOnly", true)
        set(value) = save("httpsOnly", value)

    var randomUserAgent: Boolean
        get() = prefs.getBoolean("randomUserAgent", false)
        set(value) = save("randomUserAgent", value)

    var autoTimezone: Boolean
        get() = prefs.getBoolean("autoTimezone", false)
        set(value) = save("autoTimezone", value)

    var lastTimezone: String
        get() = prefs.getString("lastTimezone", "").orEmpty()
        set(value) {
            prefs.edit().putString("lastTimezone", value).commit()
        }

    var desktop: Boolean
        get() = prefs.getBoolean("desktop", false)
        set(value) = save("desktop", value)

    var hideFonts: Boolean
        get() = prefs.getBoolean("hideFonts", true)
        set(value) = save("hideFonts", value)

    var lock: Boolean
        get() = prefs.getBoolean("lock", false)
        set(value) = save("lock", value)

    var clearOnExit: ClearOnExit
        get() = ClearOnExit.entries.firstOrNull { it.name == prefs.getString("clearOnExit", null) } ?: ClearOnExit.OFF
        set(value) {
            prefs.edit().putString("clearOnExit", value.name).commit()
        }

    var keepSites: String
        get() = prefs.getString("keepSites", "").orEmpty()
        set(value) {
            prefs.edit().putString("keepSites", value).commit()
        }

    fun keptSites(): List<String> =
        keepSites.split(',', ' ', '\n').map { it.trim().lowercase().removePrefix("www.") }.filter { it.isNotEmpty() }

    var dns: String
        get() = prefs.getString("dns", "").orEmpty()
        set(value) {
            prefs.edit().putString("dns", value).commit()
        }

    var restarting: Boolean
        get() = prefs.getBoolean("restarting", false)
        set(value) = save("restarting", value)

    fun isHidden(menuItem: String) = prefs.getBoolean("hidden.$menuItem", false)

    fun setHidden(menuItem: String, hidden: Boolean) = save("hidden.$menuItem", hidden)

    fun permissionDefault(kind: SitePermission): PermissionDefault =
        PermissionDefault.entries.firstOrNull { it.name == prefs.getString("permission.${kind.key}", null) }
            ?: PermissionDefault.ASK

    fun setPermissionDefault(kind: SitePermission, value: PermissionDefault) {
        prefs.edit().putString("permission.${kind.key}", value.name).commit()
    }

    fun fingerprint(field: Fingerprint): String = prefs.getString("fp.${field.name}", "").orEmpty()

    fun setFingerprint(field: Fingerprint, value: String) {
        prefs.edit().putString("fp.${field.name}", value).commit()
    }

    private fun save(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).commit()
    }
}

enum class PermissionDefault(val title: Int) {
    ASK(R.string.default_ask),
    ALLOW(R.string.default_allow),
    DENY(R.string.default_deny),
}

enum class SitePermission(val key: String, val title: Int) {
    CAMERA("camera", R.string.camera),
    MICROPHONE("microphone", R.string.microphone),
    LOCATION("geolocation", R.string.location),
    NOTIFICATIONS("notifications", R.string.notifications),
}

enum class ClearOnExit(val title: Int) {
    OFF(R.string.clear_off),
    ALL(R.string.clear_all),
    EXCEPT(R.string.clear_except),
}

enum class WebRtc(val title: Int, val about: Int) {
    HIDE_IP(R.string.webrtc_hide_ip, R.string.webrtc_hide_ip_about),
    NORMAL(R.string.webrtc_normal, R.string.webrtc_normal_about),
    OFF(R.string.webrtc_off, R.string.webrtc_off_about),
}

enum class Fingerprint(val title: Int, val example: String, val accepts: (String) -> Boolean) {
    USER_AGENT(R.string.fp_user_agent, "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36",
        { isAscii(it) }),
    LANGUAGES(R.string.fp_languages, "en-US,en", { Regex("[A-Za-z0-9, -]+").matches(it) }),
    TIMEZONE(R.string.fp_timezone, "Europe/Berlin", { it in TimeZone.getAvailableIDs() }),
    CORES(R.string.fp_cores, "8", { (it.toIntOrNull() ?: 0) in 1..128 }),
    SCREEN(R.string.fp_screen, "412x915", { Regex("[1-9][0-9]{2,3}x[1-9][0-9]{2,3}").matches(it) }),
    GL_VENDOR(R.string.fp_gl_vendor, "Qualcomm", { isAscii(it) }),
    GL_RENDERER(R.string.fp_gl_renderer, "Adreno (TM) 650", { isAscii(it) }),
}

private fun isAscii(value: String) = value.all { it.code in 32..126 }
