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

@Serializable
data class BackendMobileReleaseDto(
    val id: Int = 0,
    val platform: String = "android",
    val channel: String = "stable",
    val versionCode: Int = 0,
    val versionName: String = "",
    val minSupportedVersionCode: Int = 1,
    val mandatory: Boolean = false,
    val apkUrl: String = "",
    val fileName: String = "",
    val sizeBytes: Long = 0L,
    val sha256: String = "",
    val changelog: String = "",
    val source: String = "",
    val isActive: Boolean = true,
    val downloadsCount: Int = 0,
    val publishedAt: String = ""
)

@Serializable
data class BackendMobileVersionResponse(
    val ok: Boolean = false,
    val packageName: String = "",
    val repositoryUrl: String = "",
    val githubRepo: String = "",
    val channel: String = "stable",
    val currentVersionCode: Int? = null,
    val currentVersionName: String? = null,
    val latest: BackendMobileReleaseDto? = null,
    val updateAvailable: Boolean = false,
    val forceUpdate: Boolean = false,
    val downloadEndpoint: String = ""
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
    val publishedAt: String,
    val versionCode: Int? = null,
    val minSupportedVersionCode: Int = 1,
    val mandatory: Boolean = false,
    val forceUpdate: Boolean = false,
    val sha256: String = "",
    val source: String = "github"
)

data class BackendVersionParseOutcome(
    val update: AvailableAppUpdate?,
    val latestKnownVersionName: String?,
    val minSupportedVersionCode: Int
)

object AppUpdateVersionHelper {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val leadingPrefixRegex = Regex("""^[vV]+""")
    private val digitSegmentRegex = Regex("""^\d+""")
    private val sha256HexRegex = Regex("""^[a-fA-F0-9]{64}$""")
    private val sha256BodyRegex = Regex("""(?:sha256|sha-256)[*`]*\s*[:=]\s*[*`]*([a-fA-F0-9]{64})""", RegexOption.IGNORE_CASE)
    private val minCodeBodyRegex = Regex("""(?:minSupportedVersionCode|min_supported_version_code)[*`]*\s*[:=#]\s*[*`]*(\d+)""", RegexOption.IGNORE_CASE)
    private val mandatoryBodyRegex = Regex("""mandatory[*`]*\s*[:=]\s*[*`]*(true|1|si|sí)""", RegexOption.IGNORE_CASE)
    private val versionCodeBodyRegex = Regex("""(?:versionCode|version_code)[*`]*\s*[:=#]\s*[*`]*(\d+)""", RegexOption.IGNORE_CASE)
    private val htmlCommentRegex = Regex("""<!--.*?-->""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val internalNoiseLineRegex = Regex(
        """(?i)(keystore|\.jks\b|\bapk\b|\.aab\b|mapping\.txt|github\s*secrets?|firmad[oa]\s+con|^\s*[-*]?\s*`?(?:versionCode|minSupportedVersionCode|mandatory|sha256|sha-256)\s*[:=]|^\s*\*\*Full Changelog\*\*:|^\s*Release automática de\s+)"""
    )

    fun sanitizeReleaseNotes(raw: String): String {
        val withoutComments = raw.replace(htmlCommentRegex, "")
        val cleanedLines = withoutComments
            .lines()
            .map { it.trimEnd() }
            .filter { line ->
                val trimmed = line.trim()
                trimmed.isEmpty() || !internalNoiseLineRegex.containsMatchIn(trimmed)
            }
        return cleanedLines
            .joinToString("\n")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }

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

    fun semverToVersionCode(raw: String): Int? {
        val parts = normalizeVersionParts(raw)
        if (parts.isEmpty()) return null
        val major = parts.getOrElse(0) { 0 }
        val minor = parts.getOrElse(1) { 0 }
        val patch = parts.getOrElse(2) { 0 }
        val code = major * 10000 + minor * 100 + patch
        return code.takeIf { it > 0 }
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

    fun normalizeSha256(raw: String?): String {
        val cleaned = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return if (sha256HexRegex.matches(cleaned)) cleaned else ""
    }

    fun extractSha256FromText(text: String): String {
        val match = sha256BodyRegex.find(text) ?: return ""
        return normalizeSha256(match.groupValues.getOrNull(1))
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

    fun parseBackendVersionResponse(
        rawJson: String,
        currentVersionName: String,
        currentVersionCode: Int
    ): BackendVersionParseOutcome? {
        val dto = runCatching {
            json.decodeFromString<BackendMobileVersionResponse>(rawJson)
        }.getOrNull() ?: return null
        if (!dto.ok) return null

        val latest = dto.latest ?: return BackendVersionParseOutcome(
            update = null,
            latestKnownVersionName = null,
            minSupportedVersionCode = 1
        )

        val cleanRemoteName = cleanVersionString(latest.versionName).ifBlank { latest.versionName.trim() }
        val tag = if (cleanRemoteName.startsWith("v", ignoreCase = true)) {
            cleanRemoteName
        } else {
            "v$cleanRemoteName"
        }
        val downloadUrl = latest.apkUrl.trim().ifBlank { dto.downloadEndpoint.trim() }
        if (downloadUrl.isBlank()) {
            return BackendVersionParseOutcome(
                update = null,
                latestKnownVersionName = cleanRemoteName,
                minSupportedVersionCode = latest.minSupportedVersionCode
            )
        }

        // Consider update available if backend says so OR local version comparison detects a newer release
        val isNewerByCode = latest.versionCode > 0 && currentVersionCode > 0 && latest.versionCode > currentVersionCode
        val isNewerByName = isNewerVersion(cleanRemoteName, currentVersionName)
        val shouldOffer = (dto.updateAvailable && (isNewerByCode || isNewerByName)) || isNewerByCode || isNewerByName

        if (!shouldOffer) {
            return BackendVersionParseOutcome(
                update = null,
                latestKnownVersionName = cleanRemoteName,
                minSupportedVersionCode = latest.minSupportedVersionCode
            )
        }

        val isForced = dto.forceUpdate ||
            latest.mandatory ||
            (currentVersionCode > 0 && latest.minSupportedVersionCode > currentVersionCode)

        val repoUrl = dto.repositoryUrl.trim().trimEnd('/')
        val htmlUrl = if (repoUrl.isNotBlank()) "$repoUrl/releases/tag/$tag" else ""

        val update = AvailableAppUpdate(
            tagName = tag,
            versionName = cleanRemoteName,
            title = "HIfa Couple App $tag",
            releaseNotes = sanitizeReleaseNotes(latest.changelog),
            downloadUrl = downloadUrl,
            assetName = latest.fileName.trim().ifBlank { "HIfa-Couple-App-$tag.apk" },
            assetSizeBytes = latest.sizeBytes,
            htmlUrl = htmlUrl,
            publishedAt = latest.publishedAt.trim(),
            versionCode = latest.versionCode.takeIf { it > 0 },
            minSupportedVersionCode = latest.minSupportedVersionCode.coerceAtLeast(1),
            mandatory = latest.mandatory,
            forceUpdate = isForced,
            sha256 = normalizeSha256(latest.sha256),
            source = latest.source.trim().ifBlank { "backend" }
        )

        return BackendVersionParseOutcome(
            update = update,
            latestKnownVersionName = cleanRemoteName,
            minSupportedVersionCode = latest.minSupportedVersionCode
        )
    }

    fun toAvailableUpdate(
        release: GitHubReleaseDto,
        currentVersionName: String,
        allowPrerelease: Boolean = false,
        currentVersionCode: Int = 0,
        minSupportedVersionCodeHint: Int = 1
    ): AvailableAppUpdate? {
        if (release.draft) return null
        if (release.prerelease && !allowPrerelease) return null
        val tag = release.tag_name.trim()
        if (tag.isBlank() || !isNewerVersion(tag, currentVersionName)) return null
        val apkAsset = pickApkAsset(release.assets) ?: return null
        val cleanVersion = cleanVersionString(tag).ifBlank { tag }
        val body = release.body.trim()
        val sha256 = extractSha256FromText(body)
        val parsedMinCode = minCodeBodyRegex.find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: minSupportedVersionCodeHint
        val parsedMandatory = mandatoryBodyRegex.containsMatchIn(body)
        val parsedVersionCode = versionCodeBodyRegex.find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: semverToVersionCode(cleanVersion)
        val isForced = parsedMandatory || (currentVersionCode > 0 && parsedMinCode > currentVersionCode)

        return AvailableAppUpdate(
            tagName = tag,
            versionName = cleanVersion,
            title = release.name.trim().ifBlank { "HIfa Couple App $tag" },
            releaseNotes = sanitizeReleaseNotes(body),
            downloadUrl = apkAsset.browser_download_url.trim(),
            assetName = apkAsset.name.trim(),
            assetSizeBytes = apkAsset.size,
            htmlUrl = release.html_url.trim(),
            publishedAt = release.published_at.trim(),
            versionCode = parsedVersionCode,
            minSupportedVersionCode = parsedMinCode.coerceAtLeast(1),
            mandatory = parsedMandatory,
            forceUpdate = isForced,
            sha256 = sha256,
            source = "github"
        )
    }

    fun parseSingleRelease(
        rawJson: String,
        currentVersionName: String,
        allowPrerelease: Boolean = false,
        currentVersionCode: Int = 0,
        minSupportedVersionCodeHint: Int = 1
    ): AvailableAppUpdate? {
        val dto = runCatching { json.decodeFromString<GitHubReleaseDto>(rawJson) }.getOrNull() ?: return null
        return toAvailableUpdate(
            release = dto,
            currentVersionName = currentVersionName,
            allowPrerelease = allowPrerelease,
            currentVersionCode = currentVersionCode,
            minSupportedVersionCodeHint = minSupportedVersionCodeHint
        )
    }

    fun findLatestUpdateFromList(
        rawJson: String,
        currentVersionName: String,
        allowPrerelease: Boolean = false,
        currentVersionCode: Int = 0,
        minSupportedVersionCodeHint: Int = 1
    ): AvailableAppUpdate? {
        val releases = runCatching { json.decodeFromString<List<GitHubReleaseDto>>(rawJson) }.getOrNull()
            ?: return null
        return releases
            .asSequence()
            .mapNotNull {
                toAvailableUpdate(
                    release = it,
                    currentVersionName = currentVersionName,
                    allowPrerelease = allowPrerelease,
                    currentVersionCode = currentVersionCode,
                    minSupportedVersionCodeHint = minSupportedVersionCodeHint
                )
            }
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
