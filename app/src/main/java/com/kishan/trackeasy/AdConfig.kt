package com.kishan.trackeasy

/**
 * Central place for all AdMob IDs.
 * Sanitized with official Google Sample Test Ad Unit IDs for open-source repository.
 */
object AdConfig {

        /* ── App-level ID (also in AndroidManifest.xml) ── */
        const val APP_ID = "ca-app-pub-3940256099942544~3347511713"

        /* ── Banner Ad Unit IDs (Google Sample Test ID) ── */
        private const val BANNER_TEST = "ca-app-pub-3940256099942544/6300978111"

        /* ── Interstitial Ad Unit IDs (Google Sample Test ID) ── */
        private const val INTERSTITIAL_TEST = "ca-app-pub-3940256099942544/1033173712"

        /* ── Rewarded Ad Unit IDs (Google Sample Test ID) ── */
        private const val REWARDED_TEST = "ca-app-pub-3940256099942544/5224354917"

        /** Returns the correct banner ad-unit ID. */
        val bannerId: String
                get() = BANNER_TEST

        /** Returns the correct interstitial ad-unit ID. */
        val interstitialId: String
                get() = INTERSTITIAL_TEST

        /** Returns the correct rewarded ad-unit ID. */
        val rewardedId: String
                get() = REWARDED_TEST
}
