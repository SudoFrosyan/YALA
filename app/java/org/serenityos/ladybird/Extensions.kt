package org.serenityos.ladybird

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.text.format.DateUtils
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.TextView
import java.io.File

class ExtensionButton(val id: String, val name: String, val badge: String, val icon: Bitmap?)

class Extensions(private val browser: LadybirdActivity) {
    private var buttons = emptyList<ExtensionButton>()
    private var popup: ExtensionPopup? = null
    private val prompts = HashMap<Long, AlertDialog>()

    fun installedCount(): Int =
        File(browser.filesDir, "data/Ladybird/Extensions/Installed").list { _, name -> name.endsWith(".xpi") }?.size ?: 0

    fun actionsChanged(ids: Array<String>, names: Array<String>, badges: Array<String>, icons: Array<Any?>, widths: IntArray,
        heights: IntArray) {
        buttons = ids.indices.map { i ->
            val icon = (icons[i] as? IntArray)?.takeIf { widths[i] > 0 && heights[i] > 0 }
                ?.let { Bitmap.createBitmap(it, widths[i], heights[i], Bitmap.Config.ARGB_8888) }
            ExtensionButton(ids[i], names[i], badges[i], icon)
        }
    }

    fun showList() {
        var screen: Dialog? = null
        screen = browser.listScreen(browser.getString(R.string.extensions_title), {
            buttons.map { button ->
                Row(button.name, button.badge.ifBlank { browser.getString(R.string.open) }, open = {
                    screen?.dismiss()
                    click(button)
                }, remove = null)
            } + Row(browser.getString(R.string.extensions_manage), browser.getString(R.string.extensions_manage_about), open = {
                screen?.dismiss()
                browser.tabs.openInNewTab("about:extensions")
            }, remove = null)
        }, browser.getString(R.string.extensions_install), {
            screen?.dismiss()
            chooseFile()
        }, refreshMillis = 1000)
    }

    private fun click(button: ExtensionButton) {
        val view = browser.tabs.active?.readyImpl
        if (view == null)
            browser.toast(browser.getString(R.string.open_page_first))
        else
            LadybirdActivity.nativeExtensionActionClicked(view.viewId, button.id)
    }

    fun chooseFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        runCatching { browser.startActivityForResult(intent, PICK_FILE) }
    }

    fun install(uri: Uri) {
        Thread {
            val copy = runCatching {
                val directory = File(browser.cacheDir, "extensions").apply { mkdirs() }
                directory.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > DateUtils.HOUR_IN_MILLIS }
                    ?.forEach { it.delete() }
                val file = File(directory, "install-${System.currentTimeMillis()}.xpi")
                browser.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
                file
            }.getOrNull()
            browser.runOnUiThread {
                if (copy == null)
                    browser.toast(browser.getString(R.string.read_failed), long = true)
                else
                    LadybirdActivity.nativeInstallExtensionFromFile(copy.absolutePath)
            }
        }.start()
    }

    fun openPopup(viewId: Long, ownerViewId: Long, name: String, height: Int) {
        if (browser.tabs.active?.readyImpl?.viewId != ownerViewId) {
            LadybirdActivity.nativeExtensionPopupDismissed(viewId)
            return
        }
        popup?.dismiss()
        popup = ExtensionPopup(browser, viewId, name, height) { closed ->
            LadybirdActivity.nativeExtensionPopupDismissed(closed.viewId)
            if (popup === closed)
                popup = null
        }
    }

    fun resizePopup(viewId: Long, height: Int) {
        popup?.takeIf { it.viewId == viewId }?.resize(height)
    }

    fun showPopup(viewId: Long) {
        val shown = popup?.takeIf { it.viewId == viewId } ?: return
        shown.show()
        LadybirdActivity.nativeExtensionPopupDidShow(viewId)
    }

    fun closePopup(viewId: Long) {
        popup?.takeIf { it.viewId == viewId }?.dismiss()
    }

    fun prompt(requestId: Long, isInstall: Boolean, title: String, message: String) {
        var accepted = false
        prompts[requestId] = AlertDialog.Builder(browser)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(if (isInstall) R.string.extensions_add else R.string.extensions_allow) { _, _ -> accepted = true }
            .setNegativeButton(R.string.cancel, null)
            .setOnDismissListener {
                prompts.remove(requestId)
                LadybirdActivity.nativeAnswerConfirmation(requestId, accepted)
            }
            .show()
    }

    fun closePrompt(requestId: Long) {
        val dialog = prompts.remove(requestId) ?: return
        dialog.setOnDismissListener(null)
        dialog.dismiss()
    }

    fun notice(title: String, text: String) {
        AlertDialog.Builder(browser).setTitle(title).setMessage(text).setPositiveButton(R.string.ok, null).show()
    }

    companion object {
        const val PICK_FILE = 2
    }
}

class ExtensionPopup(
    private val activity: Activity,
    val viewId: Long,
    name: String,
    height: Int,
    private val onDismissed: (ExtensionPopup) -> Unit,
) {
    private val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_DayNight)
    private val webView = WebView(activity)
    private var dismissed = false

    init {
        val content = activity.layoutInflater.inflate(R.layout.extension_popup, null)
        content.findViewById<TextView>(R.id.title).text = name
        content.findViewById<FrameLayout>(R.id.page)
            .addView(webView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, pageHeight(height)))
        webView.client = PopupClient()
        webView.presize(activity.resources.displayMetrics.widthPixels, pageHeight(height))
        webView.initialize(false, viewId)
        webView.impl.setVisible(true)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(content)
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.window?.setGravity(Gravity.BOTTOM)
        dialog.setOnDismissListener { finish() }
    }

    private fun pageHeight(height: Int): Int {
        val maximum = (activity.resources.displayMetrics.heightPixels * 0.75f).toInt()
        return activity.dp(height).coerceIn(activity.dp(120), maximum)
    }

    fun resize(height: Int) {
        val params = webView.layoutParams ?: return
        params.height = pageHeight(height)
        webView.layoutParams = params
    }

    fun show() {
        if (!dismissed)
            dialog.show()
    }

    fun dismiss() {
        if (dialog.isShowing)
            dialog.dismiss()
        else
            finish()
    }

    private fun finish() {
        if (dismissed)
            return
        dismissed = true
        webView.dispose()
        onDismissed(this)
    }

    private inner class PopupClient : WebViewClient {
        override fun onLoadStart(url: String, isRedirect: Boolean) {}
        override fun onLoadFinish(url: String, isErrorPage: Boolean) {}
        override fun onUrlChange(url: String) {}
        override fun onTitleChange(title: String) {}
        override fun onFaviconChange(favicon: Bitmap) {}
        override fun onNavigationButtonsStateChanged(back: Boolean, forward: Boolean) {}
        override fun onThemeColorChange(color: Int) {}
        override fun onPullToRefresh(progress: Float) {}
        override fun onPullToRefreshEnd(refresh: Boolean) {}
        override fun onNewWebView(activate: Boolean, pageIndex: Long): String? = null
        override fun onCloseRequested() = dismiss()
        override fun onActivateRequested() {}
        override fun onContextMenu(kind: Int, url: String?, x: Int, y: Int, hasImage: Boolean) {}
        override fun onRequestAlert(message: String) {}
        override fun onRequestConfirm(message: String) {}
        override fun onRequestPrompt(message: String, default: String) {}
        override fun onRequestSelectDropdown(labels: Array<String>, ids: IntArray, enabled: BooleanArray, selectedIndex: Int) {}
        override fun onRequestFilePicker(types: Array<String>, multiple: Boolean) {}
        override fun onRequestColorPicker(color: Int) {}
        override fun onRequestDatePicker(type: String, value: String, minimum: String, maximum: String) {}
        override fun onRequestPermission(answerId: Long, permission: Int, origin: String, systemDenied: Boolean) {}
        override fun onCancelPermissionPrompt(answerId: Long) {}
        override fun onWithdrawQuestion(question: Int) {}
        override fun onRequestPasskeyChoice(answerId: Long, kind: Int, rpId: String, options: Array<String>) {}
        override fun onDismissPasskeyPrompt() {}
        override fun onWebContentCrashed() = dismiss()
        override fun onDiscardRequested() {}
        override fun onFindInPageResult(currentIndex: Int, totalMatches: Int) {}
        override fun onFullscreenWindow(enter: Boolean) {}
        override fun onFullScreenshot(requestId: Long, path: String?) {}
        override fun onSearchText(text: String) {}
        override fun onPageContent(requestId: Long, url: String?, manifestUrl: String?, title: String?, html: String?) {}
        override fun onTranslationStateChange(state: Tab.TranslationState) {}
    }
}
