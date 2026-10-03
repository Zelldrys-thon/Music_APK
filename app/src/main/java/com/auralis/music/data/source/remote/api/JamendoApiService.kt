package com.auralis.music.data.source.remote.api

import com.auralis.music.data.source.remote.dto.JamendoResponseDto
import com.auralis.music.data.source.remote.dto.JamendoTrackDto
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Retrofit contract for Jamendo REST API v3.0.
 * Ready for real network calls in subsequent steps.
 */
interface JamendoApiService {

    @GET("tracks/")
    suspend fun getTrendingTracks(
        @Query("client_id") clientId: String,
        @Query("format") format: String = "json",
        @Query("limit") limit: Int = 20,
        @Query("order") order: String = "popularity_total",
        @Query("include") include: String = "musicinfo",
        @Query("audioformat") audioFormat: String = "mp32"
    ): JamendoResponseDto<JamendoTrackDto>

    @GET("tracks/")
    suspend fun getDiscoveryTracks(
        @Query("client_id") clientId: String,
        @Query("format") format: String = "json",
        @Query("limit") limit: Int = 20,
        @Query("featured") featured: Int = 1,
        @Query("include") include: String = "musicinfo",
        @Query("audioformat") audioFormat: String = "mp32"
    ): JamendoResponseDto<JamendoTrackDto>

    @GET("tracks/")
    suspend fun getTracksByTag(
        @Query("client_id") clientId: String,
        @Query("tags") tags: String,
        @Query("format") format: String = "json",
        @Query("limit") limit: Int = 20,
        @Query("include") include: String = "musicinfo",
        @Query("audioformat") audioFormat: String = "mp32"
    ): JamendoResponseDto<JamendoTrackDto>

    @GET("tracks/")
    suspend fun searchTracks(
        @Query("client_id") clientId: String,
        @Query("namesearch") query: String,
        @Query("format") format: String = "json",
        @Query("limit") limit: Int = 25,
        @Query("include") include: String = "musicinfo",
        @Query("audioformat") audioFormat: String = "mp32"
    ): JamendoResponseDto<JamendoTrackDto>
}
