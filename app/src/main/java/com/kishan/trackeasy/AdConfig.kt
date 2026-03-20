package com.kishan.trackeasy

/**
 * Central place for all AdMob IDs. Update the PRODUCTION values with your real IDs from the AdMob
 * console.
 */
object AdConfig {

        /* ── App-level ID (also in AndroidManifest.xml) ── */
        const val APP_ID = "ca-app-pub-4169484162979613~5557568370"

        /* ── Banner Ad Unit IDs ── */
        private const val BANNER_PROD =
                "ca-app-pub-4169484162979613/1155288934" // ← put your real banner ad-unit ID here

        /* ── Interstitial Ad Unit IDs ── */
        private const val INTERSTITIAL_PROD =
                "ca-app-pub-4169484162979613/9108002397" // ← put your real interstitial ad-unit ID
        // here

        /* ── Rewarded Ad Unit IDs ── */
        private const val REWARDED_PROD =
                "ca-app-pub-4169484162979613/3907646609" // ← put your real rewarded ad-unit ID here

        /** Returns the correct banner ad-unit ID. */
        val bannerId: String
                get() = BANNER_PROD

        /** Returns the correct interstitial ad-unit ID. */
        val interstitialId: String
                get() = INTERSTITIAL_PROD

        /** Returns the correct rewarded ad-unit ID. */
        val rewardedId: String
                get() = REWARDED_PROD
}
