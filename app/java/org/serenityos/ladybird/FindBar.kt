package org.serenityos.ladybird

import android.app.Activity
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView

class FindBar(
    private val activity: Activity,
    private val page: () -> WebViewImplementation?,
    private val onClose: () -> Unit,
) {
    private val view = activity.findViewById<View>(R.id.find_bar)
    private val field = activity.findViewById<EditText>(R.id.find_query)
    private val count = activity.findViewById<TextView>(R.id.find_count)

    val isOpen: Boolean get() = view.visibility == View.VISIBLE

    init {
        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                search(s?.toString().orEmpty())
            }
        })
        field.setOnEditorActionListener { _, _, _ ->
            page()?.findInPageNext()
            true
        }
        activity.findViewById<View>(R.id.find_previous).setOnClickListener { page()?.findInPagePrevious() }
        activity.findViewById<View>(R.id.find_next).setOnClickListener { page()?.findInPageNext() }
        activity.findViewById<View>(R.id.find_close).setOnClickListener { close() }
    }

    fun open() {
        view.visibility = View.VISIBLE
        field.setText("")
        count.text = ""
        field.requestFocus()
        field.post { keyboard().showSoftInput(field, InputMethodManager.SHOW_IMPLICIT) }
    }

    fun close() {
        if (!isOpen)
            return
        view.visibility = View.GONE
        page()?.findInPage("")
        keyboard().hideSoftInputFromWindow(field.windowToken, 0)
        field.clearFocus()
        onClose()
    }

    fun result(current: Int, total: Int) {
        if (!isOpen)
            return
        count.text = when {
            field.text.isEmpty() -> ""
            total == 0 -> "0/0"
            total < 0 -> "${current + 1}"
            else -> "${current + 1}/$total"
        }
    }

    private fun search(query: String) {
        if (!isOpen)
            return
        page()?.findInPage(query)
        if (query.isEmpty())
            count.text = ""
    }

    private fun keyboard() = activity.getSystemService(InputMethodManager::class.java)
}
