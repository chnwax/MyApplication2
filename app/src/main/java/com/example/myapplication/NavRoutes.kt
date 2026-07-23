package com.example.myapplication

import kotlinx.serialization.Serializable

@Serializable object Tabs
@Serializable object Downloads
@Serializable data class Details(val seriesName: String)
@Serializable data class Player(val seriesName: String, val episodeIdx: Int)
