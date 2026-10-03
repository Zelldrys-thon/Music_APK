package com.auralis.music.data.source.remote.api

import com.auralis.music.data.source.remote.dto.iTunesSearchResponseDto
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Secondary metadata API client (Apple iTunes Search API)
 * Public, free, compliant, no authorization secret required.
 */
interface MetadataApiService {

    @GET("search")
    suspend fun searchTrackMetadata(
        @Query("term") term: String,
        @Query("entity") entity: String = "song",
        @Query("limit") limit: Int = 1
    ): iTunesSearchResponseDto
}
