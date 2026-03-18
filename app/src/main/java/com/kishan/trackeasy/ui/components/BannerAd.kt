package com.kishan.trackeasy.ui.components

import android.util.Log
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.kishan.trackeasy.AdConfig
import com.kishan.trackeasy.BuildConfig

/** Reusable Jetpack Compose wrapper for an AdMob Banner Ad. */
@Composable
fun BannerAd(modifier: Modifier = Modifier, adUnitId: String = AdConfig.bannerId) {
        AndroidView(
                modifier = modifier.fillMaxWidth().wrapContentHeight(),
                factory = { context ->
                        AdView(context).apply {
                                setAdSize(AdSize.BANNER)
                                this.adUnitId = adUnitId
                                adListener =
                                        object : AdListener() {
                                                override fun onAdLoaded() {
                                                        if (BuildConfig.DEBUG)
                                                                Log.d(
                                                                        "BannerAd",
                                                                        "Ad loaded successfully"
                                                                )
                                                }
                                                override fun onAdFailedToLoad(error: LoadAdError) {
                                                        if (BuildConfig.DEBUG)
                                                                Log.e(
                                                                        "BannerAd",
                                                                        "Ad failed to load: ${error.message} (code=${error.code})"
                                                                )
                                                }
                                        }
                                loadAd(AdRequest.Builder().build())
                        }
                }
        )
}
