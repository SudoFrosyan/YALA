package org.serenityos.ladybird

class SitePermissionsActivity : ScreenActivity() {
    override val heading = R.string.permissions_title
    override val refreshMillis = 700L

    override fun rows(): List<Row> = browser.sitePermissionDecisions().sortedBy { it.origin }.map { decision ->
        val name = when (decision.permission) {
            "camera" -> getString(R.string.camera)
            "microphone" -> getString(R.string.microphone)
            "geolocation" -> getString(R.string.location)
            "notifications" -> getString(R.string.notifications)
            else -> decision.permission
        }
        val state = getString(if (decision.value == "block") R.string.state_blocked else R.string.state_allowed)
        Row(decision.origin.substringAfter("://"), getString(R.string.permission_row, name, state), open = {
            val next = if (decision.value == "block") "allow" else "block"
            browser.setSitePermission(decision.origin, decision.permission, next)
        }, remove = { browser.setSitePermission(decision.origin, decision.permission, "") })
    }
}
