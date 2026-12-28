package org.serenityos.ladybird

class SitePermissionsActivity : ScreenActivity() {
    override val heading = R.string.permissions_title
    override val refreshMillis = 700L

    override fun rows(): List<Row> =
        listOf(header(R.string.permissions_sites)) +
            siteRows().ifEmpty { listOf(Row(getString(R.string.permissions_none), "", open = {}, remove = null)) } +
            header(R.string.permissions_defaults) +
            defaultRows()

    private fun header(title: Int) = Row(getString(title), "", open = {}, remove = null, header = true)

    private fun siteRows(): List<Row> = browser.sitePermissionDecisions().sortedBy { it.origin }.map { decision ->
        val kind = SitePermission.entries.firstOrNull { it.key == decision.permission }
        val name = kind?.let { getString(it.title) } ?: decision.permission
        val state = getString(if (decision.value == "block") R.string.state_blocked else R.string.state_allowed)
        Row(decision.origin.substringAfter("://"), getString(R.string.permission_row, name, state), open = {
            val next = if (decision.value == "block") "allow" else "block"
            browser.setSitePermission(decision.origin, decision.permission, next)
        }, remove = { browser.setSitePermission(decision.origin, decision.permission, "") })
    }

    private fun defaultRows(): List<Row> = SitePermission.entries.map { kind ->
        val value = browser.settings.permissionDefault(kind)
        Row(getString(kind.title), getString(value.title), open = {
            val next = PermissionDefault.entries[(value.ordinal + 1) % PermissionDefault.entries.size]
            browser.settings.setPermissionDefault(kind, next)
            redraw()
        }, remove = null)
    }
}
