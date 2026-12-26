package org.serenityos.ladybird

class DownloadsActivity : ScreenActivity() {
    override val heading = R.string.downloads_title
    override val refreshMillis = 1000L

    override fun rows(): List<Row> {
        val running = browser.transfers.running.map { (id, d) ->
            val size = if (d.total > 0) progress(d.bytes, d.total) else Downloads.size(this, d.bytes)
            Row(
                d.name,
                if (d.paused) getString(R.string.download_paused, size) else size,
                open = { if (d.paused) browser.transfers.resume(id) },
                remove = { browser.transfers.cancel(id) },
            )
        }
        val others = browser.downloads.entries.map { entry ->
            val state = browser.downloads.state(entry)
            val subtitle = when {
                state == null -> getString(R.string.file_removed)
                state.failed -> getString(R.string.download_failed)
                state.done -> getString(R.string.download_done)
                state.total > 0 -> progress(state.bytes, state.total)
                else -> Downloads.size(this, state.bytes)
            }
            Row(
                entry.name,
                subtitle,
                open = {
                    if (state?.done == true && !browser.downloads.open(entry))
                        toast(getString(R.string.nothing_opens_file))
                },
                remove = {
                    if (state?.done == true)
                        confirm(getString(R.string.delete_file_question, entry.name)) { browser.downloads.delete(entry) }
                    else
                        browser.downloads.delete(entry)
                },
            )
        }
        return running + others
    }

    private fun progress(bytes: Long, total: Long) =
        getString(R.string.size_of, Downloads.size(this, bytes), Downloads.size(this, total))
}
