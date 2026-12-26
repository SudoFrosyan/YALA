package org.serenityos.ladybird

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle

abstract class ScreenActivity : Activity() {
    protected abstract val heading: Int
    protected open val footer: Int? = null
    protected open val refreshMillis: Long = 0

    private var list: ListView? = null
    private var visible = false

    protected lateinit var browser: LadybirdActivity
        private set

    protected abstract fun rows(): List<Row>
    protected open fun onFooter() {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val running = LadybirdActivity.current
        if (running == null) {
            finish()
            return
        }
        browser = running
        val view = listView(getString(heading), ::rows, footer?.let { getString(it) }, ::onFooter)
        list = view
        window.setDecorFitsSystemWindows(false)
        setContentView(view.root)
        matchSystemBars()
    }

    override fun onStart() {
        super.onStart()
        if (isFinishing)
            return
        browser.lock.protectWindow(window)
        if (browser.lock.isLocked)
            finish()
    }

    override fun onResume() {
        super.onResume()
        visible = true
        val view = list ?: return
        view.fill()
        if (refreshMillis > 0)
            refreshEvery(view, refreshMillis) { visible }
    }

    override fun onPause() {
        visible = false
        super.onPause()
    }

    protected fun redraw() {
        list?.fill()
    }

    protected fun confirm(question: String, button: Int = R.string.delete, action: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(question)
            .setPositiveButton(button) { _, _ -> action() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    protected fun toggle(title: Int, on: Boolean, about: Int, change: () -> Unit) =
        Row(getString(if (on) R.string.toggle_on else R.string.toggle_off, getString(title)), getString(about), open = {
            change()
            redraw()
        }, remove = null)
}
