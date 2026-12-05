package com.example.data.remote

import retrofit2.http.GET
import retrofit2.http.Query

data class ItunesSearchResponse(
    val resultCount: Int = 0,
    val results: List<ItunesPodcastDto> = emptyList()
)

data class ItunesPodcastDto(
    val collectionId: Long = 0L,
    val collectionName: String? = null,
    val artistName: String? = null,
    val feedUrl: String? = null,
    val artworkUrl600: String? = null,
    val artworkUrl100: String? = null,
    val primaryGenreName: String? = null,
    val trackCount: Int? = 0
)

interface ItunesPodcastApi {
    @GET("search")
    suspend fun searchPodcasts(
        @Query("term") term: String,
        @Query("media") media: String = "podcast",
        @Query("entity") entity: String = "podcast",
        @Query("limit") limit: Int = 25
    ): ItunesSearchResponse
}
