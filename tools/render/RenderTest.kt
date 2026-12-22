package com.rta.dignify

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.rta.dignify.core.auth.*
import com.rta.dignify.core.designsystem.*
import com.rta.dignify.core.model.*
import com.rta.dignify.core.network.Api
import com.rta.dignify.feature.auth.SignInScreen
import com.rta.dignify.feature.digging.*
import com.rta.dignify.feature.feed.*
import com.rta.dignify.feature.mypage.*
import com.rta.dignify.feature.onboarding.*
import com.rta.dignify.feature.picks.*
import com.rta.dignify.feature.push.*
import com.rta.dignify.feature.whatsnew.*
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File

/**
 * 화면을 PC에서 PNG로 그린다. `tools/render/render.sh`가 임시 복사본에 넣어 돌린다 — 앱 빌드에는 안 들어간다.
 * 화면을 새로 만들면 [screen]의 when과 맨 아래 이름 목록에 한 줄씩 더한다. 데이터는 일부러 길게 넣는다.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class RenderTest(private val name: String) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val longNick = "아주긴닉네임을쓰는디깅러_1234567"
    private fun card(i: Int, kind: String = "user") = Api.PickCard(kind, i.toLong(), if (i % 2 == 0) "비 오는 날 퇴근길 버스 창가에서 혼자 듣는 아주 긴 제목의 플레이리스트" else "새벽 드라이브", longNick, i == 3, "2026-12-0${i + 1}T00:00:00Z", 12, listOf("인디 록", "R&B/소울"), null, "한 줄 소개가 꽤 길어서 세 줄을 넘어가는 경우를 봅니다. ".repeat(4), 1234, i == 1)
    private fun item(i: Int) = Api.FeedItem(i, "아주 긴 곡 제목이 들어가는 경우 (feat. 누군가와 또 누군가) $i", "긴 이름의 아티스트 & 콜라보레이션", "", "x", "")
    private val feed = Feed(1, "아주 긴 곡 제목이 들어가는 경우 (feat. 누군가)", "아티스트", "", "", "", true, "록", "Rock", "비슷한 곡 제목도 아주 길어서 잘려야 하는 경우")
    private val stats = DiggingStats(1234, 567, listOf(DiggingStats.Count("얼터너티브 앤 비", 120)), listOf(DiggingStats.Count("인디 록", 33)), listOf(DiggingStats.Count("긴 아티스트 이름", 9)), listOf(DiggingStats.Count("긴 아티스트 이름", 9)))

    private fun screen(): @Composable () -> Unit = when (name) {
        "signin" -> {{ SignInScreen() }}
        "guest" -> {{ GuestSignInPrompt() }}
        "feedcard" -> {{ Box(Modifier.background(Color.DarkGray)) { TrackCard(feed, 100.dp, 140.dp, {}, null, {}, {}) ; SearchControls(false, "", "", {}, {}, {}, {}, {}, { ContextBadge("@$longNick 의 픽 12/30", true) }) } }}
        "feedempty" -> {{ EmptyState(false, "없는 아티스트 이름이 길면", {}, {}) }}
        "coach" -> {{ Box(Modifier.background(Color.DarkGray)) { TrackCard(feed, 100.dp, 140.dp, {}, null, {}, {}) { CoachGesture(CoachGestureStep.HYPED, { 0L }, true) } } }}
        "trackdetail" -> {{ Column(Modifier.background(Color.White).padding(20.dp)) { TrackDetailContent(Api.TrackDetail(trackId = 1, trackName = feed.trackName, artistName = "아티스트", artworkUrl = "", collectionName = "앨범 이름", trackViewUrl = "", genreName = "얼터너티브 앤 비 앤 소울", releaseDate = "2024-03-15T00:00:00Z", firstHypers = List(5) { Api.UserSummary(1, longNick, "2026-12-01T00:00:00Z") })) } }}
        "tiles" -> {{ Column(Modifier.background(DSColor.pickBackground).verticalScroll(rememberScrollState())) {
            PickSectionHeader("내 취향과 겹치는 Pick", {})
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { PickRailTile(card(0), {}, null); PickRailTile(card(1), {}, null) }
            PickRowTile(card(0), {}, null, {}); PickRowTile(card(1), {}, null, {}); PickRowTile(card(3), {}, null, null)
            PickMiniTile(card(0), {})
        } }}
        "wide" -> {{ Column(Modifier.background(DSColor.pickBackground)) { PickNavBar("$longNick 의 다른 픽 아주 길게", {}); PickWideTile(card(0), {}, null); Row { Box(Modifier.weight(1f)) { PickGridTile(card(0), {}, null) }; Box(Modifier.weight(1f)) { PickGridTile(card(1), {}, null) } } } }}
        "pickempty" -> {{ Box(Modifier.background(DSColor.pickBackground)) { EmptyPicks(false, {}, {}, Modifier.fillMaxSize()) } }}
        "pickhero" -> {{ Column(Modifier.background(DSColor.pickBackground).verticalScroll(rememberScrollState())) { com.rta.dignify.feature.picks.Hero(card(0), listOf("얼터너티브 앤 비", "록", "인디 록", "힙합/랩", "R&B/소울"), {}); com.rta.dignify.feature.picks.TrackRow(item(1), 0, true, {}, {}) } }}
        "pickcard" -> {{ PickCardList("내가 만든 픽", List(2) { Api.Pick(it.toLong(), card(it).title, longNick, true, false, "2026-12-01T00:00:00Z", 12, reactions = mapOf("🔥" to 1234L), playCount = 123456) }, false, {}, {}, null, {}) }}
        "pickmenu" -> {{ PickMenuSheet(false, {}, {}, {}, longNick) }}
        "report" -> {{ PickSheet({}) { ReportDetailForm {} } }}
        "settings" -> {{ val s = remember { PickSettingsState(false) }; val l = remember { mutableStateListOf(*Array(3) { Candidate(it, item(it).trackName, "아티스트", "") }) }; Box(Modifier.background(Color.White)) { SettingsContent(s, l, "제목 자리에 들어가는 아주 긴 플레이스홀더 텍스트", {}, {}) } }}
        "blocked" -> {{ NoticeBox() }}
        "mypage" -> {{ MyPageScreen({}, {}, {}, {}, {}, {}) }}
        "digging" -> {{ Column(Modifier.background(Color.White).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { com.rta.dignify.feature.digging.Hero(stats); Headline(stats); VolumePair(stats); LensBlock("장르", stats.listenedByGenre, stats.hypedByGenre) } }}
        "seeds" -> {{ SeedPoolPickerScreen(List(12) { item(it) }) {} }}
        "limit" -> {{ DSPopup(true, null) { LimitNotice {} } }}
        "emptylikes" -> {{ Box(Modifier.background(Color.White)) { EmptyLikes {} } }}
        "consent" -> {{ ConsentSheet(true, "아주 이름이 긴 아티스트 그룹", null, {}, {}, {}) }}
        "night" -> {{ ConsentPopup(true, androidx.compose.ui.text.AnnotatedString("밤에도 소식을 받아볼까요?"), androidx.compose.ui.res.stringResource(R.string.night_consent_legal), "아니요", {}, {}) }}
        "whatsnew" -> {{ WhatsNewSheet("1.4.0") {} }}
        "tabbar" -> {{ TabBar(AppTab.FEED, {}, 64.dp, true) }}
        else -> error(name)
    }

    @Composable private fun NoticeBox() = DSPopup(true, null) { NoticeCard(androidx.compose.ui.res.stringResource(R.string.pick_cover_blocked_title), androidx.compose.ui.res.stringResource(R.string.pick_cover_blocked_message)) {} }

    private fun shoot(suffix: String) {
        val content = screen()
        rule.mainClock.autoAdvance = false
        Session.init(rule.activity.applicationContext)
        rule.setContent { CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(lineBreak = DSLineBreak)) { content() } }
        repeat(4) { rule.mainClock.advanceTimeBy(700); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        val g = Class.forName("android.view.WindowManagerGlobal"); val inst = g.getMethod("getInstance").invoke(null)
        @Suppress("UNCHECKED_CAST") val views = g.getDeclaredField("mViews").apply { isAccessible = true }.get(inst) as List<View>
        val b = Bitmap.createBitmap(views.maxOf { it.width }, views.maxOf { it.height }, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        rule.runOnUiThread { views.forEach { it.draw(c) } }
        File(System.getenv("OUT")!!, "$name-$suffix.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    @Test @Config(qualifiers = "ko-w360dp-h568dp-hdpi", fontScale = 1.3f) fun smallBig() = shoot("s13")
    @Test @Config(qualifiers = "en-w360dp-h640dp-hdpi", fontScale = 1.0f) fun en() = shoot("en")

    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun p() = listOf("signin", "guest", "feedcard", "feedempty", "coach", "trackdetail", "tiles", "wide", "pickempty", "pickhero", "pickcard", "pickmenu", "report", "settings", "blocked", "mypage", "digging", "seeds", "limit", "emptylikes", "consent", "night", "whatsnew", "tabbar")
            .filter { n -> System.getenv("ONLY").orEmpty().split(" ").filter(String::isNotEmpty).let { it.isEmpty() || n in it } }
            .map { arrayOf(it) }
    }
}
