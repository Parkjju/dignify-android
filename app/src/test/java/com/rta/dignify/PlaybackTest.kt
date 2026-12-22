package com.rta.dignify

import com.rta.dignify.feature.feed.CardDwell
import com.rta.dignify.feature.feed.CardDwellTracker
import com.rta.dignify.feature.feed.DwellTracker
import com.rta.dignify.feature.feed.ListenTracker
import com.rta.dignify.feature.feed.Playback
import com.rta.dignify.core.network.itunesArtworkUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackTest {

    @Test
    fun `fadeVolume ramps in, holds, then ramps out`() {
        // 30초 프리뷰: 0→1s 페이드 인, 28→30s 페이드 아웃, 사이는 1.0.
        assertEquals(0.0, Playback.fadeVolume(0.0, 30.0), 1e-9)
        assertEquals(0.5, Playback.fadeVolume(0.5, 30.0), 1e-9)
        assertEquals(1.0, Playback.fadeVolume(15.0, 30.0), 1e-9)
        assertEquals(0.5, Playback.fadeVolume(29.0, 30.0), 1e-9)
        assertEquals(0.0, Playback.fadeVolume(30.0, 30.0), 1e-9)
    }

    @Test
    fun `dwell accumulates across loops`() {
        val dwell = DwellTracker()
        dwell.advance(10.0)
        dwell.advance(28.0)
        dwell.advance(2.0)   // 루프로 되감김 → 직전 28초가 누적돼야 한다
        assertEquals(30.0, dwell.flush().seconds, 1e-9)
        assertEquals(0.0, dwell.flush().seconds, 1e-9)   // flush는 리셋까지 한다
    }

    /** 나가기 전 몫은 나가는 순간 포그라운드로, 이어진 재생분은 다음 flush에서 백그라운드로 온다. */
    @Test
    fun `dwell splits at the background trip without counting twice`() {
        val dwell = DwellTracker()
        dwell.advance(5.0)
        val before = dwell.markBackground()
        assertEquals(5.0, before.seconds, 1e-9)
        assertFalse(before.hadBackground)

        dwell.advance(12.0)
        val after = dwell.flush()
        assertEquals(7.0, after.seconds, 1e-9)
        assertTrue(after.hadBackground)

        // 다음 트랙은 깨끗하게 시작한다.
        dwell.advance(3.0)
        val next = dwell.flush()
        assertEquals(3.0, next.seconds, 1e-9)
        assertFalse(next.hadBackground)
    }

    @Test
    fun `dwell counts loops after the background trip`() {
        val dwell = DwellTracker()
        dwell.advance(20.0)
        dwell.markBackground()
        dwell.advance(30.0)
        dwell.advance(4.0)   // 루프
        assertEquals(14.0, dwell.flush().seconds, 1e-9)
    }

    /** `track_viewed` 한 건에 꼭 한 건. 재생 여부와 무관하고, 끝난 뒤 또 끝나도 다시 안 온다. */
    @Test
    fun `card dwell ends exactly once per view`() {
        var now = 0L
        val ended = mutableListOf<CardDwell>()
        val cards = CardDwellTracker({ now }, { ended += it })

        // 재생 없이 넘긴다.
        cards.begin(1, "feed", background = false)
        cards.begin(2, "search", background = false)
        assertEquals(listOf(CardDwell(1, 0.0, "feed", false)), ended)

        // 백그라운드로 나갔다(end) 돌아와 넘긴다.
        now = 2_500
        cards.end()
        now = 9_000
        cards.begin(3, "feed", background = true)
        assertEquals(CardDwell(2, 2.5, "search", false), ended[1])
        assertEquals(2, ended.size)

        // stop() 두 번.
        cards.end()
        cards.end()
        assertEquals(3, ended.size)
        assertTrue(ended[2].background)
    }

    @Test
    fun `프리뷰 종료는 포그라운드면 되감고 백그라운드면 넘긴다`() {
        // 스와이프할 수 있는 자리에선 고민하는 동안 계속 나오는 게 맞다.
        assertEquals(
            Playback.TrackEnd.LOOP,
            Playback.handleTrackEnd(1, currentTrackId = 1, isBackground = false, hasNext = true),
        )
        // 주머니 속에선 스와이프할 손이 없다. 되감으면 같은 30초가 무한 반복된다.
        assertEquals(
            Playback.TrackEnd.ADVANCE,
            Playback.handleTrackEnd(1, currentTrackId = 1, isBackground = true, hasNext = true),
        )
        // 피드 끝이면 넘길 데가 없다 — 페이지네이션이 뒤를 붙일 때까지 되감는다.
        assertEquals(
            Playback.TrackEnd.LOOP,
            Playback.handleTrackEnd(1, currentTrackId = 1, isBackground = true, hasNext = false),
        )
        // 윈도우의 다른 플레이어가 낸 종료는 무시. 인터럽션 오인과 같은 함정이다.
        assertNull(Playback.handleTrackEnd(1, currentTrackId = 2, isBackground = true, hasNext = true))
        assertNull(Playback.handleTrackEnd(1, currentTrackId = null, isBackground = true, hasNext = true))
    }

    @Test
    fun `listen fires once per track even after looping`() {
        val listens = ListenTracker()
        assertFalse(listens.shouldRecord(1, 4.9))
        assertTrue(listens.shouldRecord(1, 5.0))
        assertFalse(listens.shouldRecord(1, 12.0))   // 같은 트랙 재발사 금지
        assertFalse(listens.shouldRecord(1, 0.1))    // 루프로 0으로 돌아와도 마찬가지
        assertTrue(listens.shouldRecord(2, 6.0))
    }

    @Test
    fun `트랙 전환 중 직전 플레이어의 포커스 손실은 인터럽션이 아니다`() {
        // 2번 트랙을 켜면 1번이 포커스를 잃는다. 이걸 인터럽션으로 받으면 방금 켠 2번이 꺼진다.
        assertFalse(Playback.isRealInterruption(eventTrackId = 1, currentTrackId = 2, playWhenReady = false))
        // 지금 재생 중인 트랙이 포커스를 잃은 것만 진짜 인터럽션(전화·이어폰 탈거).
        assertTrue(Playback.isRealInterruption(eventTrackId = 2, currentTrackId = 2, playWhenReady = false))
        // 재생 재개 이벤트는 멈출 이유가 없다.
        assertFalse(Playback.isRealInterruption(eventTrackId = 2, currentTrackId = 2, playWhenReady = true))
        // 아무것도 재생 중이 아니면 멈출 대상도 없다.
        assertFalse(Playback.isRealInterruption(eventTrackId = 2, currentTrackId = null, playWhenReady = false))
    }

    @Test
    fun `artwork url size segment is rewritten`() {
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/abc/600x600bb.jpg",
            "https://is1-ssl.mzstatic.com/image/thumb/abc/100x100bb.jpg".itunesArtworkUrl(600),
        )
    }
}
