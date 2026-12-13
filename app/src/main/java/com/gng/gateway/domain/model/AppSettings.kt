package com.gng.gateway.domain.model

enum class FilterMode { BLACKLIST, WHITELIST }

data class AppSettings(
    val webhookUrl: String = "",
    val channelLabel: String = "#gsm-notifications",
    val deviceName: String = "Samsung Galaxy A50s",
    val forwardingEnabled: Boolean = false,
    val allAppsAcknowledged: Boolean = false,
    val hideContent: Boolean = false,
    val maskOtp: Boolean = true,
    val maskContact: Boolean = false,
    val ignoreOngoing: Boolean = true,
    /** Giữ process bằng Foreground Service (notification cố định). */
    val keepAliveEnabled: Boolean = false,
    val filterMode: FilterMode = FilterMode.BLACKLIST,
    val blacklist: Set<String> = emptySet(),
    val whitelist: Set<String> = emptySet(),
    val retentionDays: Int = 7,
) {
    val hasWebhook: Boolean get() = isValidWebhook(webhookUrl)

    fun shouldForwardPackage(packageName: String): Boolean = when (filterMode) {
        FilterMode.BLACKLIST -> packageName !in blacklist
        FilterMode.WHITELIST -> packageName in whitelist
    }

    // Không để webhook lọt vào log qua toString().
    override fun toString(): String = "AppSettings(<redacted>)"

    companion object {
        fun isValidWebhook(url: String): Boolean =
            url.startsWith("https://hooks.slack.com/services/") && url.length > 40
    }
}
