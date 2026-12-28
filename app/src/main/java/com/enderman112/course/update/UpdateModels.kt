package com.enderman112.course.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

data class UpdateVersion(val major: Int, val minor: Int, val patch: Int) : Comparable<UpdateVersion> {
    override fun compareTo(other: UpdateVersion): Int =
        compareValuesBy(this, other, UpdateVersion::major, UpdateVersion::minor, UpdateVersion::patch)

    override fun toString(): String = "$major.$minor.$patch"
}

fun parseUpdateVersion(input: String): UpdateVersion? {
    val trimmed = input.trim().removePrefix("v").removePrefix("V")
    val match = Regex("""^(\d+)\.(\d+)\.(\d+)(?:[-+].*)?$""").matchEntire(trimmed) ?: return null
    return UpdateVersion(
        match.groupValues[1].toIntOrNull() ?: return null,
        match.groupValues[2].toIntOrNull() ?: return null,
        match.groupValues[3].toIntOrNull() ?: return null,
    )
}

fun UpdateVersion.isNewerThan(other: UpdateVersion): Boolean = this > other

data class AvailableUpdate(
    val versionName: String,
    val tagName: String,
    val title: String,
    val notes: String,
    val releaseUrl: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val sha256: String,
)

class UpdateException(message: String) : Exception(message)

@Serializable
internal data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubReleaseAssetDto> = emptyList(),
)

@Serializable
internal data class GitHubReleaseAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0,
    val digest: String? = null,
)
