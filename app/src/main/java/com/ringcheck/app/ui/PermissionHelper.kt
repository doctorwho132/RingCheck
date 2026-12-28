package com.ringcheck.app.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

data class PermissionStatus(
    val hasCallScreeningRole: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val hasPhoneStatePermission: Boolean = false,
    val hasContactsPermission: Boolean = false,
    val hasNotificationPermission: Boolean = true
) {
    val grantedCount: Int
        get() = listOf(
            hasCallScreeningRole,
            hasOverlayPermission,
            hasPhoneStatePermission,
            hasContactsPermission,
            hasNotificationPermission
        ).count { it }

    val totalCount: Int = 5

    val isCoreReady: Boolean
        get() = hasCallScreeningRole && (hasOverlayPermission || hasNotificationPermission)
}

object PermissionHelper {

    fun checkAll(context: Context): PermissionStatus {
        val roleManager = context.getSystemService(RoleManager::class.java)
        val hasScreening = roleManager?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true &&
            roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)

        val hasOverlay = Settings.canDrawOverlays(context)

        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        val hasContacts = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        val hasNotification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        return PermissionStatus(
            hasCallScreeningRole = hasScreening,
            hasOverlayPermission = hasOverlay,
            hasPhoneStatePermission = hasPhoneState,
            hasContactsPermission = hasContacts,
            hasNotificationPermission = hasNotification
        )
    }

    fun createCallScreeningRoleIntent(context: Context): Intent? {
        val roleManager = context.getSystemService(RoleManager::class.java) ?: return null
        return if (roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
            roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
        } else {
            null
        }
    }

    fun createOverlaySettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
    }

    fun runtimePermissionsToRequest(): Array<String> {
        val list = mutableListOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CONTACTS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return list.toTypedArray()
    }
}
