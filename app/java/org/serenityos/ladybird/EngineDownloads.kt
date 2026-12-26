package org.serenityos.ladybird

import android.app.AlertDialog
import java.io.File

class EngineDownloads(private val browser: LadybirdActivity) {
    class Item(val name: String, val bytes: Long, val total: Long, val paused: Boolean)

    val running = LinkedHashMap<Long, Item>()

    fun changed(id: Long, destination: String, status: Int, downloaded: Long, total: Long) {
        val file = File(destination)
        if (status == RUNNING || status == PAUSED) {
            if (status == RUNNING && id !in running)
                browser.toast(browser.getString(R.string.downloading, file.name))
            running[id] = Item(file.name, downloaded, total, status == PAUSED)
            return
        }
        running.remove(id)
        if (status == COMPLETE) {
            if (file.extension.equals("apk", ignoreCase = true))
                askToKeepApk(file)
            else
                keep(file)
        } else if (status == FAILED) {
            browser.toast(browser.getString(R.string.download_error, file.name), long = true)
        }
    }

    fun resume(id: Long) {
        browser.nativeResumeDownload(id)
    }

    fun cancel(id: Long) {
        browser.nativeCancelDownload(id)
        running.remove(id)
    }

    private fun keep(file: File) {
        try {
            browser.downloads.importFile(file)
            browser.toast(browser.getString(R.string.downloaded, file.name))
        } catch (e: Exception) {
            browser.toast(browser.getString(R.string.save_failed_because, e.message.orEmpty()), long = true)
        }
    }

    private fun askToKeepApk(file: File) {
        var accepted = false
        AlertDialog.Builder(browser)
            .setTitle(browser.getString(R.string.keep_file_question, file.name))
            .setMessage(R.string.apk_warning)
            .setPositiveButton(R.string.save) { _, _ -> accepted = true }
            .setNegativeButton(R.string.delete, null)
            .setOnDismissListener { if (accepted) keep(file) else file.delete() }
            .show()
    }

    private companion object {
        const val RUNNING = 0
        const val PAUSED = 1
        const val COMPLETE = 2
        const val FAILED = 4
    }
}
