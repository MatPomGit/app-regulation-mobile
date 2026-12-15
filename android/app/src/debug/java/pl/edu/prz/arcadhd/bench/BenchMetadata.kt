package pl.edu.prz.arcadhd.bench

/** Explicit allowlist for engineering export; no per-device identifiers. */
internal fun benchDeviceMetadata(
    manufacturer: String,
    model: String,
    androidVersion: String,
    sdkInt: Int,
): Map<String, Any?> = mapOf(
    "manufacturer" to manufacturer.takeIf { it.isNotBlank() },
    "model" to model.takeIf { it.isNotBlank() },
    "android_version" to androidVersion.takeIf { it.isNotBlank() },
    "sdk_int" to sdkInt.takeIf { it > 0 },
)

internal fun benchBuildProvenance(sha: String, state: String, versionCode: Int): Map<String, Any?> {
    val validSha = sha.takeIf { it.matches(Regex("[0-9a-f]{40}|[0-9a-f]{64}")) }
    return mapOf(
        "git_sha" to validSha,
        "git_worktree_state" to if (validSha != null && state in setOf("clean", "dirty")) state else "unknown",
        "version_code" to versionCode,
    )
}

internal fun benchRefreshHz(value: Float?): Double? =
    value?.takeIf { it.isFinite() && it > 0f }?.toDouble()
