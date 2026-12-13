package com.gng.gateway.data.preferences

import android.content.Context
import com.gng.gateway.domain.model.AppSettings
import com.gng.gateway.domain.model.FilterMode
import com.gng.gateway.security.SecretCipher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("gng_settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())

    val flow: StateFlow<AppSettings> = state.asStateFlow()
    val current: AppSettings get() = state.value

    @Synchronized
    fun update(block: (AppSettings) -> AppSettings) {
        val n = block(state.value)
        save(n)
        state.value = n
    }

    private fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            webhookUrl = prefs.getString("webhook_enc", null)?.let { SecretCipher.decrypt(it) }.orEmpty(),
            channelLabel = prefs.getString("channel", d.channelLabel) ?: d.channelLabel,
            deviceName = prefs.getString("device", d.deviceName) ?: d.deviceName,
            forwardingEnabled = prefs.getBoolean("forwarding", d.forwardingEnabled),
            allAppsAcknowledged = prefs.getBoolean("ack_all", d.allAppsAcknowledged),
            hideContent = prefs.getBoolean("hide", d.hideContent),
            maskOtp = prefs.getBoolean("mask_otp", d.maskOtp),
            maskContact = prefs.getBoolean("mask_contact", d.maskContact),
            ignoreOngoing = prefs.getBoolean("ignore_ongoing", d.ignoreOngoing),
            keepAliveEnabled = prefs.getBoolean("keepalive", d.keepAliveEnabled),
            filterMode = runCatching {
                FilterMode.valueOf(prefs.getString("filter_mode", d.filterMode.name) ?: d.filterMode.name)
            }.getOrDefault(d.filterMode),
            blacklist = prefs.getStringSet("blacklist", emptySet())?.toSet().orEmpty(),
            whitelist = prefs.getStringSet("whitelist", emptySet())?.toSet().orEmpty(),
            retentionDays = prefs.getInt("retention", d.retentionDays),
        )
    }

    private fun save(s: AppSettings) {
        prefs.edit().apply {
            if (s.webhookUrl.isBlank()) remove("webhook_enc") else putString("webhook_enc", SecretCipher.encrypt(s.webhookUrl))
            putString("channel", s.channelLabel)
            putString("device", s.deviceName)
            putBoolean("forwarding", s.forwardingEnabled)
            putBoolean("ack_all", s.allAppsAcknowledged)
            putBoolean("hide", s.hideContent)
            putBoolean("mask_otp", s.maskOtp)
            putBoolean("mask_contact", s.maskContact)
            putBoolean("ignore_ongoing", s.ignoreOngoing)
            putBoolean("keepalive", s.keepAliveEnabled)
            putString("filter_mode", s.filterMode.name)
            putStringSet("blacklist", s.blacklist)
            putStringSet("whitelist", s.whitelist)
            putInt("retention", s.retentionDays)
        }.apply()
    }
}
