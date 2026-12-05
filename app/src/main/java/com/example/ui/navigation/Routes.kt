package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
object DiscoverRoute

@Serializable
object LibraryRoute

@Serializable
data class ArchiveDetailRoute(val identifier: String)

@Serializable
data class PodcastDetailRoute(val feedUrl: String)
