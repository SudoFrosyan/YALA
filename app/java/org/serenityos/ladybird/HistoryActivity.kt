package org.serenityos.ladybird

import android.text.format.DateUtils

class HistoryActivity : ScreenActivity() {
    override val heading = R.string.history_title
    override val footer = R.string.history_clear

    override fun onFooter() = confirm(getString(R.string.history_clear_question)) {
        browser.store.forget { true }
        redraw()
    }

    override fun rows(): List<Row> = browser.store.history.map { visit ->
        Row(
            visit.title.ifBlank { visit.url },
            "${Store.siteOf(visit.url).orEmpty()} · ${DateUtils.getRelativeTimeSpanString(visit.time)}",
            open = {
                browser.tabs.openHere(visit.url)
                finish()
            },
            remove = { browser.store.forget { it === visit } },
        )
    }
}
