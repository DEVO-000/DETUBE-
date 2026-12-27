package com.nothingtube.app.data

import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.os.Build

class NightAudioProcessor {
    private var dynamics: DynamicsProcessing? = null
    private var fallbackEnhancer: LoudnessEnhancer? = null

    fun attach(audioSessionId: Int) {
        release()
        if (audioSessionId <= 0) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val cfg = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    1,
                    false, 0,
                    true, 1,
                    false, 0,
                    true
                ).build()
                val dp = DynamicsProcessing(0, audioSessionId, cfg)
                val mbc = DynamicsProcessing.Mbc(true, true, 1)
                val band = DynamicsProcessing.MbcBand(
                    true,
                    20_000f,
                    18f,
                    280f,
                    2.2f,
                    -18f,
                    10f,
                    -48f,
                    2.0f,
                    0.0f,
                    0.0f
                )
                mbc.setBand(0, band)
                dp.setMbcAllChannelsTo(mbc)
                val limiter = DynamicsProcessing.Limiter(
                    true,
                    true,
                    0,
                    5f,
                    120f,
                    6f,
                    -3.5f,
                    0f
                )
                dp.setLimiterAllChannelsTo(limiter)
                dp.setInputGainAllChannelsTo(0f)
                dp.enabled = true
                dynamics = dp
                return
            } catch (_: Throwable) {
                release()
            }
        }
        try {
            fallbackEnhancer = LoudnessEnhancer(audioSessionId).apply {
                setTargetGain(120)
                enabled = true
            }
        } catch (_: Throwable) {
        }
    }

    fun release() {
        try {
            dynamics?.enabled = false
            dynamics?.release()
        } catch (_: Throwable) {
        }
        dynamics = null
        try {
            fallbackEnhancer?.enabled = false
            fallbackEnhancer?.release()
        } catch (_: Throwable) {
        }
        fallbackEnhancer = null
    }
}
