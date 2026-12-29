package org.serenityos.ladybird

import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
import kotlin.math.abs

class UndoPopup(private val browser: LadybirdActivity) {
    private var popup: Dialog? = null
    private val expire = Runnable { dismiss() }

    fun show(title: String, undo: () -> Unit) {
        dismiss()
        if (browser.isFinishing)
            return
        val dialog = Dialog(browser, android.R.style.Theme_DeviceDefault_DayNight)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.undo)
        val card = dialog.findViewById<View>(R.id.card)
        dialog.findViewById<TextView>(R.id.closed).text = title
        dialog.findViewById<View>(R.id.reopen).setOnClickListener {
            dismiss()
            undo()
        }
        swipeAway(card)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(0))
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            attributes = attributes.apply { y = (64 * browser.resources.displayMetrics.density).toInt() }
        }
        dialog.show()
        popup = dialog
        browser.window.decorView.postDelayed(expire, SHOWN_MILLIS)
    }

    fun dismiss() {
        browser.window.decorView.removeCallbacks(expire)
        popup?.dismiss()
        popup = null
    }

    private fun swipeAway(card: View) {
        var start = 0f
        card.setOnTouchListener { view, event ->
            val moved = event.rawX - start
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> start = event.rawX
                MotionEvent.ACTION_MOVE -> {
                    view.translationX = moved
                    view.alpha = 1f - (abs(moved) / view.width).coerceAtMost(1f)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    if (event.actionMasked == MotionEvent.ACTION_UP && abs(moved) > view.width / 4) {
                        dismiss()
                    } else {
                        view.animate().translationX(0f).alpha(1f)
                    }
            }
            true
        }
    }

    private companion object {
        const val SHOWN_MILLIS = 10_000L
    }
}
