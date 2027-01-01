package com.mobileai.assistant.tools

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.UserManager
import android.widget.Toast

/**
 * OPTIONAL Device Administrator — used only for lockNow() (turn screen off / lock).
 *
 * Disclosed in-app before it can be activated:
 *  - It does NOT request a password, wipe, camera or encryption policy.
 *  - The only policy used is DevicePolicyManager.lockNow().
 *  - The user can deactivate it any time from Settings → Security → Device admin apps.
 */
class AssistantAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        Toast.makeText(context, "تم تفعيل قفل الشاشة للمساعد (Device Admin)", Toast.LENGTH_SHORT).show()
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "لو عطّلت ده، المساعد مش هيعرف يقفل الشاشة."

    companion object {
        fun component(ctx: Context) = ComponentName(ctx, AssistantAdminReceiver::class.java)

        fun isActive(ctx: Context): Boolean = runCatching {
            val dpm = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            dpm.isAdminActive(component(ctx))
        }.getOrDefault(false)

        /** Lock the device immediately using the admin privilege. */
        fun lockNow(ctx: Context): Boolean = runCatching {
            val dpm = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            if (!dpm.isAdminActive(component(ctx))) return false
            dpm.lockNow()
            true
        }.getOrDefault(false)
    }
}
