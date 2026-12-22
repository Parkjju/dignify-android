package com.rta.dignify

import com.rta.dignify.core.designsystem.DSLineBreak
import com.rta.dignify.core.designsystem.DSFitOrScroll
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import android.content.res.Configuration
import android.app.Activity
import android.content.Context
import com.rta.dignify.feature.picks.PickLink
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.draw.clip
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material3.IconButton
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rta.dignify.core.analytics.Analytics
import com.rta.dignify.core.analytics.AppOpen
import com.rta.dignify.core.network.Api
import com.rta.dignify.feature.feed.FeedViewModel
import com.rta.dignify.feature.artist.ArtistRequestScreen
import com.rta.dignify.feature.picks.BlockedUsersScreen
import com.rta.dignify.feature.picks.LocalModeration
import com.rta.dignify.feature.picks.MyPicksScreen
import com.rta.dignify.feature.picks.PICK_KIND_USER
import com.rta.dignify.feature.picks.PickAllScreen
import com.rta.dignify.feature.picks.PickDetailScreen
import com.rta.dignify.feature.picks.PickSection
import com.rta.dignify.feature.picks.capturePickDetailViewed
import com.rta.dignify.feature.picks.isUser
import com.rta.dignify.feature.picks.PickListScreen
import com.rta.dignify.core.auth.AuthState
import com.rta.dignify.core.auth.PushTarget
import com.rta.dignify.core.auth.Session
import com.rta.dignify.core.designsystem.DSBrandMark
import com.rta.dignify.core.designsystem.DSColor
import com.rta.dignify.core.designsystem.DSRadius
import com.rta.dignify.core.designsystem.DSTypography
import com.rta.dignify.feature.auth.SignInScreen
import com.rta.dignify.feature.digging.DiggingProfileScreen
import com.rta.dignify.feature.feed.FeedScreen
import com.rta.dignify.feature.mypage.HypeHistoryScreen
import com.rta.dignify.feature.mypage.MyPageScreen
import com.rta.dignify.feature.mypage.SeedPickerScreen
import com.rta.dignify.feature.onboarding.CoachSeen
import com.rta.dignify.feature.onboarding.FeedBuilding
import com.rta.dignify.feature.onboarding.OnboardingMock
import com.rta.dignify.core.designsystem.rememberReduceMotion
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.rta.dignify.feature.onboarding.PredictedType
import com.rta.dignify.feature.onboarding.SeedPoolPickerScreen
import com.rta.dignify.feature.onboarding.fetchSeedPool
import com.rta.dignify.feature.push.Push
import com.rta.dignify.feature.push.NotificationSettingsScreen
import com.rta.dignify.core.designsystem.DSToastHost
import com.rta.dignify.feature.push.SettingsGuidePopup
import com.rta.dignify.feature.push.PushNotifications
import com.rta.dignify.feature.whatsnew.Changelog
import com.rta.dignify.feature.whatsnew.WhatsNewSheet
import androidx.compose.ui.platform.LocalContext

/**
 * ponytail: 탭 바도 내비게이션 라이브러리도 없다. 화면 전환이 "인증 상태에 따라 하나를 고른다"뿐이라
 * when 하나로 끝난다 — 픽·마이페이지가 생겨서 탭이 필요해지면 그때 iOS `MainTabView`처럼 늘린다.
 */
class MainActivity : ComponentActivity() {
    /**
     * 큰 글꼴·좁은 화면에서 레이아웃이 깨지지 않게 화면 배율을 [displayScale]로 묶는다.
     * 화면마다 막지 않고 액티비티에서 하는 이유: 다이얼로그·바텀시트·팝업까지 전부 이 컨텍스트의 배율을 쓴다.
     */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        val system = newBase.resources.configuration
        val (font, density) = displayScale(system.fontScale, system.densityDpi, system.screenWidthDp)
        applyOverrideConfiguration(Configuration().apply { fontScale = font; densityDpi = density })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 세션보다 먼저 — 로그인 복원이 곧바로 signed_in을 쏜다.
        Analytics.init(applicationContext)
        // onStart보다 먼저 붙어야 이번 실행도 센다.
        AppOpen.start()
        Session.init(applicationContext)
        if (savedInstanceState == null) Session.countLaunch()
        // 차단·숨김 목록은 서버가 모르는 로컬 상태라 앱 시작 때 읽어둔다.
        LocalModeration.init(applicationContext)
        PredictedType.init(applicationContext)
        // 채널이 없으면 도착한 알림이 조용히 버려진다. 만들어두는 건 권한과 무관하다.
        Push.ensureChannel(applicationContext)
        captureOpenSource(intent, restored = savedInstanceState != null)
        // 아트워크가 화면을 꽉 채우는 지면이라 시스템 바 뒤까지 그린다.
        enableEdgeToEdge()
        setContent { DignifyApp() }
    }

    // 액티비티가 이미 살아 있으면 onCreate가 아니라 이쪽으로 들어온다.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureOpenSource(intent)
    }

    /**
     * 이 인텐트가 어느 경로로 앱을 띄웠는지 [AppOpen]에 넘긴다. 이벤트는 거기서 한 번만 나간다.
     * 미디어 알림은 [AppOpen.EXTRA_FROM_NOW_PLAYING]을, FCM 알림 탭은 `google.message_id`를 싣는다 —
     * 둘 다 없으면 런처 실행이라 아무것도 안 넘긴다(→ `app_opened_direct`).
     *
     * `type`은 서버가 2026-09-02부터 데이터 페이로드로 싣는다(`curation`·`pick_reaction`·`notice`).
     * 목적지 분기는 [Session.onPushOpened]가 한다 — 여기서 갈라 두면 액티비티가 탭 상태를
     * 알아야 하고, 온보딩 중에 도착한 푸시가 갈 곳을 잃는다.
     */
    private fun captureOpenSource(intent: Intent?, restored: Boolean = false) {
        // 링크 인텐트는 extras가 없을 수 있어 extras보다 먼저 본다.
        if (intent?.action == Intent.ACTION_VIEW) {
            // 화면 복원과 최근 앱에서 다시 열기는 옛 링크를 그대로 또 준다 — 링크를 누른 게 아니다.
            if (restored || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
            AppOpen.openedBy("app_opened_link")
            PickLink.parse(intent.dataString.orEmpty())?.let { Session.pendingPickLink = it }
            return
        }
        val extras = intent?.extras ?: return
        if (extras.getBoolean(AppOpen.EXTRA_FROM_NOW_PLAYING)) {
            AppOpen.openedBy("app_opened_now_playing")
            return
        }
        // 광고성 알림은 앱이 직접 만들어서(`DignifyMessagingService`) FCM 표식 대신 우리 표식을 싣는다.
        if (!extras.containsKey("google.message_id") && !extras.getBoolean(PushNotifications.EXTRA_FROM_PUSH)) return
        val type = extras.getString("type") ?: "unknown"
        // push_id는 2026-10-19 서버부터 실린다. 그 전 알림엔 없어 키째 뺀다(어드민 발송 이력과 잇는 값).
        val props = buildMap<String, Any> {
            put("type", type)
            extras.getString("push_id")?.let { put("push_id", it) }
        }
        AppOpen.openedBy("app_opened_push", props)
        // 어드민 발송 이력의 열람 수. PostHog와 별개로 서버에 직접 남긴다 — 실패해도 앱 흐름엔 무관.
        extras.getString("push_id")?.let { pushId ->
            Session.appScope.launch { runCatching { Session.api.reportPushOpened(pushId) } }
        }
        val trackIds = extras.getString("trackIds").orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }
        Session.onPushOpened(type, trackIds)
    }
}

/** 디자인 기준 폭. 시중 안드로이드 폰의 가장 흔한 최소 폭이다. */
private const val MIN_WIDTH_DP = 360

/**
 * 시스템 글꼴 배율·dpi → 앱이 쓸 값. 글꼴은 1.3배까지(iOS는 고정 크기라 아예 안 커진다),
 * 폭이 360dp보다 좁으면(「화면 크기」를 키운 기기·소형 기기) 360dp가 되도록 통째로 줄인다. 줄이는 건 0.8배까지 —
 * 분할 화면처럼 아주 좁을 때 글자가 못 읽게 작아지는 걸 막는다.
 */
internal fun displayScale(fontScale: Float, densityDpi: Int, screenWidthDp: Int): Pair<Float, Int> {
    val shrink = if (screenWidthDp in 1 until MIN_WIDTH_DP) (screenWidthDp / MIN_WIDTH_DP.toFloat()).coerceAtLeast(0.8f) else 1f
    return fontScale.coerceAtMost(1.3f) to (densityDpi * shrink).toInt()
}

/**
 * 상태바·내비바 아이콘 색을 지면에 맞춘다. 기본값은 시스템 다크 모드를 따라가서, 라이트 모드 기기의
 * 검은 피드 위에 검은 아이콘이, 다크 모드 기기의 흰 마이페이지 위에 흰 아이콘이 떴다.
 */
@Composable
private fun SystemBarIcons(darkGround: Boolean) {
    val view = LocalView.current
    val window = (LocalContext.current as? Activity)?.window ?: return
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !darkGround
            isAppearanceLightNavigationBars = !darkGround
        }
    }
}

@Composable
private fun DignifyApp() = CompositionLocalProvider(
    // 스타일을 안 준 Text도 어절 단위로 줄을 끊는다(DSLineBreak).
    LocalTextStyle provides LocalTextStyle.current.copy(lineBreak = DSLineBreak),
) {
    val inTabs = (Session.state == AuthState.GUEST || Session.state == AuthState.SIGNED_IN) && !OnboardingMock.forcing
    if (!inTabs) SystemBarIcons(darkGround = false)
    // 넓은 화면에서 지면을 폰 폭으로 묶어 가운데 세운다.
    //
    // **폰에서는 아무것도 안 바뀐다** — 폰은 이 상한보다 좁아서 제한이 걸릴 일이 없다.
    // 태블릿·폴더블에서만 걸리는데, 안 걸어두면 가로에서 카드 제목·하입은 왼쪽 끝으로,
    // 공유 버튼은 오른쪽 끝으로 흩어진다(1480dp 화면에서 실측했다). 폰에선 아트워크 아래
    // 모여 있던 것들이라, 폭이 넓어질수록 서로 무관한 요소처럼 보인다.
    //
    // 화면마다 손대지 않고 여기 한 곳에 두는 이유: 로그인·온보딩·탭 지면이 전부 이 함수를
    // 지나가고, 지면마다 상한을 걸면 새 화면을 추가할 때마다 빠뜨릴 자리가 하나씩 늘어난다.
    Box(Modifier.fillMaxSize().background(Color.Black), Alignment.TopCenter) {
      Box(Modifier.widthIn(max = MAX_CONTENT_WIDTH).fillMaxSize()) {
        when (Session.state) {
        AuthState.UNKNOWN -> {
            LaunchTitle()
            LaunchedEffect(Unit) { Session.resolveInitialState() }
        }

        AuthState.SIGNED_OUT -> SignInScreen()
        AuthState.ONBOARDING_REQUIRED -> OnboardingFlow()
        // 세션이 풀린 **뒤에** 가른다 — 라운드 후보가 인증 엔드포인트라 인증 전에 강제로
        // 띄우면 빈 화면만 보인다.
        AuthState.GUEST, AuthState.SIGNED_IN ->
            if (OnboardingMock.forcing) OnboardingFlow() else MainTabs()
        }
      }
    }
}

/**
 * 지면의 최대 폭. 600dp는 안드로이드가 "compact 화면"을 가르는 그 문턱이라, 이 값이면
 * 폰은 한 픽셀도 안 움직이고 태블릿·폴더블에서만 묶인다.
 */
private val MAX_CONTENT_WIDTH = 600.dp

/**
 * 신규 유저 온보딩. iOS `NewUserOnboardingView` 이식.
 *
 *     (곡 후보 받는 동안 로고 로딩) → 시드 고르기(인기곡 풀) → 피드(제스처 코치마크)
 *
 * 튜토리얼 카드는 없다(feed_coachmark 1.0) — 피드 조작은 피드 위 제스처 코치마크가 직접
 * 따라 하게 해서 가르친다.
 *
 * **장르를 한 번도 묻지 않는다.** 장르 이름으로 자기 취향을 말할 수 있는 사람은 많지 않고,
 * 물어봐야 나오는 건 `user_genres` 몇 행뿐인데 서버는 그걸 더 이상 읽지 않는다.
 * 여기서 고른 곡은 그대로 하입되어 시드가 되므로 **첫 피드부터** 무드 정렬이 걸린다.
 *
 * 풀을 못 받으면(네트워크 실패·서버 미시딩) 화면은 그대로 뜨고 버튼만 0곡으로 열린다 —
 * 여기서 조용히 완료 처리를 해버리면 그 요청이 실패했을 때 다시 시도할 자리가 없다.
 */
@Composable
private fun OnboardingFlow() {
    var pool by remember { mutableStateOf<List<Api.FeedItem>?>(null) }
    val context = LocalContext.current

    LaunchedEffect(Unit) { pool = fetchSeedPool() }

    val loaded = pool
    if (loaded == null) {
        // 로그인 직후라 앱 실행 로딩과 달리 기다리는 중이라는 표시가 붙는다.
        LaunchTitle(showsProgress = true)
    } else {
        SeedPoolPickerScreen(pool = loaded) { picked ->
            Session.api.completeOnboarding()
            // 업데이트 유저용 1회 트리거가 이 유저에게 또 걸리지 않게 같이 내린다.
            // 방금 가입한 유저에게 What's New를 안 띄우는 판정도 여기서 남긴다.
            context.getSharedPreferences("dignify", android.content.Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_DID_ROUNDS, true)
                .putBoolean(KEY_DID_JUST_ONBOARD, true)
                .apply()
            Session.onOnboardingComplete(buildingFrom = picked.map { it.artworkUrl })
        }
    }
}

/** 「피드 구성 중」 최소 노출 시간. 시안(FeedBuilding)은 1초였고 2026-10-12에 2초로 늘렸다. */
private const val BUILDING_MIN_MS = 2_000L

/**
 * 시드 고르기를 한 번이라도 태웠는지. 이제 신규 가입 온보딩만 쓴다(업데이트 유저용은 1.3.2에서 뺐다).
 *
 * **이름을 바꾸면 안 된다.** 값이 `didSoundRounds`인 건 2지선다 시절 이름이라서지 라운드를
 * 뜻해서가 아니다 — 바꾸는 순간 이미 온보딩을 끝낸 유저 전원이 이 화면을 다시 본다.
 */
private const val KEY_DID_ROUNDS = "didSoundRounds"

/** 방금 가입한 유저 표식. What's New 오발동만 막는 용도라 소비 후 지운다. */
private const val KEY_DID_JUST_ONBOARD = "didJustOnboard"

/** iOS `AppTab` 대응. */
private enum class AppTab { FEED, PICKS, MY }

/**
 * iOS `MainTabView` 대응. 라이브러리 없이 상태 하나로 가르는 건 화면 전환이
 * "탭 하나 고르기"뿐이기 때문이다 — 스택이 필요해지는 화면(디깅 프로필·장르 설정)은
 * 그 탭 안에서 자기 상태로 처리한다.
 *
 * 탭바를 Scaffold의 bottomBar가 아니라 오버레이로 얹는 이유: 피드가 아트워크로 화면을
 * 꽉 채우는 지면이라 bottomBar가 레이아웃을 먹으면 배경이 탭바 위에서 잘린다.
 * 대신 피드에 탭바 높이를 여백으로 넘겨 액션 행이 가리지 않게 한다.
 */
@Composable
private fun MainTabs() {
    var tab by rememberSaveable { mutableStateOf(AppTab.FEED) }
    // 탭 안의 화면 위치도 탭 밖에 둔다 — 탭을 옮기면 안쪽 컴포저블이 통째로 사라져서
    // 안에 두면 마이페이지로 갔다 오는 것만으로 디깅 프로필에서 루트로 튕긴다.
    // (피드가 보던 곡을 기억하는 건 FeedViewModel.lastPage가 맡는다.)
    var myRoute by rememberSaveable { mutableStateOf(MyRoute.ROOT) }
    // 픽 탭 화면 스택(전체보기·상세)과 재생 중인 픽. 탭 밖에 둬야 다른 탭 갔다 와도 보던 자리가 유지된다.
    var pickStack by remember { mutableStateOf<List<PickRoute>>(emptyList()) }
    var playingPick by remember { mutableStateOf<PickPlay?>(null) }
    val openPick: (Api.PickCard, String, Int?) -> Unit = { card, source, position ->
        capturePickDetailViewed(card.kind, card.id, source, position, card.reason)
        pickStack = pickStack + PickRoute.Detail(card.kind, card.id, source, position)
    }
    val popPick: () -> Unit = { pickStack = pickStack.dropLast(1) }

    // 탭바가 실제로 가리는 높이 = 내용 높이 + 시스템 내비게이션 바.
    // 이걸 안 더하면 화면들이 제스처 바 높이만큼 탭바 아래로 파고든다
    // (새 픽 버튼이 탭바에 걸치고 마지막 카드가 탭바에 붙던 원인).
    val barContentHeight = 64.dp
    val barHeight = barContentHeight +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // 업데이트로 들어온 유저에게만 새 소식을 띄운다. 신규 설치는 온보딩 대상이라 제외.
    // 시드 고르기는 신규 가입 온보딩에서만 탄다(1.1.0 업데이트 유저용 안내는 1.3.2에서 뺐다).
    val context = LocalContext.current
    // **컴포지션 중에(remember) 판정한다.** 피드가 코치마크 기록을 처음 그릴 때 한 번만 읽어서,
    // LaunchedEffect로 미루면 피드가 옛 값을 잡고 기존 유저에게 코치마크가 뜬다.
    var autoWhatsNew by remember {
        val prefs = context.getSharedPreferences("dignify", android.content.Context.MODE_PRIVATE)
        val lastSeen = prefs.getString("lastSeenVersion", "").orEmpty()
        val current = BuildConfig.VERSION_NAME
        // 기존 로그인 유저가 업데이트로 들어온 경우 = 온보딩을 안 거쳤고 로그인 상태다.
        // 다시 설치하고 기존 계정으로 로그인한 경우도 여기 든다.
        val isReturning = !prefs.getBoolean(KEY_DID_JUST_ONBOARD, false) && Session.state == AuthState.SIGNED_IN
        // 코치마크는 기기 기록만 봐서, 재설치한 기존 유저에게 다시 뜨고 동의 팝업을 뒤로 밀었다.
        if (isReturning) CoachSeen.mark(context, CoachSeen.FEED)
        val wantsWhatsNew = Changelog.shouldShow(lastSeen, current, isReturningUser = isReturning)
        prefs.edit().putString("lastSeenVersion", current).remove(KEY_DID_JUST_ONBOARD).apply()
        mutableStateOf(if (wantsWhatsNew) current else null)
    }

    // 푸시가 지정한 목적지로 옮긴다. 탭과 마이 탭 스택을 아는 건 여기뿐이라 이 자리다.
    // `pick_reaction`이 픽 탭이 아니라 디깅 프로필로 가는 이유는 `Session.onPushOpened` 참고.
    LaunchedEffect(Session.pushTarget) {
        when (Session.pushTarget) {
            PushTarget.FEED -> tab = AppTab.FEED
            PushTarget.MY_PICKS -> { myRoute = MyRoute.DIGGING; tab = AppTab.MY }
            null -> return@LaunchedEffect
        }
        Session.consumePushTarget()
    }

    // 공유 링크로 연 픽. 뒤로 = 픽 메인.
    LaunchedEffect(Session.pendingPickLink) {
        val link = Session.pendingPickLink ?: return@LaunchedEffect
        Session.pendingPickLink = null
        capturePickDetailViewed(link.kind, link.id, source = "link")
        playingPick = null
        pickStack = listOf(PickRoute.Detail(link.kind, link.id, "link", null))
        tab = AppTab.PICKS
    }

    SystemBarIcons(darkGround = tab != AppTab.MY && !Session.pendingSignIn && Session.buildingFeedFrom == null)

    Box(Modifier.fillMaxSize()) {
        when (tab) {
            AppTab.FEED -> FeedScreen(bottomInset = barHeight)
            // 픽 재생은 별도 화면을 만들지 않는다 — 서버가 픽 상세를 피드와 같은 형태로 주므로
            // 피드 화면에 목록만 갈아끼워 태운다(iOS `FeedMode.pick`과 같은 판단).
            // 게스트도 본다(서버 GET /picks/** 게스트 허용, 1.4.0). 🔥·만들기·메뉴는 누를 때 로그인 유도.
            // 아래 층은 컴포지션에 남겨 두고 배치만 뺀다 — 뒤로 가면 스크롤·받아 둔 페이지가 그대로다.
            AppTab.PICKS -> Box(Modifier.fillMaxSize()) {
                val top = pickStack.size + if (playingPick != null) 1 else 0
                PickLayer(top == 0) {
                    PickListScreen(
                        bottomInset = barHeight,
                        onOpen = { card, source, position -> openPick(card, source, position) },
                        onSeeAll = { pickStack = pickStack + PickRoute.All(it) },
                    )
                }
                pickStack.forEachIndexed { index, route ->
                    key("$index-$route") {
                        PickLayer(top == index + 1) {
                            when (route) {
                                is PickRoute.All -> PickAllScreen(
                                    section = route.section,
                                    onBack = popPick,
                                    onOpen = { card, source, position -> openPick(card, source, position) },
                                )
                                is PickRoute.Detail -> PickDetailScreen(
                                    kind = route.kind,
                                    id = route.id,
                                    source = route.source,
                                    position = route.position,
                                    onBack = popPick,
                                    onPlay = { card, tracks, start -> playingPick = PickPlay(card, tracks, start) },
                                    onOpenPick = { card, source, position -> openPick(card, source, position) },
                                    onSeeAll = { pickStack = pickStack + PickRoute.All(it) },
                                )
                            }
                        }
                    }
                }
                // 뒤로 = 상세로(재생은 상세에서만 들어간다).
                playingPick?.let { play -> PickPlayback(play = play, bottomInset = barHeight) { playingPick = null } }
            }

            AppTab.MY -> MyTab(
                bottomInset = barHeight,
                route = myRoute,
                onRoute = { myRoute = it },
                // 내 픽에서 재생하면 픽 탭으로 넘겨 같은 재생 지면을 쓴다.
                onPlayPick = {
                    playingPick = null
                    pickStack = listOf(PickRoute.Detail(PICK_KIND_USER, it.pickId, "profile", null))
                    tab = AppTab.PICKS
                },
                // 추천 기준 곡 빈 화면 「곡 찾으러 가기」. 마이로 돌아왔을 때 빈 화면이 또 반기지 않게 루트로.
                onGoFeed = { myRoute = MyRoute.ROOT; tab = AppTab.FEED },
            )
        }

        // 전체보기·상세는 탭바를 숨긴다(시안). 재생 화면은 지금처럼 보인다.
        if (!(tab == AppTab.PICKS && pickStack.isNotEmpty() && playingPick == null)) TabBar(
            current = tab,
            onSelect = { tab = it },
            height = barContentHeight,
            // 피드 위에선 지면이 검으므로 반투명 검정, 마이페이지는 흰 지면이라 불투명.
            onFeed = tab == AppTab.FEED,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        // 거부 상태에서 동의했을 때 설정 안내. 탭바까지 덮고, 토스트는 그 위에 뜬다.
        SettingsGuidePopup()

        // 처리 결과 토스트. 탭바 위 8 — 화면을 옮겨도(마이 › 알림에서 뒤로) 남아야 해서 탭 밖에 둔다.
        DSToastHost(Modifier.align(Alignment.BottomCenter).padding(bottom = barHeight + 8.dp))

        // 곡 고르기 직후의 "피드 구성 중". 탭바까지 덮어야 해서 여기 둔다.
        // 최소 2초 — 응답이 빨라도 고른 곡이 피드를 만든다는 걸 읽을 시간은 준다. 첫 피드 응답이
        // 늦으면 올 때까지 더 보여 준다. 끝나면 페이드로 피드(코치마크)가 드러난다.
        val buildingFrom = Session.buildingFeedFrom
        if (buildingFrom != null) {
            val feedVm: FeedViewModel = viewModel()   // 피드 탭과 같은 인스턴스
            LaunchedEffect(Unit) {
                delay(BUILDING_MIN_MS)
                snapshotFlow { feedVm.isLoading }.first { !it }
                Session.onFeedBuilt()
            }
        }
        AnimatedVisibility(visible = buildingFrom != null, enter = fadeIn(), exit = fadeOut()) {
            // 사라지는 동안엔 Session 값이 이미 null이라 들어올 때 받은 걸 붙잡아 둔다.
            val covers = remember { buildingFrom.orEmpty() }
            FeedBuilding(covers, rememberReduceMotion())
        }

        // 피드의 동의·좋아요 팝업이 이 시트 위로 겹치지 않게 알린다. 닫히면 그때 뜬다.
        LaunchedEffect(autoWhatsNew) { Session.whatsNewOpen = autoWhatsNew != null }
        autoWhatsNew?.let { version ->
            WhatsNewSheet(highlight = version, onDismiss = { autoWhatsNew = null })
        }

        // 게스트 게이트. 보던 화면 위를 덮었다 걷히므로 취소해도 하던 자리가 남는다.
        // `if`로 붙였다 떼면 나갈 때 애니메이션이 안 돈다(컴포저블이 즉시 사라져서) —
        // AnimatedVisibility로 감싸야 퇴장까지 살아 있는다.
        AnimatedVisibility(
            visible = Session.pendingSignIn,
            // 시트가 올라오는 느낌. 들어올 땐 스프링으로 살짝 붙잡고, 나갈 땐 미련 없이 내려간다 —
            // 닫기는 유저가 이미 결정한 동작이라 끌면 굼떠 보인다.
            enter = slideInVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                initialOffsetY = { it },
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(tween(220), targetOffsetY = { it }) + fadeOut(tween(160)),
        ) {
            SignInGate()
        }
    }
}

/**
 * 마이 탭 안의 화면 스택. 게스트는 계정 화면 대신 로그인 유도를 본다 —
 * 마이페이지의 모든 행이 계정을 전제하므로 빈 화면을 보여줄 수가 없다.
 */
@Composable
private fun MyTab(
    bottomInset: Dp,
    route: MyRoute,
    onRoute: (MyRoute) -> Unit,
    onPlayPick: (Api.Pick) -> Unit,
    onGoFeed: () -> Unit,
) {
    // 요약 행이 이미 받아둔 첫 페이지를 목록 화면에 그대로 물려준다(재조회 0).
    var myPicks by remember { mutableStateOf<List<Api.Pick>>(emptyList()) }
    var myPicksCursor by remember { mutableStateOf<String?>(null) }
    val onMyPicks: (List<Api.Pick>, String?) -> Unit = { l, c -> myPicks = l; myPicksCursor = c }

    // 시스템 뒤로가기로도 한 칸 나온다. 화면마다 달지 않고 여기 하나로 두는 이유:
    // 스택을 아는 건 이 컴포저블뿐이고, 안 달면 하위 화면에서 뒤로가기가 앱을 종료시킨다.
    BackHandler(enabled = route != MyRoute.ROOT) { onRoute(route.parent) }

    Box(Modifier.fillMaxSize().padding(bottom = bottomInset)) {
        if (Session.state == AuthState.GUEST) {
            GuestSignInPrompt()
            return@Box
        }
        // iOS의 푸시/팝처럼 옆으로 민다. 라이브러리 없이 AnimatedContent 하나로 되고,
        // 깊이(뎁스)를 비교해 들어갈 땐 오른쪽에서, 나올 땐 왼쪽에서 들어오게 방향을 뒤집는다.
        AnimatedContent(
            targetState = route,
            transitionSpec = {
                val forward = targetState.depth > initialState.depth
                val dir = if (forward) 1 else -1
                // 감속 곡선(EaseOutCubic)이라 끝에서 부드럽게 멎는다. 선형 tween은 딱 멈춰서
                // 화면이 "붙는" 느낌이 난다.
                val easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
                // 들어오는 화면은 전체 폭, 나가는 화면은 1/4만 — iOS 푸시처럼 뒤 화면이
                // 살짝 밀리며 깊이가 생긴다. 페이드는 짧게 겹쳐 두 화면이 동시에 보이는 구간을 줄인다.
                (slideInHorizontally(tween(300, easing = easing)) { w -> dir * w } +
                    fadeIn(tween(150)))
                    .togetherWith(
                        slideOutHorizontally(tween(300, easing = easing)) { w -> -dir * w / 4 } +
                            fadeOut(tween(150))
                    )
            },
            label = "myTab",
        ) { current ->
        when (current) {
            MyRoute.ROOT -> MyPageScreen(
                onOpenDiggingProfile = { onRoute(MyRoute.DIGGING) },
                onOpenSeedPicker = { onRoute(MyRoute.SEEDS) },
                onOpenArtistRequests = { onRoute(MyRoute.ARTIST_REQUESTS) },
                onOpenBlockedUsers = { onRoute(MyRoute.BLOCKED) },
                onOpenNotifications = { onRoute(MyRoute.NOTIFICATIONS) },
                onOpenWhatsNew = { onRoute(MyRoute.WHATS_NEW) },
            )

            MyRoute.DIGGING -> DiggingProfileScreen(
                onBack = { onRoute(MyRoute.ROOT) },
                onSeeAllHypes = { onRoute(MyRoute.HYPES) },
                onSeeAllPicks = { list, c -> onMyPicks(list, c); onRoute(MyRoute.MY_PICKS) },
            )

            MyRoute.MY_PICKS -> MyPicksScreen(
                initial = myPicks,
                initialCursor = myPicksCursor,
                onBack = { onRoute(MyRoute.DIGGING) },
                onOpen = onPlayPick,
            )

            MyRoute.HYPES -> HypeHistoryScreen(onBack = { onRoute(MyRoute.DIGGING) })
            MyRoute.SEEDS -> SeedPickerScreen(onBack = { onRoute(MyRoute.ROOT) }, onFindTracks = onGoFeed)
            MyRoute.ARTIST_REQUESTS -> ArtistRequestScreen(onBack = { onRoute(MyRoute.ROOT) })
            MyRoute.BLOCKED -> BlockedUsersScreen(onBack = { onRoute(MyRoute.ROOT) })
            MyRoute.NOTIFICATIONS -> NotificationSettingsScreen(onBack = { onRoute(MyRoute.ROOT) })
            // 마이페이지에서 직접 열면 전체 로그(highlight = null).
            MyRoute.WHATS_NEW -> WhatsNewSheet(onDismiss = { onRoute(MyRoute.ROOT) })
        }
        }
    }
}

/** `depth`는 전환 방향 판정용 — 값이 커지는 쪽이 "더 들어가는" 것이다. */
enum class MyRoute(val depth: Int) {
    ROOT(0),
    DIGGING(1), SEEDS(1), ARTIST_REQUESTS(1), BLOCKED(1), NOTIFICATIONS(1), WHATS_NEW(1),
    HYPES(2), MY_PICKS(2),
}

/**
 * 뒤로가기가 갈 곳. 화면의 `onBack`이 가리키는 곳과 같아야 한다 —
 * 버튼과 시스템 뒤로가기가 다른 데로 가면 그게 더 헷갈린다.
 */
private val MyRoute.parent: MyRoute
    get() = when (this) {
        MyRoute.HYPES, MyRoute.MY_PICKS -> MyRoute.DIGGING
        else -> MyRoute.ROOT
    }

/**
 * 픽 재생. 피드 화면을 그대로 쓰되 목록만 픽 상세로 갈아끼운다.
 * 뷰모델을 피드 탭과 공유하면 안 되므로 `key`로 별도 인스턴스를 잡는다 —
 * 같은 걸 쓰면 픽을 열었다 닫는 순간 피드 탭이 픽 목록을 들고 있게 된다.
 */
private class PickPlay(val card: Api.PickCard, val tracks: List<Api.FeedItem>, val startIndex: Int)

/** 픽 탭 스택 한 칸. */
private sealed interface PickRoute {
    data class All(val section: PickSection) : PickRoute
    data class Detail(val kind: String, val id: Long, val source: String, val position: Int?) : PickRoute
}

/** 맨 위 층만 배치한다. 아래 층은 측정만 하고 안 그려서 그리기·터치가 없고 상태는 남는다. */
@Composable
private fun PickLayer(visible: Boolean, content: @Composable () -> Unit) {
    Box(if (visible) Modifier.fillMaxSize() else Modifier.layout { m, c -> m.measure(c); layout(0, 0) {} }) { content() }
}

@Composable
private fun PickPlayback(play: PickPlay, bottomInset: Dp, onBack: () -> Unit) {
    val vm: FeedViewModel = viewModel(key = "pick-${play.card.kind}-${play.card.id}")
    // 들어올 때마다 컴포지션 중에 채운다. 피드 화면이 첫 구성에서 vm.lastPage로 시작 칸을 잡는다.
    val official = !play.card.isUser
    val nickname = if (official) "Dignify" else play.card.nickname.orEmpty()
    remember(vm, play) { vm.startPick(nickname, official, play.tracks, play.startIndex); true }
    BackHandler(onBack = onBack)
    Box(Modifier.fillMaxSize()) {
        FeedScreen(bottomInset = bottomInset, onSwipeOutOfRange = onBack, vm = vm)
        IconButton(
            onClick = onBack,
            modifier = Modifier.statusBarsPadding().padding(8.dp),
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = Color.White,
            )
        }
    }
}

/**
 * 게스트가 계정 기능을 건드렸을 때 덮는 로그인 화면. iOS는 시트로 띄우는데, 여기선
 * 전체를 덮는다 — 로그인 화면이 세로로 꽉 차는 구성이라 부분 시트에 넣으면 잘린다.
 * 뒤로가기로 닫히고, 닫아도 하던 자리가 그대로 남는다.
 */
@Composable
private fun SignInGate() {
    BackHandler { Session.dismissSignInGate() }
    Box(
        Modifier
            .fillMaxSize()
            // 위쪽 모서리를 깎아 "덮인 화면이 뒤에 있다"를 드러낸다 — 전체를 각지게 덮으면
            // 화면이 교체된 것처럼 보여서 닫을 수 있다는 게 안 읽힌다.
            .clip(RoundedCornerShape(topStart = DSRadius.large, topEnd = DSRadius.large))
            .background(DSColor.background),
    ) {
        SignInScreen(isGate = true)
        TextButton(
            onClick = { Session.dismissSignInGate() },
            modifier = Modifier.statusBarsPadding().padding(8.dp),
        ) {
            Text(stringResource(R.string.cancel), style = DSTypography.body, color = DSColor.textSecondary)
        }
    }
}

/** iOS `GuestSignInPromptView` 이식. */
@Composable
private fun GuestSignInPrompt() {
    DSFitOrScroll(
        Modifier.fillMaxSize().background(DSColor.background).statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 40.dp, vertical = 24.dp),
    ) {
        DSBrandMark(size = 56.dp)
        Text(
            stringResource(R.string.guest_prompt_title),
            style = DSTypography.title2,
            color = DSColor.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            stringResource(R.string.guest_prompt_message),
            style = DSTypography.body,
            color = DSColor.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp),
        )
        Button(
            onClick = { Session.requireAccount("mypage") },
            shape = RoundedCornerShape(DSRadius.medium),
            colors = ButtonDefaults.buttonColors(containerColor = DSColor.brand),
            modifier = Modifier
                .padding(top = 24.dp)
                .fillMaxWidth()
                .heightIn(min = 52.dp),
        ) {
            Text(stringResource(R.string.guest_prompt_action), style = DSTypography.headline, color = Color.White)
        }
    }
}

@Composable
private fun TabBar(
    current: AppTab,
    onSelect: (AppTab) -> Unit,
    height: Dp,
    onFeed: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(if (onFeed) Color.Black.copy(alpha = 0.55f) else DSColor.background)
            .navigationBarsPadding()
            .height(height),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TabItem(Icons.Filled.Home, R.string.tab_feed, current == AppTab.FEED, onFeed, Modifier.weight(1f)) {
            onSelect(AppTab.FEED)
        }
        TabItem(Icons.Filled.LibraryMusic, R.string.tab_picks, current == AppTab.PICKS, onFeed, Modifier.weight(1f)) {
            onSelect(AppTab.PICKS)
        }
        TabItem(Icons.Filled.Person, R.string.tab_my, current == AppTab.MY, onFeed, Modifier.weight(1f)) {
            onSelect(AppTab.MY)
        }
    }
}

@Composable
private fun TabItem(
    icon: ImageVector,
    labelRes: Int,
    selected: Boolean,
    onFeed: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val tint = when {
        selected -> DSColor.brand
        onFeed -> Color.White.copy(alpha = 0.6f)
        else -> DSColor.textTertiary
    }
    Column(
        modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(stringResource(labelRes), color = tint, style = DSTypography.micro, maxLines = 1)
    }
}

/**
 * 저장된 토큰으로 /users/me를 확인하는 동안의 화면. iOS `LaunchLoadingView`와 같은 자리.
 * 로그인 뒤 곡 후보를 받는 동안에도 같은 화면에 원형 인디케이터만 더해 쓴다(앱 실행 땐 없음).
 */
@Composable
private fun LaunchTitle(showsProgress: Boolean = false) {
    Box(
        Modifier
            .fillMaxSize()
            .background(DSColor.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DSBrandMark(size = 56.dp)
            Text(
                "Dignify",
                style = DSTypography.title,
                color = DSColor.textPrimary,
                modifier = Modifier.padding(top = 12.dp),
            )
            if (showsProgress) {
                CircularProgressIndicator(
                    color = DSColor.textTertiary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.padding(top = 12.dp).size(20.dp),
                )
            }
        }
    }
}
