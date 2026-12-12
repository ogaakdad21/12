package com.rsvx7.vfmitm

data class Flow(
    val id: Long,
    val time: Long,
    val host: String,
    val method: String,
    val url: String,
    val reqHeaders: String,
    val reqBody: String,
    val status: Int,
    val respHeaders: String,
    val respBody: String,
    val error: String?
)