package org.serenityos.ladybird

import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

class Suggestions(
    private val browser: LadybirdActivity,
    private val field: EditText,
    private val open: (String) -> Unit,
) {
    private val list = browser.findViewById<LinearLayout>(R.id.suggestions)

    init {
        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                update()
            }
        })
    }

    fun hide() {
        list.removeAllViews()
        list.visibility = View.GONE
    }

    private fun update() {
        hide()
        val query = field.text.toString().trim()
        if (!field.hasFocus() || query.isEmpty() || query == browser.tabs.active?.url)
            return
        val found = matches(query)
        if (found.isEmpty())
            return
        for (visit in found.asReversed())
            list.addView(row(visit))
        list.visibility = View.VISIBLE
    }

    private fun matches(query: String): List<Visit> {
        val (first, rest) = browser.store.history.asSequence()
            .filter { address(it.url).contains(query, ignoreCase = true) || it.title.contains(query, ignoreCase = true) }
            .partition { address(it.url).startsWith(query, ignoreCase = true) }
        return (first + rest).take(LIMIT)
    }

    private fun address(url: String) = url.substringAfter("://").removePrefix("www.")

    private fun row(visit: Visit): View {
        val line = browser.layoutInflater.inflate(R.layout.list_row, list, false)
        line.findViewById<TextView>(R.id.title).text = visit.title.ifBlank { address(visit.url) }
        val subtitle = line.findViewById<TextView>(R.id.subtitle)
        subtitle.text = address(visit.url)
        subtitle.maxLines = 1
        line.findViewById<View>(R.id.texts).setOnClickListener { open(visit.url) }
        line.findViewById<View>(R.id.remove).setOnClickListener {
            browser.store.forget { it === visit }
            update()
        }
        return line
    }

    private companion object {
        const val LIMIT = 4
    }
}
