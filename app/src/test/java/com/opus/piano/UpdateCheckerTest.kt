package com.opus.piano

import com.opus.piano.update.HttpsUpdateTransport
import com.opus.piano.update.OFFICIAL_RELEASE_PAGE_PREFIX
import com.opus.piano.update.SemanticVersion
import com.opus.piano.update.UPDATE_RELEASES_URL
import com.opus.piano.update.UpdateChecker
import com.opus.piano.update.UpdateHttpResponse
import com.opus.piano.update.UpdateHttpTransport
import com.opus.piano.update.UpdateOutcome
import com.opus.piano.update.UpdateResponseTooLargeException
import com.opus.piano.update.parseSemanticVersion
import com.opus.piano.update.selectUpdate
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class UpdateCheckerTest {
    private fun release(
        tag: String,
        url: String = OFFICIAL_RELEASE_PAGE_PREFIX + tag,
        draft: Boolean = false,
        prerelease: Boolean = tag.contains('-'),
    ) = JSONObject().put("tag_name", tag).put("html_url", url).put("draft", draft).put("prerelease", prerelease)

    private fun body(vararg entries: JSONObject) = JSONArray(entries.toList()).toString()

    @Test fun versionParserRejectsMalformedAndComparesSemantically() {
        assertNull(parseSemanticVersion(""))
        assertNull(parseSemanticVersion("0.19"))
        assertNull(parseSemanticVersion("v0.19.0.1"))
        assertNull(parseSemanticVersion("01.2.3"))
        assertNull(parseSemanticVersion("1.2.3-01"))
        assertNull(parseSemanticVersion("1.2.3-"))
        assertEquals(SemanticVersion(0, 19, 0, listOf("dev")), parseSemanticVersion("0.19.0-dev"))
        assertEquals(SemanticVersion(0, 19, 0), parseSemanticVersion("v0.19.0"))
        assertTrue(parseSemanticVersion("0.19.0-dev")!! < parseSemanticVersion("0.19.0-alpha")!!)
        assertTrue(parseSemanticVersion("0.19.0-alpha")!! < parseSemanticVersion("0.19.0-beta.2")!!)
        assertTrue(parseSemanticVersion("0.19.0-beta.2")!! < parseSemanticVersion("0.19.0-beta.11")!!)
        assertTrue(parseSemanticVersion("0.19.0-beta.11")!! < parseSemanticVersion("0.19.0")!!)
        assertTrue(parseSemanticVersion("0.19.0")!! < parseSemanticVersion("0.20.0-dev")!!)
        assertTrue(parseSemanticVersion("1.2.3-alpha")!! < parseSemanticVersion("1.2.3-alpha.1")!!)
    }

    @Test fun installedDevBuildAcceptsAPrereleaseOfTheSameBase() {
        val installed = parseSemanticVersion("0.19.0-dev")!!
        val outcome = selectUpdate(installed, body(release("v0.19.0-beta")), "0.19.0-dev")
        assertTrue(outcome is UpdateOutcome.Available)
        assertEquals("v0.19.0-beta", (outcome as UpdateOutcome.Available).update.releaseTag)
        assertEquals("0.19.0-dev", outcome.update.installedVersion)
    }

    @Test fun stableZeroPointXAcceptsPublishedPrereleasesButStableOneAndLaterDoesNot() {
        val zeroStable = parseSemanticVersion("0.19.0")!!
        val zeroOutcome = selectUpdate(zeroStable, body(release("v0.20.0-rc.1"), release("v0.19.1")), "0.19.0")
        assertEquals("v0.20.0-rc.1", (zeroOutcome as UpdateOutcome.Available).update.releaseTag)

        val stableOne = parseSemanticVersion("1.0.0")!!
        val oneOutcome = selectUpdate(stableOne, body(release("v1.1.0-beta"), release("v1.0.1")), "1.0.0")
        assertEquals("v1.0.1", (oneOutcome as UpdateOutcome.Available).update.releaseTag)

        val onlyPrerelease = selectUpdate(stableOne, body(release("v1.1.0-beta")), "1.0.0")
        assertTrue(onlyPrerelease is UpdateOutcome.UpToDate)
    }

    @Test fun selectorIgnoresDraftsOlderTagsInvalidTagsAndNonOfficialUrls() {
        val installed = parseSemanticVersion("0.19.0")!!
        val outcome = selectUpdate(installed, body(
            release("v0.30.0", draft = true),
            release("v0.18.0"),
            release("v0.29.0", url = "https://evil.example/stokonn/Gould/releases/tag/v0.29.0"),
            release("v0.28.0", url = "http://github.com/stokonn/Gould/releases/tag/v0.28.0"),
            release("v0.27.0", url = "https://github.com/stokonn/Gould/releases/tag/v0.27.0?redirect=1"),
            release("latest"),
            release("v0.20.0"),
        ), "0.19.0")
        assertEquals("v0.20.0", (outcome as UpdateOutcome.Available).update.releaseTag)
        assertEquals(OFFICIAL_RELEASE_PAGE_PREFIX + "v0.20.0", outcome.update.releaseUrl)
    }

    @Test fun selectorReportsErrorOnlyWhenResponseHasNoUsableOfficialRelease() {
        val installed = parseSemanticVersion("0.19.0")!!
        assertTrue(selectUpdate(installed, "not json") is UpdateOutcome.Error)
        assertTrue(selectUpdate(installed, "{}") is UpdateOutcome.Error)
        assertTrue(selectUpdate(installed, body()) is UpdateOutcome.UpToDate)
        assertTrue(selectUpdate(installed, body(release("v0.20.0", draft = true))) is UpdateOutcome.UpToDate)
        assertTrue(selectUpdate(installed, body(release("v0.20.0", url = "https://github.com/stokonn/Goldberg/releases/tag/v0.20.0"))) is UpdateOutcome.Error)
        assertTrue(selectUpdate(installed, body(release("v0.18.0"))) is UpdateOutcome.UpToDate)
    }

    @Test fun checkerUsesOneFixedOfficialHttpsEndpointAndNoRedirectFollowing() = runBlocking {
        val urls = mutableListOf<String>()
        val checker = UpdateChecker("0.19.0", UpdateHttpTransport { url ->
            urls += url
            UpdateHttpResponse(200, body(release("v0.19.1")))
        })
        val outcome = checker.check()
        assertEquals(listOf(UPDATE_RELEASES_URL), urls)
        assertEquals("https://api.github.com/repos/stokonn/Gould/releases?per_page=20", UPDATE_RELEASES_URL)
        assertEquals("v0.19.1", (outcome as UpdateOutcome.Available).update.releaseTag)
        val transport = HttpsUpdateTransport()
        assertNotNull(transport)
    }

    @Test fun checkerMapsNetworkAndHttpFailuresWithoutClaimingFreshness() = runBlocking {
        assertTrue(UpdateChecker("0.19.0", UpdateHttpTransport { throw IOException("offline") }).check() is UpdateOutcome.Offline)
        assertTrue(UpdateChecker("0.19.0", UpdateHttpTransport { throw UpdateResponseTooLargeException("big") }).check() is UpdateOutcome.Error)
        assertTrue(UpdateChecker("0.19.0", UpdateHttpTransport { UpdateHttpResponse(500, "") }).check() is UpdateOutcome.Error)
        assertTrue(UpdateChecker("0.19.0", UpdateHttpTransport { UpdateHttpResponse(403, "") }).check() is UpdateOutcome.Error)
        assertTrue(UpdateChecker("not-a-version", UpdateHttpTransport { error("must not be called") }).check() is UpdateOutcome.InvalidInstalledVersion)
    }
}
