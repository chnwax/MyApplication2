package com.example.myapplication

import kotlinx.serialization.Serializable

@Serializable object Tabs
@Serializable object Downloads
@Serializable object Settings
@Serializable object History
@Serializable object Secret
@Serializable data class Details(val seriesName: String)
@Serializable data class Player(val seriesName: String, val episodeIdx: Int)
