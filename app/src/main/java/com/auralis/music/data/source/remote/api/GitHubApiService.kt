package com.auralis.music.data.source.remote.api

import com.auralis.music.data.source.remote.dto.GitHubReleaseDto
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path

interface GitHubApiService {

    @GET("repos/{owner}/{repo}/releases/latest")
    suspend fun getLatestRelease(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Header("Authorization") authHeader: String? = null,
        @Header("Accept") acceptHeader: String = "application/vnd.github.v3+json"
    ): GitHubReleaseDto
}
