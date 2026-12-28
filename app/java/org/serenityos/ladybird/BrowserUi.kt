package org.serenityos.ladybird

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView

class BrowserUi(private val browser: LadybirdActivity) {
    private lateinit var content: FrameLayout
    private lateinit var crashed: View
    private lateinit var progress: ProgressBar
    private lateinit var arrow: PullArrow
    private lateinit var bar: View
    private lateinit var address: EditText
    private lateinit var counter: TextView
    private lateinit var menu: View
    lateinit var findBar: FindBar
        private set
    private lateinit var suggestions: Suggestions
    var fullscreenTab: Tab? = null
        private set

    val pageWidth: Int get() = content.width
    val pageHeight: Int get() = content.height
    val isEditing: Boolean get() = address.hasFocus()

    fun build() {
        browser.setContentView(R.layout.browser)
        content = browser.findViewById(R.id.content)
        crashed = browser.findViewById(R.id.crashed)
        progress = browser.findViewById(R.id.progress)
        arrow = browser.findViewById(R.id.pull)
        bar = browser.findViewById(R.id.bar)
        address = browser.findViewById(R.id.address)
        counter = browser.findViewById(R.id.counter)
        menu = browser.findViewById(R.id.menu)

        suggestions = Suggestions(browser, address) { url ->
            stopEditing()
            browser.tabs.openHere(url)
        }
        address.setOnFocusChangeListener { _, focused -> editing(focused) }
        address.setOnEditorActionListener { _, action, event -> submit(action, event) }
        counter.setOnClickListener {
            stopEditing()
            browser.tabs.showList()
        }
        menu.setOnClickListener { browser.menu.show(menu) }
        crashed.setOnClickListener { browser.tabs.reloadCrashed() }
        findBar = FindBar(browser, { browser.tabs.active?.readyImpl }) {
            bar.visibility = View.VISIBLE
            content.requestFocus()
        }
        if (fullscreenTab != null)
            showBars(false)

        val root = browser.findViewById<View>(R.id.root)
        root.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val keyboard = insets.getInsets(WindowInsets.Type.ime())
            if (fullscreenTab != null)
                view.setPadding(0, 0, 0, keyboard.bottom)
            else
                view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, keyboard.bottom))
            WindowInsets.CONSUMED
        }
        root.requestApplyInsets()
        browser.matchSystemBars()
    }

    private fun submit(action: Int, event: KeyEvent?): Boolean {
        val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
        if (action != EditorInfo.IME_ACTION_GO && !enter)
            return false
        Search.resolve(address.text.toString())?.let { target ->
            stopEditing()
            browser.tabs.openHere(target)
        }
        return true
    }

    private fun editing(focused: Boolean) {
        counter.visibility = if (focused) View.GONE else View.VISIBLE
        menu.visibility = if (focused) View.GONE else View.VISIBLE
        val keyboard = browser.getSystemService(InputMethodManager::class.java)
        if (focused) {
            address.setText(browser.tabs.active?.url.orEmpty())
            address.selectAll()
            address.post { keyboard.showSoftInput(address, InputMethodManager.SHOW_IMPLICIT) }
        } else {
            suggestions.hide()
            keyboard.hideSoftInputFromWindow(address.windowToken, 0)
            browser.tabs.active?.let { refresh(it) }
        }
    }

    fun focusAddress() {
        address.requestFocus()
    }

    fun stopEditing() {
        address.clearFocus()
        content.requestFocus()
    }

    fun refresh(tab: Tab) {
        counter.text = browser.tabs.all.size.toString()
        if (!address.hasFocus())
            address.setText(Store.siteOf(tab.url) ?: tab.url)
        bar.setBackgroundColor(if (tab.isPrivate) browser.getColor(R.color.private_tint) else 0)
        address.setHint(if (tab.isPrivate) R.string.private_tab else R.string.address_hint)
        address.imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI or
            (if (tab.isPrivate) EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING else 0)
        progress.progress = tab.progress
        progress.visibility = if (tab.isLoading) View.VISIBLE else View.INVISIBLE
    }

    fun sizeView(view: WebView) {
        view.presize(content.width, content.height)
    }

    fun detach(view: WebView) {
        (view.parent as? ViewGroup)?.removeView(view)
    }

    fun attach(tab: Tab) {
        val view = tab.view ?: return
        clearPage()
        detach(view)
        content.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    fun pull(tab: Tab, progress: Float) {
        if (tab === browser.tabs.active)
            arrow.pull(progress)
    }

    fun clearPage() {
        arrow.pull(0f)
        content.removeAllViews()
        crashed.visibility = View.GONE
    }

    fun showCrash() {
        content.removeAllViews()
        crashed.visibility = View.VISIBLE
    }

    fun findOnPage() {
        if (browser.tabs.active?.view == null)
            return
        stopEditing()
        bar.visibility = View.GONE
        findBar.open()
    }

    fun fullscreen(tab: Tab, enter: Boolean) {
        if (!enter) {
            if (tab === fullscreenTab)
                leaveFullscreen(byUser = false)
            return
        }
        if (tab !== browser.tabs.active) {
            tab.view?.impl?.denyFullscreenWindow()
            return
        }
        fullscreenTab = tab
        stopEditing()
        findBar.close()
        showBars(false)
        browser.window.insetsController?.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        browser.window.insetsController?.hide(WindowInsets.Type.systemBars())
        browser.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        browser.toast(browser.getString(R.string.fullscreen_notice, Store.siteOf(tab.url).orEmpty()), long = true)
        content.post { tab.view?.impl?.takeIf { tab === fullscreenTab }?.setIsFullscreen(true) }
    }

    fun leaveFullscreen(byUser: Boolean) {
        val tab = fullscreenTab ?: return
        fullscreenTab = null
        tab.view?.impl?.let {
            if (byUser)
                it.exitFullscreen()
            it.setIsFullscreen(false)
        }
        showBars(true)
        browser.window.insetsController?.show(WindowInsets.Type.systemBars())
        browser.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun showBars(visible: Boolean) {
        bar.visibility = if (visible) View.VISIBLE else View.GONE
        if (!visible)
            progress.visibility = View.GONE
    }
}
