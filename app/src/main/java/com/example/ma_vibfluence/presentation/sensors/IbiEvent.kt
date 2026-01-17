package com.example.ma_vibfluence.presentation.sensors

data class IbiEvent(
    val timestampMs: Long,
    val ibiMs: Int,
    val status: Int
)