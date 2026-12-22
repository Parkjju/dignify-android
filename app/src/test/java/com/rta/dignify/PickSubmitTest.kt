package com.rta.dignify

import com.rta.dignify.core.network.Api
import com.rta.dignify.core.network.ApiClient
import com.rta.dignify.core.network.ApiException
import com.rta.dignify.core.network.PickDraft
import com.rta.dignify.core.network.TokenStore
import com.rta.dignify.core.network.isConnectionFailure
import com.rta.dignify.feature.picks.PickCover
import com.rta.dignify.feature.picks.PickLink
import com.rta.dignify.feature.picks.PickSettingsState
import com.rta.dignify.feature.picks.PickTitle
import com.rta.dignify.feature.picks.limitedDescription
import com.rta.dignify.feature.picks.PickTrackLike
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/** 픽 올리기·수정의 규칙. 틀려도 화면은 멀쩡해 보이고 남의 눈에 보이는 픽만 잘못된다. */
class PickSubmitTest {

    private class Track(override val trackId: Int) : PickTrackLike {
        override val trackName = "t$trackId"
        override val artistName = "a$trackId"
        override val artworkUrl = "art$trackId"
    }

    private val tracks = listOf(Track(1), Track(2), Track(3))
    private val titleBlocked = ApiException(400, "PICK_TITLE_BLOCKED", "제목을 바꿔 주세요")

    @Test
    fun `overlong paste is cut, not dropped`() {
        assertEquals("가".repeat(30), PickTitle.limited("가".repeat(40)))
        assertEquals("a b", PickTitle.limited("a\nb"))
        assertEquals("가".repeat(29), PickTitle.limited("가".repeat(29) + "🌧"))
        assertEquals("가".repeat(100), limitedDescription("가".repeat(5000)))
        assertEquals("a\nb\nc\ndef", limitedDescription("a\nb\nc\nd\ne\nf"))
    }

    @Test
    fun `직접 고른 앨범은 순서를 바꿔도 그 곡에 남고 빠지면 첫 곡을 따라간다`() {
        val chosen = PickCover.Album(2)
        assertEquals("art2", chosen.url(tracks.reversed()))
        assertEquals(2, chosen.trackId(tracks.reversed()))
        assertEquals("art1", chosen.url(listOf(Track(1), Track(3))))
        assertNull(chosen.trackId(listOf(Track(1), Track(3))))
        // 안 고르면 아무것도 안 보낸다.
        assertEquals("art3", PickCover.Album().url(tracks.reversed()))
        assertNull(PickCover.Album().trackId(tracks))
    }

    @Test
    fun `수정에 들어올 때 커버는 곡의 앨범이거나 올려 둔 사진이다`() {
        assertEquals(PickCover.Album(), PickCover.existing("art1", tracks))
        assertEquals(PickCover.Album(3), PickCover.existing("art3", tracks))
        assertEquals(PickCover.Current("photo"), PickCover.existing("photo", tracks))
        assertEquals(PickCover.Album(), PickCover.existing(null, tracks))
    }

    /** 서버는 커버 셋(사진·곡·그대로)을 같이 보내면 400을 준다. */
    @Test
    fun `커버는 셋 중 하나만 보낸다`() {
        val state = PickSettingsState(editing = true)
        state.cover = PickCover.Current("photo")
        assertEquals(PickDraft("t", listOf(1, 2, 3), keepCover = true), state.draft("t", tracks))
        state.cover = PickCover.Photo(Api.CoverPhoto(9, "photo"))
        assertEquals(PickDraft("t", listOf(1, 2, 3), coverPhotoId = 9), state.draft("t", tracks))
        state.cover = PickCover.Album(2)
        assertEquals(PickDraft("t", listOf(1, 2, 3), coverTrackId = 2), state.draft("t", tracks))
    }

    @Test
    fun `자동 제목이 금칙어에 걸리면 제목 없이 한 번 더 보낸다`() = runTest {
        val sent = mutableListOf<String?>()
        val saved = PickSettingsState(editing = false).submit(tracks, "auto") {
            sent += it.title
            if (it.title != null) throw titleBlocked
        }
        assertEquals(listOf("auto", null), sent)
        assertNull(saved)
    }

    @Test
    fun `직접 쓴 제목이 걸리면 다시 보내지 않는다`() = runTest {
        val sent = mutableListOf<String?>()
        val state = PickSettingsState(editing = false).apply { title = "mine" }
        try {
            state.submit(tracks, "auto") { sent += it.title; throw titleBlocked }
            fail("막힌 제목이 성공으로 보인다")
        } catch (e: ApiException) {
            assertEquals("PICK_TITLE_BLOCKED", e.code)
        }
        assertEquals(listOf<String?>("mine"), sent)
    }

    private fun api(status: HttpStatusCode, body: String, onBody: (String) -> Unit = {}) = ApiClient(
        object : TokenStore { override var tokens: com.rta.dignify.core.network.AuthTokens? = null },
        engine = MockEngine { request ->
            (request.body as? TextContent)?.let { onBody(it.text) }
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        },
    )

    /** `expectSuccess`가 없어서 orThrow를 빠뜨리면 실패가 성공으로 보인다. */
    @Test
    fun `서버가 답한 실패는 코드와 문구를 담아 던진다`() = runTest {
        val error = runCatching {
            api(HttpStatusCode.NotFound, """{"code":"PICK_DOES_NOT_EXIST","message":"없음"}""").pickBoardDetail("user", 1)
        }.exceptionOrNull() as ApiException
        assertEquals(404, error.status)
        assertEquals("PICK_DOES_NOT_EXIST", error.code)
        assertFalse(error.isConnectionFailure)
        assertTrue(IOException().isConnectionFailure)
        // 목록 DTO는 전부 기본값이 있어 에러 바디가 빈 목록으로 풀리기 쉽다.
        assertTrue(runCatching { api(HttpStatusCode.InternalServerError, "{}").pickHome() }.isFailure)
    }

    /** 통째로 바꾸는 요청이다. 안 바꾼 사진은 keepCover로만 간다. */
    @Test
    fun `수정 요청은 빈 칸의 키를 뺀다`() = runTest {
        var body = ""
        api(HttpStatusCode.NoContent, "") { body = it }
            .updatePick(1, PickDraft("t", listOf(2, 1), keepCover = true))
        assertEquals("""{"title":"t","trackIds":[2,1],"keepCover":true}""", body)
    }

    @Test
    fun `픽 링크는 모양이 정확히 맞을 때만 연다`() {
        assertEquals(PickLink("user", 12), PickLink.parse(PickLink.url("user", 12)!!))
        assertEquals(PickLink("editor", 3), PickLink.parse("dignify://pick/editor/3"))
        assertEquals(PickLink("user", 12), PickLink.parse("https://dignify.web.app/pick/user/12?utm=x"))
        assertNull(PickLink.url("weekly", 1))
        listOf(
            "https://dignify.web.app/pick/weekly/1", "https://dignify.web.app/pick/user/abc",
            "https://dignify.web.app/pick/user/0", "https://dignify.web.app/pick/user/1/2",
            "https://evil.example/pick/user/1", "http://dignify.web.app/pick/user/1",
            "dignify://feed/user/1", "not a url", "",
        ).forEach { assertNull(it, PickLink.parse(it)) }
    }
}
