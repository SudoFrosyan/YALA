package org.serenityos.ladybird

import android.app.AlertDialog
import android.net.Uri

class SiteData(private val browser: LadybirdActivity) {
    private companion object {
        const val RESTART_DELAY = 6000L
    }

    fun ask() {
        AlertDialog.Builder(browser)
            .setTitle(R.string.data_title)
            .setItems(arrayOf(R.string.data_current_site, R.string.data_choose_site, R.string.data_everything)
                .map { browser.getString(it) }.toTypedArray()) { _, which ->
                when (which) {
                    0 -> {
                        val site = browser.tabs.active?.let { Store.siteOf(it.url) }
                        if (site == null)
                            browser.toast(browser.getString(R.string.data_no_site))
                        else
                            confirm(browser.getString(R.string.data_site_question, site)) { deleteSite(site) }
                    }
                    1 -> chooseSite()
                    else -> confirm(browser.getString(R.string.data_everything_question)) { deleteEverything() }
                }
            }
            .show()
    }

    private fun knownUrls(): List<String> = browser.store.history.map { it.url } + browser.tabs.all.map { it.url }

    private fun chooseSite() {
        val sites = knownUrls().mapNotNull { Store.siteOf(it) }.distinct().sorted()
        if (sites.isEmpty()) {
            browser.toast(browser.getString(R.string.data_no_sites))
            return
        }
        AlertDialog.Builder(browser)
            .setTitle(R.string.data_choose_site)
            .setItems(sites.toTypedArray()) { _, i -> confirm(browser.getString(R.string.data_site_question, sites[i])) { deleteSite(sites[i]) } }
            .show()
    }

    private fun deleteSite(site: String) {
        fun matches(url: String): Boolean {
            val other = Store.siteOf(url) ?: return false
            return other == site || other.endsWith(".$site")
        }
        val origins = mutableSetOf("https://$site", "https://www.$site", "http://$site", "http://www.$site")
        knownUrls().filter { matches(it) }.forEach {
            val uri = Uri.parse(it)
            origins.add("${uri.scheme}://${uri.encodedAuthority}")
        }
        origins.forEach { browser.setSitePermission(it, "clear-site-data", "") }
        browser.sitePermissionDecisions().filter { Store.siteOf(it.origin) == site }
            .forEach { browser.setSitePermission(it.origin, it.permission, "") }
        browser.store.forget { matches(it.url) }
        browser.tabs.forgetClosed { matches(it) }
        browser.tabs.all.filter { matches(it.url) }.forEach { it.view?.impl?.reload() }
    }

    fun clearForExit() {
        when (browser.settings.clearOnExit) {
            ClearOnExit.OFF -> return
            ClearOnExit.ALL -> {
                browser.clearBrowsingData()
                browser.sitePermissionDecisions().forEach { browser.setSitePermission(it.origin, it.permission, "") }
                browser.store.forget { true }
                browser.store.saveTabs(emptyList(), -1)
            }
            ClearOnExit.EXCEPT -> deleteAllExcept(browser.settings.keptSites())
        }
    }

    private fun deleteAllExcept(kept: List<String>) {
        fun isKept(site: String) = kept.any { site == it || site.endsWith(".$it") || it.endsWith(".$site") }
        val (saved, index) = browser.store.loadTabs()
        val urls = browser.store.history.map { it.url } + saved.map { it.url }
        urls.mapNotNull { Store.siteOf(it) }.distinct().filterNot(::isKept).forEach { deleteSite(it) }
        browser.clearCookiesExcept(kept)
        browser.clearCache()
        browser.sitePermissionDecisions().filter { Store.siteOf(it.origin)?.let(::isKept) != true }
            .forEach { browser.setSitePermission(it.origin, it.permission, "") }
        browser.store.forget { Store.siteOf(it.url)?.let(::isKept) != true }
        val tabs = saved.filter { tab -> Store.siteOf(tab.url)?.let(::isKept) == true }
        browser.store.saveTabs(tabs, tabs.indexOf(saved.getOrNull(index)))
    }

    private fun deleteEverything() {
        browser.clearBrowsingData()
        browser.sitePermissionDecisions().forEach { browser.setSitePermission(it.origin, it.permission, "") }
        browser.store.forget { true }
        browser.tabs.forgetClosed { true }
        browser.toast(browser.getString(R.string.data_restarting))
        browser.window.decorView.postDelayed({ browser.restart() }, RESTART_DELAY)
    }

    private fun confirm(question: String, action: () -> Unit) {
        AlertDialog.Builder(browser)
            .setTitle(question)
            .setPositiveButton(R.string.delete) { _, _ -> action() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
