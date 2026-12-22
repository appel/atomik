package com.example.ntp

import androidx.annotation.StringRes
import com.example.R

/**
 * Curated high-precision public NTP servers and automatic multi-server mode.
 */
enum class NtpServerOption(
    val id: String,
    val displayHost: String,
    val hostsToQuery: List<String>,
    @StringRes val descriptionRes: Int
) {
    AUTO(
        id = "auto",
        displayHost = "Auto Best",
        hostsToQuery = listOf(
            "time.google.com",
            "time.cloudflare.com",
            "pool.ntp.org",
            "time.nist.gov"
        ),
        descriptionRes = R.string.server_auto_desc
    ),
    GOOGLE(
        id = "google",
        displayHost = "time.google.com",
        hostsToQuery = listOf("time.google.com"),
        descriptionRes = R.string.server_google_desc
    ),
    CLOUDFLARE(
        id = "cloudflare",
        displayHost = "time.cloudflare.com",
        hostsToQuery = listOf("time.cloudflare.com"),
        descriptionRes = R.string.server_cloudflare_desc
    ),
    NIST(
        id = "nist",
        displayHost = "time.nist.gov",
        hostsToQuery = listOf("time.nist.gov"),
        descriptionRes = R.string.server_nist_desc
    ),
    NTP_POOL(
        id = "pool",
        displayHost = "pool.ntp.org",
        hostsToQuery = listOf("pool.ntp.org"),
        descriptionRes = R.string.server_pool_desc
    );

    companion object {
        fun fromId(id: String?): NtpServerOption =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}
