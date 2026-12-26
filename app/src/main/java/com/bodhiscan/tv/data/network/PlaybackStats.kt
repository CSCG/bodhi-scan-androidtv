package com.bodhiscan.tv.data.network

/** No request, tape identity, timeline position, media metadata or customer fields. */
internal data class PlaybackStats(
    val framesRendered: Int,
    val framesDropped: Int,
    val keyframeSkips: Int,
    val worstDropSample: Int,
    val dropSamples: Int,
    val gaps6To10Seconds: Int,
    val bufferedMsAtDrop: Long?,
    val rebuffers: Int,
    val longestRebufferMs: Long,
    val audioUnderruns: Int,
    val width: Int?,
    val height: Int?,
    val fps: Float?,
    val refreshHz: Float?,
    val decoder: String?,
    val errorCode: Int? = null
)
