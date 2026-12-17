package com.plcoding.cardiganapp

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle

/**
 * Asks for [Manifest.permission.ACCESS_LOCAL_NETWORK] at app start, because Android 17 blocks the local
 * backend without it. A provider, so that only debug builds contain it and the main code doesn't know about it.
 */
class LocalNetworkPermissionProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
            (context?.applicationContext as? Application)?.registerActivityLifecycleCallbacks(PermissionRequest)
        }
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? = null

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<String>?,
    ): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<String>?,
    ): Int = 0

    private object PermissionRequest : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(
            activity: Activity,
            savedInstanceState: Bundle?,
        ) {
            val permission = Manifest.permission.ACCESS_LOCAL_NETWORK
            val isGranted = activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
            if (activity is MainActivity && savedInstanceState == null && !isGranted) {
                activity.requestPermissions(arrayOf(permission), 0)
            }
        }

        override fun onActivityStarted(activity: Activity) = Unit

        override fun onActivityResumed(activity: Activity) = Unit

        override fun onActivityPaused(activity: Activity) = Unit

        override fun onActivityStopped(activity: Activity) = Unit

        override fun onActivitySaveInstanceState(
            activity: Activity,
            outState: Bundle,
        ) = Unit

        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}
