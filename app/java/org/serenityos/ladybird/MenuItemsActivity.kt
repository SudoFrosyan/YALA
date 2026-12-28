package org.serenityos.ladybird

class MenuItemsActivity : ScreenActivity() {
    override val heading = R.string.menu_items_title

    override fun rows(): List<Row> = BrowserMenu.HIDEABLE.map { item ->
        val key = resources.getResourceEntryName(item)
        val hidden = browser.settings.isHidden(key)
        val title = getString(if (item == R.string.menu_desktop_on) R.string.menu_desktop else item)
        Row(getString(if (hidden) R.string.toggle_off else R.string.toggle_on, title), "", open = {
            browser.settings.setHidden(key, !hidden)
            redraw()
        }, remove = null)
    }
}
