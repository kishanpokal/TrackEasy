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

        /* ── Interstitial Ad Unit IDs ── */
        private const val INTERSTITIAL_TEST = "ca-app-pub-3940256099942544/1033173712"
        private const val INTERSTITIAL_PROD =
                "ca-app-pub-4169484162979613/9108002397" // ← put your real interstitial ad-unit ID
        // here

        /* ── Rewarded Ad Unit IDs ── */
        private const val REWARDED_TEST = "ca-app-pub-3940256099942544/5224354917"
        private const val REWARDED_PROD =
                "ca-app-pub-4169484162979613/3907646609" // ← put your real rewarded ad-unit ID here

        /** Returns the correct banner ad-unit ID based on build type. */
        val bannerId: String
                get() = if (BuildConfig.DEBUG) BANNER_PROD else BANNER_TEST

        /** Returns the correct interstitial ad-unit ID based on build type. */
        val interstitialId: String
                get() = if (BuildConfig.DEBUG) INTERSTITIAL_PROD else INTERSTITIAL_TEST

        /** Returns the correct rewarded ad-unit ID based on build type. */
        val rewardedId: String
                get() = if (BuildConfig.DEBUG) REWARDED_PROD else REWARDED_TEST
}
