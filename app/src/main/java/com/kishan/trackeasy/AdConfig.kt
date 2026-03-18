package com.kishan.trackeasy

/**
 * Central place for all AdMob IDs. Update the PRODUCTION values with your real IDs from the AdMob
 * console.
 */
object AdConfig {

        /* ── App-level ID (also in AndroidManifest.xml) ── */
        const val APP_ID = "ca-app-pub-4169484162979613~5557568370"

        /* ── Banner Ad Unit IDs ── */
        private const val BANNER_TEST = "ca-app-pub-3940256099942544/6300978111"
        private const val BANNER_PROD =
                "ca-app-pub-4169484162979613/1155288934" // ← put your real banner ad-unit ID here

        /* ── Interstitial Ad Unit IDs (for future use) ── */
        // private const val INTERSTITIAL_TEST = "ca-app-pub-3940256099942544/1033173712"
        // private const val INTERSTITIAL_PROD = ""

        /** Returns the correct banner ad-unit ID based on build type. */
        val bannerId: String
                get() = if (BuildConfig.DEBUG) BANNER_PROD else BANNER_TEST
}
