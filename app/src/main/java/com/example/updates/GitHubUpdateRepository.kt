package com.example.updates

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GitHubReleaseDto(
    @Json(name = "id") val id: Long,
    @Json(name = "tag_name") val tagName: String,
    @Json(name = "name") val name: String?,
    @Json(name = "body") val body: String?,
    @Json(name = "html_url") val htmlUrl: String,
    @Json(name = "published_at") val publishedAt: String?,
    @Json(name = "assets") val assets: List<GitHubAssetDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class GitHubAssetDto(
    @Json(name = "name") val name: String,
    @Json(name = "browser_download_url") val downloadUrl: String,
    @Json(name = "size") val size: Long,
)

interface GitHubReleasesApi {
    @Headers("Accept: application/vnd.github+json")
    @GET("repos/{owner}/{repo}/releases")
    suspend fun getReleases(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
    ): List<GitHubReleaseDto>
}

data class VersionEntry(
    val versionName: String,
    val buildLabel: String,
    val dateLabel: String,
    val notes: String,
    val apkDownloadUrl: String? = null,
    val releasePageUrl: String? = null,
    val isRemote: Boolean = false,
)

object LocalVersionHistory {
    val entries: List<VersionEntry> = listOf(
        VersionEntry(
            versionName = "1.0.2",
            buildLabel = "Build #3",
            dateLabel = "Fix aggiornamenti APK",
            notes = "Risolto il conflitto di firma nelle build GitHub Actions usando sempre una chiave fissa coerente (con supporto Release firmato per ridurre gli avvisi di Play Protect) e visualizzazione dell'impronta SHA-256 in app.",
            isRemote = false
        ),
        VersionEntry(
            versionName = "1.0.1",
            buildLabel = "Build #2",
            dateLabel = "Aggiornamento lettura",
            notes = "Lettura continua a tutto schermo frase per frase con scorrimento fluido, tap per pausa, posizionamento in pausa, slider velocità moderno in basso e rinomina completa del progetto in Voce.",
            isRemote = false
        ),
        VersionEntry(
            versionName = "1.0.0",
            buildLabel = "Build #1",
            dateLabel = "Versione iniziale",
            notes = "Lettore TTS scuro minimale con swipe verticale, riproduzione in background, catalogo voci italiane open (Piper VITS), ricezione testi condivisi, modulo separato vocali WhatsApp e workflow APK automatico su GitHub.",
            isRemote = false
        )
    )
}

object GitHubUpdateRepository {

    private val api: GitHubReleasesApi by lazy {
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
        Retrofit.Builder()
            .baseUrl("https://api.github.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GitHubReleasesApi::class.java)
    }

    suspend fun fetchReleases(repoSlug: String): Result<List<VersionEntry>> {
        val cleaned = repoSlug
            .trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trim('/')
        val parts = cleaned.split('/')
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            return Result.failure(IllegalArgumentException("Usa il formato utente/repository (es. mario/voce-app)"))
        }

        return runCatching {
            val releases = api.getReleases(parts[0], parts[1])
            releases.map { dto ->
                val apkAsset = dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                val cleanTag = dto.tagName.removePrefix("v").removePrefix("V")
                VersionEntry(
                    versionName = cleanTag,
                    buildLabel = dto.tagName,
                    dateLabel = dto.publishedAt?.take(10) ?: "GitHub Release",
                    notes = dto.body?.trim().takeIf { !it.isNullOrBlank() }
                        ?: dto.name?.trim().takeIf { !it.isNullOrBlank() }
                        ?: "Build APK compilata automaticamente su GitHub Actions.",
                    apkDownloadUrl = apkAsset?.downloadUrl,
                    releasePageUrl = dto.htmlUrl,
                    isRemote = true
                )
            }
        }
    }

    fun isRemoteNewer(remoteVersion: String, currentVersion: String): Boolean {
        val remoteNums = extractNumericParts(remoteVersion)
        val currentNums = extractNumericParts(currentVersion)
        val maxLen = maxOf(remoteNums.size, currentNums.size)
        for (i in 0 until maxLen) {
            val r = remoteNums.getOrElse(i) { 0 }
            val c = currentNums.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private fun extractNumericParts(version: String): List<Int> {
        return Regex("\\d+")
            .findAll(version)
            .mapNotNull { it.value.toIntOrNull() }
            .toList()
    }
}
