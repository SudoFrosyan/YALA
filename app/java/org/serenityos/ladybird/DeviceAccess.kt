package org.serenityos.ladybird

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap

class DeviceAccess(private val browser: LadybirdActivity) {
    val locationAuthorization: Int get() = location().authorization

    fun locationRequest(kind: Int, id: Long) {
        when (kind) {
            Geolocation.REQUEST_START -> location().start()
            Geolocation.REQUEST_POSITION -> location().requestPosition(id)
            Geolocation.REQUEST_CANCEL_POSITION -> location().cancelPositionRequest(id)
            Geolocation.REQUEST_WATCH -> location().startWatching(id)
            Geolocation.REQUEST_STOP_WATCHING -> location().stopWatching(id)
        }
    }

    fun refreshLocation() {
        geolocation?.refresh()
    }

    fun captureAuthorization(device: Int): Int = when {
        browser.checkSelfPermission(capturePermission(device)) == PackageManager.PERMISSION_GRANTED -> 1
        captureDenied[device] -> DENIED
        else -> 0
    }

    fun requestCapture(requestId: Long, device: Int) {
        browser.permissions.withAndroidPermission(arrayOf(capturePermission(device))) { granted ->
            if (!granted)
                captureDenied[device] = true
            val authorization = captureAuthorization(device)
            browser.nativeCaptureAuthorizationChanged(device, authorization)
            browser.nativeCaptureRequestAnswered(requestId, authorization)
        }
    }

    fun showNotification(id: Long, replaces: Long, title: String, body: String, attribution: String, silent: Boolean,
        renotify: Boolean, icon: Bitmap?) {
        siteNotifications().show(id, replaces, title, body, attribution, silent, renotify, icon)
    }

    fun closeNotification(id: Long) {
        siteNotifications().close(id)
    }

    fun handleClick(intent: Intent): Boolean = notifications?.handleClick(intent) == true

    private fun capturePermission(device: Int) = if (device == 1) Manifest.permission.CAMERA else Manifest.permission.RECORD_AUDIO

    private fun siteNotifications(): SiteNotifications =
        notifications ?: SiteNotifications(browser.applicationContext) { id, event ->
            LadybirdActivity.current?.nativeNotificationEvent(id, event)
        }.also { notifications = it }

    private fun location(): Geolocation =
        geolocation ?: Geolocation(browser.applicationContext, LocationCallbacks()).also { geolocation = it }

    private class LocationCallbacks : Geolocation.Callbacks {
        override fun onAuthorizationChanged(authorization: Int) {
            LadybirdActivity.current?.nativeGeolocationAuthorizationChanged(authorization)
        }

        override fun onPosition(id: Long, values: DoubleArray) {
            LadybirdActivity.current?.nativeGeolocationPosition(id, values)
        }

        override fun onError(id: Long, type: Int, message: String) {
            LadybirdActivity.current?.nativeGeolocationError(id, type, message)
        }

        override fun requestPermission(): Boolean {
            val activity = LadybirdActivity.current ?: return false
            val permissions = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            activity.permissions.withAndroidPermission(permissions) { geolocation?.onPermissionResult(it) }
            return true
        }
    }

    private companion object {
        const val DENIED = 2
        val captureDenied = BooleanArray(2)
        var geolocation: Geolocation? = null
        var notifications: SiteNotifications? = null
    }
}
