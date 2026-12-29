package org.serenityos.ladybird

import android.app.Activity
import android.app.AlertDialog
import android.app.KeyguardManager
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import org.json.JSONArray
import java.io.File

class LadybirdActivity : Activity() {
    lateinit var store: Store
        private set
    lateinit var downloads: Downloads
        private set
    lateinit var settings: Settings
        private set
    lateinit var lock: AppLock
        private set
    private lateinit var config: EngineConfig
    val tabs = Tabs(this)
    val ui = BrowserUi(this)
    val menu = BrowserMenu(this)
    val extensions = Extensions(this)
    val transfers = EngineDownloads(this)
    private val device = DeviceAccess(this)
    val dialogs = PageDialogs(this)
    val permissions = PermissionPrompts(this)
    val links = ExternalLinks(this)
    val siteData = SiteData(this)
    private var started = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        current = this
        store = Store(this)
        downloads = Downloads(this)
        settings = Settings(this)
        config = EngineConfig(this, settings)
        lock = AppLock(this) { settings.lock && getSystemService(KeyguardManager::class.java).isDeviceSecure }
        val newSession = !environmentReady && !settings.restarting
        settings.restarting = false

        if (!startEngine()) {
            showReport(getString(R.string.engine_failed), finishAfter = true)
            return
        }
        started = true

        window.setDecorFitsSystemWindows(false)
        ui.build()
        if (newSession)
            siteData.clearForExit()
        tabs.restore()
        tabs.openInitial(intent)
    }

    private fun startEngine(): Boolean {
        val resources = File(filesDir, "Lagom")
        config.unpackResources(resources)
        SystemCertificates.waitForRefresh()
        if (!environmentReady) {
            environmentReady = true
            config.setUpEnvironment { name, value -> nativeSetEnvironment(name, value) }
        }

        if (isolated == null)
            isolated = IsolatedHelperService.Pool(applicationContext) { fd -> nativeAddIsolatedLauncher(fd) }
        isolated?.fill(extensions.installedCount())

        val downloadDir = File(cacheDir, "downloads").apply { mkdirs() }
        val certificates = File(filesDir, "cacert.pem")
        if (!initNativeCode(
                applicationInfo.nativeLibraryDir, resources.absolutePath, filesDir.absolutePath, cacheDir.absolutePath,
                downloadDir.absolutePath, certificates.absolutePath, "Ladybird", timer, isNight))
            return false
        SystemCertificates.refreshInBackground(certificates)
        config.applySettings { nativeUpdateSettings(it) }
        nativeSetUpgradesToHttps(settings.httpsOnly)
        setDarkMode(isNight)
        WebViewImplementation.setMobileUserAgent(!settings.desktop)
        return true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (started && !device.handleClick(intent))
            tabs.openFromIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        if (!started)
            return
        isolated?.setOnScreen(true)
        lock.onStart()
        if (lock.isLocked)
            tabs.dismissList()
    }

    override fun onResume() {
        super.onResume()
        if (!started)
            return
        lock.protectWindow(window)
        tabs.active?.readyImpl?.setVisible(true)
        device.refreshLocation()
    }

    override fun onPause() {
        super.onPause()
        if (started)
            tabs.save()
    }

    override fun onStop() {
        super.onStop()
        if (!started)
            return
        isolated?.setOnScreen(false)
        tabs.dismissUndo()
        lock.onStop()
        nativePauseAllMedia(false)
        tabs.active?.readyImpl?.setVisible(false)
        val log = File(cacheDir, "ladybird.log")
        if (log.length() > 8L * 1024 * 1024)
            runCatching { java.io.RandomAccessFile(log, "rw").use { it.setLength(0) } }
    }

    override fun onDestroy() {
        permissions.cancelAll()
        if (current === this)
            current = null
        if (started) {
            lock.onDestroy()
            tabs.releaseAll()
            WebViewImplementation.clearPrivateBrowsingData()
        }
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!started)
            return
        setDarkMode(isNight)
        tabs.active?.view?.let { ui.detach(it) }
        ui.build()
        tabs.active?.let { tabs.show(it) }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!started) {
            finish()
            return
        }
        val tab = tabs.active
        val opener = tab?.opener
        when {
            ui.fullscreenTab != null -> ui.leaveFullscreen(byUser = true)
            ui.findBar.isOpen -> ui.findBar.close()
            ui.isEditing -> ui.stopEditing()
            tab?.view != null && tab.canGoBack -> tab.view?.impl?.traverseHistory(-1)
            tab != null && opener != null && opener in tabs.all -> tabs.close(tab)
            else -> moveTaskToBack(true)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == Extensions.PICK_FILE)
            data?.data?.takeIf { resultCode == RESULT_OK }?.let { extensions.install(it) }
        else if (requestCode == PageDialogs.PICK_FILES)
            dialogs.onFilesPicked(resultCode, data)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        this.permissions.onResult(requestCode, grantResults)
    }

    fun restart() {
        tabs.save()
        settings.restarting = true
        startActivity(Intent(this, LadybirdActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        Runtime.getRuntime().exit(0)
    }

    class Decision(val origin: String, val permission: String, val value: String)

    fun sitePermissionDecisions(): List<Decision> = runCatching {
        val array = JSONArray(nativeSitePermissionDecisions())
        (0 until array.length()).map { index ->
            val entry = array.getJSONObject(index)
            Decision(entry.getString("origin"), entry.getString("permission"), entry.getString("decision"))
        }
    }.getOrDefault(emptyList())

    fun setSitePermission(origin: String, permission: String, decision: String) =
        nativeSetSitePermissionDecision(origin, permission, decision)

    fun exportCookies(file: File) = nativeSetSitePermissionDecision(file.absolutePath, "export-cookies", "")

    fun importCookies(file: File) = nativeSetSitePermissionDecision(file.absolutePath, "import-cookies", "")

    fun clearCookiesExcept(sites: List<String>) =
        nativeSetSitePermissionDecision(sites.joinToString(","), "clear-cookies-except", "")

    fun clearBrowsingData() = nativeClearBrowsingData(0L, true, true, true)

    fun clearCache() = nativeClearBrowsingData(0L, true, true, false)

    private fun scheduleEventLoop() {
        mainExecutor.execute { execMainEventLoop() }
    }

    private fun openUrlInNewTabFromHub(url: String, activate: Boolean, isPrivate: Boolean) {
        tabs.openFromEngine(url, activate, isPrivate)
    }

    private fun setClipboardText(text: String) {
        copyText(text)
    }

    private fun clipboardText(): String {
        val clip = getSystemService(ClipboardManager::class.java).primaryClip ?: return ""
        if (clip.itemCount == 0)
            return ""
        return clip.getItemAt(0).coerceToText(this)?.toString() ?: ""
    }

    private fun preferredLanguages(): Array<String> {
        val locales = resources.configuration.locales
        return Array(locales.size()) { locales[it].toLanguageTag() }
    }

    private fun onIsolatedLauncherTaken() {
        isolated?.taken()
    }

    private fun onDownloadChanged(id: Long, url: String, destination: String, status: Int, downloaded: Long, total: Long,
        isPrivate: Boolean, error: String?) {
        transfers.changed(id, destination, status, downloaded, total)
    }

    private fun onResolveExternalUrl(requestId: Long, url: String) {
        nativeExternalUrlHandlerResolved(requestId, links.resolve(url), getString(R.string.external_app))
    }

    private fun onLaunchExternalUrl(handler: Long, requestId: Long, url: String) {
        nativeExternalUrlLaunched(requestId, links.launch(handler, url))
    }

    private fun onReleaseExternalUrlHandler(handler: Long) = links.release(handler)

    private fun onConfirmExternalUrl(requestId: Long, url: String, initiator: String, applicationName: String,
        isPrivate: Boolean) {
        var accepted = false
        AlertDialog.Builder(this)
            .setTitle(R.string.open_in_app_question)
            .setMessage(url.take(200))
            .setPositiveButton(R.string.open) { _, _ -> accepted = true }
            .setNegativeButton(R.string.cancel, null)
            .setOnDismissListener { nativeAnswerConfirmation(requestId, accepted) }
            .show()
    }

    private fun locationAuthorization(): Int = device.locationAuthorization

    private fun onGeolocationRequest(kind: Int, id: Long) = device.locationRequest(kind, id)

    private fun captureAuthorization(device: Int): Int = this.device.captureAuthorization(device)

    private fun onCaptureAuthorizationRequest(requestId: Long, device: Int) = this.device.requestCapture(requestId, device)

    private fun onShowNotification(id: Long, replaces: Long, title: String, body: String, attribution: String, silent: Int,
        renotify: Boolean, pixels: IntArray?, width: Int, height: Int) {
        val icon = pixels?.let { Bitmap.createBitmap(it, width, height, Bitmap.Config.ARGB_8888) }
        device.showNotification(id, replaces, title, body, attribution, silent == 1, renotify, icon)
    }

    private fun onCloseNotification(id: Long) = device.closeNotification(id)

    private fun onExtensionActionsChanged(ids: Array<String>, names: Array<String>, badges: Array<String>, enabled: BooleanArray,
        hasOptions: BooleanArray, runsInIncognito: BooleanArray, icons: Array<Any?>, widths: IntArray, heights: IntArray,
        hasLoadedExtensions: Boolean) {
        extensions.actionsChanged(ids, names, badges, icons, widths, heights)
    }

    private fun onExtensionPopupOpen(viewId: Long, ownerViewId: Long, name: String, width: Int, height: Int) =
        extensions.openPopup(viewId, ownerViewId, name, height)

    private fun onExtensionPopupResize(viewId: Long, width: Int, height: Int) = extensions.resizePopup(viewId, height)

    private fun onExtensionPopupShow(viewId: Long) = extensions.showPopup(viewId)

    private fun onExtensionPopupClose(viewId: Long) = extensions.closePopup(viewId)

    private fun onExtensionPrompt(requestId: Long, isInstall: Boolean, title: String, message: String) =
        extensions.prompt(requestId, isInstall, title, message)

    private fun onExtensionPromptClose(requestId: Long) = extensions.closePrompt(requestId)

    private fun onExtensionNotice(title: String, text: String) = extensions.notice(title, text)

    private fun onChooseExtensionToInstall() = extensions.chooseFile()

    private fun onWindowRequest(requestId: Long, kind: Int, viewId: Long) {
        val tab = tabs.all.firstOrNull { it.readyImpl?.viewId == viewId }
        if (kind == WINDOW_REQUEST_REMOVE_TAB && tab != null) {
            window.decorView.post {
                val closes = tab.readyImpl?.confirmExtensionClose() == true
                if (closes)
                    tabs.close(tab)
                nativeWindowRequestDone(requestId, if (closes) null else getString(R.string.action_unsupported))
            }
        } else if (kind == WINDOW_REQUEST_ACTIVATE_TAB && tab != null) {
            tabs.show(tab)
            nativeWindowRequestDone(requestId, null)
        } else {
            nativeWindowRequestDone(requestId, getString(R.string.action_unsupported))
        }
    }

    private fun onPasskeyVerifyUser(verificationId: Long, action: String) {
        nativePasskeyUserVerified(verificationId, false)
    }

    private fun hasTranslator(): Boolean = false
    private fun onPasskeyCancelUserVerification(verificationId: Long) {}
    private fun onPasskeysSave(credentialsJson: ByteArray) {}
    private fun onCopiedImage(png: ByteArray) {}
    private fun onMediaPlayingChanged(isAnyPlaying: Boolean) {}
    private fun onMediaSessionChanged(hasSession: Boolean, title: String?, artist: String?, album: String?, artwork: IntArray?,
        artworkWidth: Int, artworkHeight: Int, playing: Boolean, durationMs: Long, positionMs: Long, rate: Float, actions: Int) {}
    private fun onUpgradedToHttps(host: String, isPrivate: Boolean) {}
    private fun onMakeDefaultBrowserRequest(requestId: Long) = nativeDefaultBrowserMakeDefaultFinished(requestId, true)
    private fun onTranslatorDetectLanguage(requestId: Long, text: String, hint: String) {}
    private fun onTranslatorTargetLanguages(requestId: Long, source: String, languages: Array<String>) {}
    private fun onTranslatorCreateSession(sessionId: Long, source: String, target: String) {}
    private fun onTranslatorCloseSession(sessionId: Long) {}
    private fun onTranslatorTranslate(requestId: Long, sessionId: Long, texts: Array<String>, tokens: IntArray, keepAsIs: BooleanArray) {}
    private fun onTranslatorOpenSettings() {}

    private external fun initNativeCode(
        nativeLibraryDir: String, resourceDir: String, dataDir: String, cacheDir: String, downloadsDir: String,
        certificatesPath: String, tag: String, timerService: TimerExecutorService, darkMode: Boolean
    ): Boolean

    private external fun execMainEventLoop()
    private external fun setDarkMode(dark: Boolean)
    private external fun nativeUpdateSettings(changes: String)
    private external fun nativeSetSitePermissionDecision(origin: String, permission: String, decision: String)
    private external fun nativeSitePermissionDecisions(): String
    external fun nativeGeolocationAuthorizationChanged(authorization: Int)
    external fun nativeGeolocationPosition(id: Long, values: DoubleArray)
    external fun nativeNotificationEvent(id: Long, event: Int)
    private external fun nativeClearBrowsingData(sinceMilliseconds: Long, history: Boolean, cachedFiles: Boolean, siteData: Boolean)
    private external fun nativePauseAllMedia(resumeLater: Boolean)
    external fun nativeResumeDownload(id: Long)
    external fun nativeCancelDownload(id: Long)
    private external fun nativeSetUpgradesToHttps(upgrades: Boolean)
    external fun nativeGeolocationError(id: Long, type: Int, message: String)
    external fun nativeCaptureAuthorizationChanged(device: Int, authorization: Int)
    external fun nativeCaptureRequestAnswered(requestId: Long, authorization: Int)
    private external fun nativeDefaultBrowserMakeDefaultFinished(requestId: Long, failed: Boolean)

    companion object {
        private const val WINDOW_REQUEST_ACTIVATE_TAB = 1
        private const val WINDOW_REQUEST_REMOVE_TAB = 6

        init {
            System.loadLibrary("ladybird")
        }

        private val timer = TimerExecutorService()
        private var isolated: IsolatedHelperService.Pool? = null
        private var environmentReady = false

        var current: LadybirdActivity? = null
            private set

        private external fun nativeSetEnvironment(name: String, value: String?)

        @JvmStatic private external fun nativeAddIsolatedLauncher(fd: Int)
        @JvmStatic external fun nativeReportWindow(windowKey: Long, isPrivate: Boolean, isFocused: Boolean,
            isClosing: Boolean, viewIds: LongArray, currentIndex: Int, width: Int, height: Int)
        @JvmStatic private external fun nativeWindowRequestDone(requestId: Long, error: String?)
        @JvmStatic external fun nativeExtensionActionClicked(ownerViewId: Long, extensionId: String)
        @JvmStatic external fun nativeExtensionPopupDidShow(viewId: Long)
        @JvmStatic external fun nativeExtensionPopupDismissed(viewId: Long)
        @JvmStatic external fun nativeInstallExtensionFromFile(path: String)
        @JvmStatic external fun nativeAnswerConfirmation(requestId: Long, accepted: Boolean)
        @JvmStatic private external fun nativeExternalUrlHandlerResolved(requestId: Long, handler: Long, applicationName: String)
        @JvmStatic private external fun nativeExternalUrlLaunched(requestId: Long, launched: Boolean)
        @JvmStatic private external fun nativePasskeyUserVerified(verificationId: Long, verified: Boolean)
    }
}
