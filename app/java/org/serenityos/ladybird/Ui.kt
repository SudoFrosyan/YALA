package org.serenityos.ladybird

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

val Activity.isNight: Boolean
    get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

fun Activity.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

fun Context.toast(message: CharSequence, long: Boolean = false) {
    Toast.makeText(this, message, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
}

fun Activity.matchSystemBars() {
    val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
    window.insetsController?.setSystemBarsAppearance(if (isNight) 0 else light, light)
}

class Row(
    val title: String,
    val subtitle: String,
    val open: () -> Unit,
    val remove: (() -> Unit)?,
    val header: Boolean = false,
)

class ListView(val root: View, val fill: () -> Unit)

fun Activity.listView(title: String, rows: () -> List<Row>, footer: String? = null, onFooter: (() -> Unit)? = null): ListView {
    val root = layoutInflater.inflate(R.layout.list_screen, null)
    root.setOnApplyWindowInsetsListener { view, insets ->
        val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
        view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
        WindowInsets.CONSUMED
    }
    root.findViewById<TextView>(R.id.title).text = title
    val empty = root.findViewById<View>(R.id.empty)
    val list = root.findViewById<LinearLayout>(R.id.rows)

    fun fill() {
        list.removeAllViews()
        val items = rows()
        empty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        for (item in items) {
            val line = layoutInflater.inflate(R.layout.list_row, list, false)
            val heading = line.findViewById<TextView>(R.id.title)
            heading.text = item.title
            if (item.header)
                heading.setTextColor(getColor(R.color.muted))
            val subtitle = line.findViewById<TextView>(R.id.subtitle)
            subtitle.text = item.subtitle
            subtitle.visibility = if (item.subtitle.isEmpty()) View.GONE else View.VISIBLE
            line.findViewById<View>(R.id.texts).setOnClickListener { item.open() }
            val remove = line.findViewById<View>(R.id.remove)
            val action = item.remove
            if (action == null) {
                remove.visibility = View.GONE
            } else {
                remove.setOnClickListener {
                    action()
                    fill()
                }
            }
            list.addView(line)
        }
    }
    fill()

    if (footer != null && onFooter != null) {
        val button = root.findViewById<TextView>(R.id.footer)
        button.text = footer
        button.visibility = View.VISIBLE
        button.setOnClickListener { onFooter() }
    }

    return ListView(root, ::fill)
}

fun Activity.listScreen(
    title: String,
    rows: () -> List<Row>,
    footer: String? = null,
    onFooter: (() -> Unit)? = null,
    refreshMillis: Long = 0,
): Dialog {
    val dialog = Dialog(this, android.R.style.Theme_DeviceDefault_DayNight)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    val list = listView(title, rows, footer, onFooter)
    dialog.setContentView(list.root)
    dialog.window?.setDecorFitsSystemWindows(false)
    if (refreshMillis > 0)
        dialog.setOnShowListener { refreshEvery(list, refreshMillis) { dialog.isShowing } }
    dialog.show()
    return dialog
}

fun refreshEvery(list: ListView, millis: Long, visible: () -> Boolean) {
    list.root.postDelayed({
        if (visible()) {
            list.fill()
            refreshEvery(list, millis, visible)
        }
    }, millis)
}
