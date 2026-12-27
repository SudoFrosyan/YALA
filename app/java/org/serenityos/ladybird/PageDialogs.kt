package org.serenityos.ladybird

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.widget.EditText

class PageDialogs(private val browser: LadybirdActivity) {
    private var filePickerTab: Tab? = null
    private val questions = HashMap<Pair<Tab, Int>, AlertDialog>()

    fun withdraw(tab: Tab, question: Int) {
        if (question == WebViewImplementation.QUESTION_FILE_PICKER && filePickerTab === tab)
            filePickerTab = null
        questions.remove(tab to question)?.let {
            it.setOnDismissListener(null)
            it.dismiss()
        }
    }

    private fun showQuestion(tab: Tab, question: Int, dialog: AlertDialog, answer: () -> Unit) {
        withdraw(tab, question)
        questions[tab to question] = dialog
        dialog.setOnDismissListener {
            questions.remove(tab to question, dialog)
            answer()
        }
        dialog.show()
    }

    fun contextMenu(tab: Tab, kind: Int, url: String?) {
        val view = tab.view ?: return
        val items = mutableListOf<Pair<String, () -> Unit>>()
        if (kind == WebViewImplementation.CONTEXT_MENU_EDITABLE) {
            items.add(browser.getString(R.string.paste) to { view.impl.paste() })
            val selected = url
            if (!selected.isNullOrEmpty())
                items.add(browser.getString(R.string.copy) to { browser.copyText(selected) })
            items.add(browser.getString(R.string.select_all) to { view.impl.selectAll() })
            if (view.autofill.canRequest)
                items.add(browser.getString(R.string.autofill) to { view.autofill.request() })
        } else if (url != null && kind != WebViewImplementation.CONTEXT_MENU_PAGE) {
            items.add(browser.getString(R.string.open_new_tab) to { browser.tabs.openInNewTab(url, tab) })
            items.add(browser.getString(R.string.open_private) to { browser.tabs.openInNewTab(url, tab, true) })
            items.add(browser.getString(R.string.menu_open_outside) to { browser.links.openOutside(url) })
            items.add(browser.getString(R.string.download) to { askDownload(url, "", "", tab.url) })
            items.add(browser.getString(R.string.copy_link) to { browser.copyText(url) })
            items.add(browser.getString(R.string.share) to {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
                browser.startActivity(Intent.createChooser(send, null))
            })
        } else {
            return
        }
        AlertDialog.Builder(browser)
            .setItems(items.map { it.first }.toTypedArray()) { _, i -> items[i].second() }
            .show()
    }

    private fun askDownload(url: String, disposition: String, mimeType: String, referrer: String) {
        val name = Downloads.fileName(url, disposition, mimeType)
        AlertDialog.Builder(browser)
            .setTitle(browser.getString(R.string.download_question, name))
            .setPositiveButton(R.string.download) { _, _ ->
                try {
                    browser.downloads.start(url, name, mimeType, WebViewImplementation.userAgent(true), referrer)
                    browser.toast(browser.getString(R.string.download_started))
                } catch (e: Exception) {
                    browser.toast(browser.getString(R.string.download_failed_because, e.message.orEmpty()), long = true)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun pageAlert(tab: Tab, message: String) {
        if (!(browser.tabs.active === tab)) {
            tab.view?.impl?.alertClosed()
            return
        }
        val dialog = AlertDialog.Builder(browser)
            .setTitle(Store.siteOf(tab.url))
            .setMessage(message)
            .setPositiveButton(R.string.ok, null)
            .create()
        showQuestion(tab, WebViewImplementation.QUESTION_DIALOG, dialog) { tab.view?.impl?.alertClosed() }
    }

    fun pageConfirm(tab: Tab, message: String) {
        if (!(browser.tabs.active === tab)) {
            tab.view?.impl?.confirmClosed(false)
            return
        }
        var accepted = false
        val dialog = AlertDialog.Builder(browser)
            .setTitle(Store.siteOf(tab.url))
            .setMessage(message)
            .setPositiveButton(R.string.ok) { _, _ -> accepted = true }
            .setNegativeButton(R.string.cancel, null)
            .create()
        showQuestion(tab, WebViewImplementation.QUESTION_DIALOG, dialog) { tab.view?.impl?.confirmClosed(accepted) }
    }

    fun pagePrompt(tab: Tab, message: String, default: String) {
        if (!(browser.tabs.active === tab)) {
            tab.view?.impl?.promptClosed(null)
            return
        }
        askText(tab, WebViewImplementation.QUESTION_DIALOG, message, default) { tab.view?.impl?.promptClosed(it) }
    }

    private fun askText(tab: Tab, question: Int, title: String, initial: String, answer: (String?) -> Unit) {
        val input = EditText(browser).apply { setText(initial) }
        var result: String? = null
        val dialog = AlertDialog.Builder(browser)
            .setTitle(title)
            .setView(input)
            .setPositiveButton(R.string.ok) { _, _ -> result = input.text.toString() }
            .setNegativeButton(R.string.cancel, null)
            .create()
        showQuestion(tab, question, dialog) { answer(result) }
    }

    fun pageSelect(tab: Tab, labels: Array<String>, ids: IntArray, enabled: BooleanArray, selectedIndex: Int) {
        var chosen = -1
        val dialog = AlertDialog.Builder(browser)
            .setSingleChoiceItems(labels, selectedIndex) { dialog, which ->
                if (enabled[which]) {
                    chosen = ids[which]
                    dialog.dismiss()
                }
            }
            .create()
        showQuestion(tab, WebViewImplementation.QUESTION_SELECT_DROPDOWN, dialog) { tab.view?.impl?.selectDropdownClosed(chosen) }
    }

    fun pageColor(tab: Tab, color: Int) {
        askText(tab, QUESTION_COLOR, browser.getString(R.string.color_title), "#%06x".format(color and 0xffffff)) { text ->
            val picked = text?.let { runCatching { android.graphics.Color.parseColor(it.trim()) }.getOrNull() }
            tab.view?.impl?.colorPickerClosed(picked)
        }
    }

    fun pageDate(tab: Tab, type: String, value: String) {
        if (type != "date") {
            val title = browser.getString(R.string.field_value, type)
            askText(tab, WebViewImplementation.QUESTION_DATE_PICKER, title, value) { tab.view?.impl?.datePickerClosed(it) }
            return
        }
        val initial = runCatching { java.time.LocalDate.parse(value) }.getOrDefault(java.time.LocalDate.now())
        var picked: String? = null
        val dialog = DatePickerDialog(browser, { _, year, month, day ->
            picked = "%04d-%02d-%02d".format(java.util.Locale.ROOT, year, month + 1, day)
        }, initial.year, initial.monthValue - 1, initial.dayOfMonth)
        showQuestion(tab, WebViewImplementation.QUESTION_DATE_PICKER, dialog) { tab.view?.impl?.datePickerClosed(picked) }
    }

    fun pageFiles(tab: Tab, types: Array<String>, multiple: Boolean) {
        if (filePickerTab != null) {
            tab.view?.impl?.filePickerClosed(emptyArray(), IntArray(0))
            return
        }
        val mimeTypes = types.map {
            if (it.startsWith(".")) MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.drop(1).lowercase()) ?: "*/*" else it
        }.distinct()
        val intent = Intent(Intent.ACTION_GET_CONTENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple)
        intent.type = if (mimeTypes.size == 1) mimeTypes[0] else "*/*"
        if (mimeTypes.size > 1)
            intent.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes.toTypedArray())
        filePickerTab = tab
        try {
            browser.startActivityForResult(intent, PICK_FILES)
        } catch (e: ActivityNotFoundException) {
            filePickerTab = null
            tab.view?.impl?.filePickerClosed(emptyArray(), IntArray(0))
        }
    }

    fun onFilesPicked(resultCode: Int, data: Intent?) {
        val tab = filePickerTab ?: return
        filePickerTab = null
        val uris = mutableListOf<Uri>()
        if (resultCode == Activity.RESULT_OK && data != null) {
            val clip = data.clipData
            if (clip != null)
                (0 until clip.itemCount).mapNotNullTo(uris) { clip.getItemAt(it).uri }
            else
                data.data?.let { uris.add(it) }
        }
        val names = mutableListOf<String>()
        val descriptors = mutableListOf<Int>()
        for (uri in uris) {
            val descriptor = runCatching { browser.contentResolver.openFileDescriptor(uri, "r")?.detachFd() }.getOrNull() ?: continue
            names.add(fileNameOf(uri))
            descriptors.add(descriptor)
        }
        val impl = tab.view?.impl
        if (impl == null)
            descriptors.forEach { ParcelFileDescriptor.adoptFd(it).close() }
        else
            impl.filePickerClosed(names.toTypedArray(), descriptors.toIntArray())
    }

    private fun fileNameOf(uri: Uri): String {
        val name = runCatching {
            browser.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()
        return name ?: "file"
    }

    companion object {
        const val PICK_FILES = 1
        private const val QUESTION_COLOR = -1
    }
}
