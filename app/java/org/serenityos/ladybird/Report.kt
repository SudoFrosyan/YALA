package org.serenityos.ladybird

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.TextView
import java.io.File

fun Activity.copyText(text: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", text))
}

fun Activity.showReport(title: String, finishAfter: Boolean = false) {
    val report = StringBuilder()
    report.appendLine("${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}")

    val crashes = listOf(filesDir, cacheDir).asSequence()
        .flatMap { it.walkTopDown() }
        .filter { it.isFile && it.path.contains("CrashReports") }
        .sortedByDescending { it.lastModified() }
        .take(2)
    for (file in crashes) {
        report.appendLine("\n== ${file.name}")
        report.appendLine(runCatching { file.readText().take(20000) }.getOrElse { it.toString() })
    }
    val hubExit = File(cacheDir, "hub-exit.txt")
    if (hubExit.isFile)
        report.appendLine("\n== hub-exit.txt\n${runCatching { hubExit.readText() }.getOrElse { it.toString() }}")
    report.appendLine("\n== ladybird.log")
    report.appendLine(runCatching { File(cacheDir, "ladybird.log").tail(20000) }.getOrElse { it.toString() })

    val content = layoutInflater.inflate(R.layout.report, null)
    content.findViewById<TextView>(R.id.report).text = report
    AlertDialog.Builder(this)
        .setTitle(title)
        .setView(content)
        .setPositiveButton(R.string.copy) { _, _ -> copyText(report.toString()) }
        .setNegativeButton(R.string.close, null)
        .setOnDismissListener { if (finishAfter) finish() }
        .show()
}

private fun File.tail(bytes: Int): String = java.io.RandomAccessFile(this, "r").use { input ->
    val start = (input.length() - bytes).coerceAtLeast(0)
    val data = ByteArray((input.length() - start).toInt())
    input.seek(start)
    input.readFully(data)
    String(data)
}
