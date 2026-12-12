package com.example.hifa.franco.calegari.core.updater

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

@Serializable
data class GitHubReleaseAssetDto(
    val name: String = "",
    val browser_download_url: String = "",
    val size: Long = 0L,
    val content_type: String = ""
)

@Serializable
data class GitHubReleaseDto(
    val tag_name: String = "",
    val name: String = "",
    val body: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val html_url: String = "",
    val published_at: String = "",
    val assets: List<GitHubReleaseAssetDto> = emptyList()
)

data class AvailableAppUpdate(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val assetName: String,
    val assetSizeBytes: Long,
    val htmlUrl: String,
    val publishedAt: String
)

object AppUpdateVersionHelper {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val leadingPrefixRegex = Regex("""^[vV]+""")
    private val digitSegmentRegex = Regex("""^\d+""")

    fun cleanVersionString(raw: String): String {
        return raw.trim()
            .replace(leadingPrefixRegex, "")
            .substringBefore('+')
            .substringBefore('-')
            .trim()
    }

    fun normalizeVersionParts(raw: String): List<Int> {
        val cleaned = cleanVersionString(raw)
        if (cleaned.isBlank()) return emptyList()
        return cleaned.split('.').map { segment ->
            digitSegmentRegex.find(segment.trim())?.value?.toIntOrNull() ?: 0
        }
    }

    fun isNewerVersion(remoteVersionOrTag: String, currentVersionName: String): Boolean {
        val remoteParts = normalizeVersionParts(remoteVersionOrTag)
        val currentParts = normalizeVersionParts(currentVersionName)
        if (remoteParts.isEmpty() || currentParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val remote = remoteParts.getOrElse(i) { 0 }
            val current = currentParts.getOrElse(i) { 0 }
            if (remote > current) return true
            if (remote < current) return false
        }
        return false
    }

    fun pickApkAsset(assets: List<GitHubReleaseAssetDto>): GitHubReleaseAssetDto? {
        val apkAssets = assets.filter {
            it.browser_download_url.isNotBlank() &&
                it.name.trim().lowercase(Locale.ROOT).endsWith(".apk")
        }
        if (apkAssets.isEmpty()) return null
        return apkAssets.firstOrNull {
            val lower = it.name.lowercase(Locale.ROOT)
            !lower.contains("debug") && !lower.contains("unsigned")
        } ?: apkAssets.firstOrNull {
            !it.name.lowercase(Locale.ROOT).contains("debug")
        } ?: apkAssets.first()
    }

    fun toAvailableUpdate(
        release: GitHubReleaseDto,
        currentVersionName: String,
        allowPrerelease: Boolean = false
    ): AvailableAppUpdate? {
        if (release.draft) return null
        if (release.prerelease && !allowPrerelease) return null
        val tag = release.tag_name.trim()
        if (tag.isBlank() || !isNewerVersion(tag, currentVersionName)) return null
        val apkAsset = pickApkAsset(release.assets) ?: return null
        val cleanVersion = cleanVersionString(tag).ifBlank { tag }
        return AvailableAppUpdate(
            tagName = tag,
            versionName = cleanVersion,
            title = release.name.trim().ifBlank { "HIfa Couple App $tag" },
            releaseNotes = release.body.trim(),
            downloadUrl = apkAsset.browser_download_url.trim(),
            assetName = apkAsset.name.trim(),
            assetSizeBytes = apkAsset.size,
            htmlUrl = release.html_url.trim(),
            publishedAt = release.published_at.trim()
        )
    }

    fun parseSingleRelease(
        rawJson: String,
        currentVersionName: String,
        allowPrerelease: Boolean = false
    ): AvailableAppUpdate? {
        val dto = runCatching { json.decodeFromString<GitHubReleaseDto>(rawJson) }.getOrNull() ?: return null
        return toAvailableUpdate(dto, currentVersionName, allowPrerelease)
    }

    fun findLatestUpdateFromList(
        rawJson: String,
        currentVersionName: String,
        allowPrerelease: Boolean = false
    ): AvailableAppUpdate? {
        val releases = runCatching { json.decodeFromString<List<GitHubReleaseDto>>(rawJson) }.getOrNull()
            ?: return null
        return releases
            .asSequence()
            .mapNotNull { toAvailableUpdate(it, currentVersionName, allowPrerelease) }
            .maxWithOrNull { a, b ->
                val aParts = normalizeVersionParts(a.tagName)
                val bParts = normalizeVersionParts(b.tagName)
                val maxLen = maxOf(aParts.size, bParts.size)
                var cmp = 0
                for (i in 0 until maxLen) {
                    val av = aParts.getOrElse(i) { 0 }
                    val bv = bParts.getOrElse(i) { 0 }
                    if (av != bv) {
                        cmp = av.compareTo(bv)
                        break
                    }
                }
                cmp
            }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return ""
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
        }
    }
}
