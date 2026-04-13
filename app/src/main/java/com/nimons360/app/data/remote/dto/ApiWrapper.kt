package com.nimons360.app.data.remote.dto

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ApiWrapper<T>(
    val data: T
)
