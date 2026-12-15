package pl.edu.prz.arcadhd.bench

import org.junit.Assert.*
import org.junit.Test

class BenchMetadataTest {
    @Test
    fun deviceAllowlistAndMissingValues() {
        val data = benchDeviceMetadata("Example", "Test phone", "17", 37)
        assertEquals(setOf("manufacturer", "model", "android_version", "sdk_int"), data.keys)
        assertEquals("Test phone", data["model"])
        assertEquals(37, data["sdk_int"])
        assertTrue(benchDeviceMetadata("", "", "", 0).values.all { it == null })
    }

    @Test
    fun gitProvenanceDistinguishesDirtyAndUnknown() {
        val sha = "a".repeat(40)
        assertEquals(sha, benchBuildProvenance(sha, "clean", 1)["git_sha"])
        assertEquals("dirty", benchBuildProvenance(sha, "dirty", 1)["git_worktree_state"])
        assertEquals("unknown", benchBuildProvenance(sha, "other", 1)["git_worktree_state"])
        assertEquals("unknown", benchBuildProvenance("", "clean", 1)["git_worktree_state"])
        assertNull(benchBuildProvenance("invalid", "clean", 1)["git_sha"])
        assertEquals(2, benchBuildProvenance(sha, "clean", 2)["version_code"])
    }

    @Test
    fun refreshRateIsFinitePositiveOrMissing() {
        assertEquals(120.0, benchRefreshHz(120f)!!, 0.0)
        assertEquals(59.94f.toDouble(), benchRefreshHz(59.94f)!!, 0.0)
        listOf(null, 0f, -1f, Float.NaN, Float.POSITIVE_INFINITY).forEach {
            assertNull(benchRefreshHz(it))
        }
    }
}
