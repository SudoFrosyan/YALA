package org.serenityos.ladybird

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.EditText
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class CookiesActivity : ScreenActivity() {
    override val heading = R.string.cookies_title
    override val footer = R.string.cookies_footer

    private var cookies = emptyList<JSONObject>()
    private var site: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!isFinishing)
            reload()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (site == null) {
            finish()
        } else {
            site = null
            redraw()
        }
    }

    private fun domainOf(cookie: JSONObject) = cookie.optString("domain").removePrefix(".")

    override fun rows(): List<Row> {
        val open = site ?: return cookies.groupBy { domainOf(it) }.toSortedMap().map { (domain, list) ->
            Row(domain, getString(R.string.cookies_count, list.size), open = {
                site = domain
                redraw()
            }, remove = { confirm(getString(R.string.cookies_delete_question, domain)) { delete(list) } })
        }
        val back = Row(getString(R.string.cookies_all_sites), open, open = {
            site = null
            redraw()
        }, remove = null)
        return listOf(back) + cookies.filter { domainOf(it) == open }.sortedBy { it.optString("name") }.map { cookie ->
            Row(cookie.optString("name"), cookie.optString("value").take(200), open = { edit(cookie) },
                remove = { delete(listOf(cookie)) })
        }
    }

    private fun edit(cookie: JSONObject) {
        val input = EditText(this).apply { setText(cookie.optString("value")) }
        AlertDialog.Builder(this)
            .setTitle(cookie.optString("name"))
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                send(listOf(JSONObject(cookie.toString()).put("value", input.text.toString())))
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun delete(list: List<JSONObject>) =
        send(list.map { JSONObject(it.toString()).put("expirationDate", 0) })

    private fun send(list: List<JSONObject>) {
        val array = JSONArray()
        list.forEach { array.put(it) }
        upload(array.toString())
    }

    private fun upload(json: String) {
        val file = File(cacheDir, "cookies-in-${System.nanoTime()}.json")
        file.writeText(json)
        browser.importCookies(file)
        reload { file.delete() }
    }

    private fun dump(ready: (String) -> Unit) {
        val file = File(cacheDir, "cookies-out-${System.nanoTime()}.json")
        browser.exportCookies(file)
        await(file, 50, ready)
    }

    private fun await(file: File, attempts: Int, ready: (String) -> Unit) {
        window.decorView.postDelayed({
            if (file.exists()) {
                val text = file.readText()
                file.delete()
                ready(text)
            } else if (attempts > 0) {
                await(file, attempts - 1, ready)
            } else {
                toast(getString(R.string.engine_silent), long = true)
            }
        }, 100)
    }

    private fun reload(then: () -> Unit = {}) {
        dump { text ->
            val array = JSONArray(text)
            cookies = (0 until array.length()).map { array.getJSONObject(it) }
            then()
            redraw()
        }
    }

    override fun onFooter() {
        AlertDialog.Builder(this)
            .setTitle(R.string.cookies_title)
            .setItems(arrayOf(getString(R.string.cookies_save_all), getString(R.string.cookies_load_file))) { _, which ->
                if (which == 0)
                    confirm(getString(R.string.cookies_export_warning), R.string.save) {
                        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("application/json").putExtra(Intent.EXTRA_TITLE, "cookies.json")
                        runCatching { startActivityForResult(intent, SAVE) }
                    }
                else
                    runCatching {
                        startActivityForResult(
                            Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), LOAD)
                    }
            }
            .show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data?.takeIf { resultCode == RESULT_OK } ?: return
        if (requestCode == SAVE)
            save(uri)
        else if (requestCode == LOAD)
            load(uri)
    }

    private fun save(uri: Uri) = dump { text ->
        val saved = runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess
        toast(getString(if (saved) R.string.saved else R.string.save_failed))
    }

    private fun load(uri: Uri) {
        val text = runCatching {
            contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) }
        }.getOrNull()
        val count = runCatching { JSONArray(text!!).length() }.getOrNull()
        if (text == null || count == null) {
            toast(getString(R.string.cookies_bad_file), long = true)
            return
        }
        confirm(getString(R.string.cookies_load_question, count), R.string.load) { upload(text) }
    }

    private companion object {
        const val SAVE = 1
        const val LOAD = 2
    }
}
