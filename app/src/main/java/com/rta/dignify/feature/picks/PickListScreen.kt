package com.rta.dignify.feature.picks

import com.rta.dignify.core.designsystem.DSFitOrScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ColumnScope
import android.text.format.DateUtils
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.rta.dignify.R
import com.rta.dignify.core.auth.AuthState
import com.rta.dignify.core.analytics.Analytics
import com.rta.dignify.core.auth.Session
import com.rta.dignify.core.designsystem.DSColor
import com.rta.dignify.core.designsystem.DSToast
import com.rta.dignify.feature.push.Push
import com.rta.dignify.feature.push.PushOptInPopup
import com.rta.dignify.core.designsystem.DSRadius
import com.rta.dignify.core.designsystem.DSTypography
import com.rta.dignify.core.network.Api
import com.rta.dignify.core.network.itunesArtworkUrl
import com.rta.dignify.core.share.PickShareCard
import com.rta.dignify.core.share.ShareCardRenderer
import com.rta.dignify.core.share.loadArtwork
import com.rta.dignify.core.share.shareBitmap
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * 픽 지면. iOS `PickListView` 이식. 남이 고른 곡 묶음이 최신순으로 깔리고, 카드를 누르면
 * 그 자리에서 재생된다. **게시판이 아니다** — 글이 없고 곡 묶음 + 이모지 반응이 전부다.
 *
 * 앱 전체가 라이트 지면인데 여기만 다크다(iOS와 동일). 흰 배경 위 surface 카드는 대비가
 * 거의 없어 아트워크가 떠 있기만 했다.
 *
 * ponytail: 줌 전환은 아직 없다. 목록·재생·반응이 실제로 도는 걸 본 뒤에 붙인다.
 * 설명 카드 코치마크는 feed_coachmark 1.2에서 지웠다 — 앱의 코치마크는 피드 제스처 하나뿐이다.
 */
/** iOS와 같은 값. 소스별 수락률이 한 표에 모이려면 문자열이 같아야 한다. */
private const val PUSH_SOURCE_PICK = "pick_created"

/**
 * 이 아래면 재생 수를 아예 안 그린다. iOS `PickCard.playCountFloor`와 같은 값이어야 한다 —
 * 한쪽만 바꾸면 같은 픽이 기기에 따라 다른 숫자를 보인다.
 */
private const val PLAY_COUNT_FLOOR = 5

/**
 * Picks 메인(1.4.0): 「내 취향과 겹치는 Pick」 가로 줄 + 「새로 올라온 Pick」 세로 목록. 큰 제목 없음.
 * 순서·제외 규칙은 서버(`GET /picks/home`)가 정한다 — 앱은 받은 순서 그대로 그린다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickListScreen(
    bottomInset: androidx.compose.ui.unit.Dp,
    onOpen: (card: Api.PickCard, source: String, position: Int) -> Unit,
    onSeeAll: (PickSection) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var home by remember { mutableStateOf<Api.PickHome?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadFailed by remember { mutableStateOf(false) }
    var menuTarget by remember { mutableStateOf<Api.PickCard?>(null) }
    var showCompose by remember { mutableStateOf(false) }

    // 첫 픽을 올린 직후에만 알림 권한을 묻는다. 반응 알림이 알릴 대상이 방금 생겼기 때문이고,
    // 그전엔 알림이 무엇을 알리는지 유저가 겪은 적이 없다. iOS PickListView와 같은 판단.
    var justCreatedPick by remember { mutableStateOf(false) }
    var didOfferPush by rememberSaveable { mutableStateOf(false) }
    var showPushOptIn by remember { mutableStateOf(false) }
    val notifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        Analytics.capture(
            "push_permission_result",
            mapOf("granted" to granted, "source" to PUSH_SOURCE_PICK),
        )
    }

    suspend fun load() {
        isLoading = true
        loadFailed = false
        runCatching { Session.api.pickHome() }
            .onSuccess { home = it }
            .onFailure { loadFailed = true }
        isLoading = false
    }

    // 픽 수정이 저장되면 다시 받는다.
    LaunchedEffect(PickEdits.editTick) {
        if (!Session.pickListLogged) {
            Session.pickListLogged = true
            Analytics.capture("pick_list_viewed")
        }
        load()
    }

    val match = PickEdits.visible(home?.match.orEmpty())
    val latest = PickEdits.visible(home?.latest.orEmpty())
    val fire: (Api.PickCard) -> Unit = { card -> scope.launch { PickEdits.toggleFire(card, "list") } }
    val menuFor: (Api.PickCard) -> (() -> Unit)? = { card -> if (card.isUser) ({ if (Session.requireAccount("pick_menu")) menuTarget = card }) else null }

    Box(Modifier.fillMaxSize().background(DSColor.pickBackground)) {
        when {
            isLoading && home == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = DSColor.pickAccent)
            }

            // 탭바 위 영역의 가운데. 안 빼면 글꼴을 키운 짧은 화면에서 버튼이 탭바 뒤로 들어간다.
            match.isEmpty() && latest.isEmpty() -> EmptyPicks(
                failed = loadFailed,
                onRetry = { scope.launch { load() } },
                onCompose = { if (Session.requireAccount("pick_create")) showCompose = true },
                modifier = Modifier.fillMaxSize().statusBarsPadding().padding(bottom = bottomInset),
            )

            // 당겨서 새로고침. 목록이 이미 차 있으면 위 스피너 분기로 안 가므로 같은 플래그가 새로고침 표시가 된다.
            else -> PullToRefreshBox(isRefreshing = isLoading, onRefresh = { scope.launch { load() } }) {
                PickLongPress {
                    LazyColumn(
                        // 마지막 행이 「새 픽」 버튼과 탭바 뒤로 들어가지 않게. 탭바+내비바 + 버튼 48 + 위아래 16.
                        contentPadding = PaddingValues(bottom = bottomInset + 48.dp + 32.dp),
                    ) {
                        item { Spacer(Modifier.statusBarsPadding().height(16.dp)) }
                        if (match.isNotEmpty()) {
                            item {
                                PickSectionHeader(
                                    stringResource(R.string.pick_section_match),
                                    onSeeAll = { onSeeAll(PickSection.Match) },
                                    modifier = Modifier.padding(bottom = 14.dp),
                                )
                            }
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    itemsIndexed(match, key = { _, it -> it.listKey }) { index, card ->
                                        PickRailTile(card, onOpen = { onOpen(card, "main_match", index) }, onMenu = menuFor(card))
                                    }
                                }
                            }
                            item { Spacer(Modifier.height(32.dp)) }
                        }
                        if (latest.isNotEmpty()) {
                            item {
                                PickSectionHeader(
                                    stringResource(R.string.pick_section_latest),
                                    onSeeAll = { onSeeAll(PickSection.Latest) },
                                    modifier = Modifier.padding(bottom = 14.dp),
                                )
                            }
                            itemsIndexed(latest, key = { _, it -> it.listKey }) { index, card ->
                                PickRowTile(
                                    card,
                                    onOpen = { onOpen(card, "main_latest", index) },
                                    onMenu = menuFor(card),
                                    onFire = if (card.isMine) null else ({ fire(card) }),
                                )
                                Spacer(Modifier.height(16.dp))
                            }
                        }
                    }
                }
            }
        }

        if (match.isNotEmpty() || latest.isNotEmpty()) {
            // 탭바 바로 위에 16dp. bottomInset이 내비바까지 포함하므로 이 값이 곧 「탭바 위」다.
            ComposeButton(
                onClick = { if (Session.requireAccount("pick_create")) showCompose = true },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + 16.dp),
            )
        }
    }

    PickMenuHost(menuTarget) { menuTarget = null }

    if (showCompose) {
        PickComposeSheet(
            onDismiss = { showCompose = false },
            onCreated = {
                showCompose = false
                justCreatedPick = true
                DSToast.show(context.getString(R.string.pick_uploaded))
                scope.launch { load() }
            },
        )
    }

    // 게시 직후가 아니라 **시트가 닫힌 뒤**에 묻는다(시트 위 팝업은 시트가 내려가면서 같이 사라진다).
    LaunchedEffect(showCompose, justCreatedPick) {
        if (showCompose || !justCreatedPick) return@LaunchedEffect
        justCreatedPick = false
        if (didOfferPush || Session.state != AuthState.SIGNED_IN) return@LaunchedEffect
        if (!Push.canAskNotificationPermission(context) || Session.promptedThisSession) return@LaunchedEffect
        Analytics.capture("push_optin_shown", mapOf("source" to PUSH_SOURCE_PICK))
        didOfferPush = true
        Session.promptedThisSession = true
        showPushOptIn = true
    }

    PushOptInPopup(
        visible = showPushOptIn,
        title = stringResource(R.string.push_optin_pick_title),
        message = stringResource(R.string.push_optin_pick_message),
        onAccept = {
            Analytics.capture("push_optin_accepted", mapOf("source" to PUSH_SOURCE_PICK))
            showPushOptIn = false
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
        onDecline = {
            Analytics.capture("push_optin_declined", mapOf("source" to PUSH_SOURCE_PICK))
            showPushOptIn = false
        },
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PickCard(
    pick: Api.Pick,
    /** 카드 탭 = 픽 상세(1.4.0). */
    onOpen: () -> Unit,
    /** null이면 반응 버블이 **표시 전용**이 된다(내 픽 목록 — 할 수 있는 건 조회와 삭제뿐). */
    onReact: (() -> Unit)?,
    /** `···` 버튼과 카드 길게 누르기(0.5초). */
    onMenu: () -> Unit,
    /** null이면 공유 버튼을 숨긴다(프리뷰 카드). */
    onShare: (() -> Unit)? = null,
) {
    // 시안의 0.5초(iOS 기본값)에 맞춘다. 안드로이드 기본은 0.4초.
    val base = LocalViewConfiguration.current
    val longPress = remember(base) {
        object : ViewConfiguration by base {
            override val longPressTimeoutMillis = 500L
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides longPress) {
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(DSColor.pickSurface)
            .combinedClickable(onClick = onOpen, onLongClick = onMenu)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 작성자가 맨 위 한 줄. 아바타 원은 iOS에서 뺐다 — 대부분이 digger_ 자동 닉네임이라
        // 모든 카드에 같은 글자가 찍혀 구분이 아니라 반복만 만들었다.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // 시간·메뉴가 제 폭을 먼저 갖고 닉네임이 나머지에서 줄어든다(iOS도 시간은 fixedSize).
                Text(
                    "@${pick.nickname}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (pick.isOfficial) {
                    Icon(
                        Icons.Filled.Verified,
                        contentDescription = stringResource(R.string.pick_official),
                        tint = DSColor.pickAccent,
                        modifier = Modifier.size(13.dp),
                    )
                }
                Text("·", fontSize = 13.sp, color = Color.White.copy(alpha = 0.3f))
                Text(
                    relativeTime(pick.createdAt),
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.45f),
                    maxLines = 1,
                )
            }
            Icon(
                Icons.Filled.MoreHoriz,
                contentDescription = stringResource(R.string.pick_more),
                tint = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.clip(CircleShape).clickable(onClick = onMenu).padding(4.dp).size(20.dp),
            )
        }

        // 제목이 미디어 위에 온다 — 커버를 보기 전에 무슨 묶음인지 읽힌다.
        Text(
            pick.displayTitle(),
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )

        // 배경은 1번 곡 커버를 크게 흐린 것 — 픽마다 색이 달라 그 픽의 것으로 읽히고,
        // 단색 블록처럼 비어 보이지 않는다.
        Box(
            Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(DSColor.pickBackground),
            contentAlignment = Alignment.Center,
        ) {
            pick.thumbnails.firstOrNull()?.let { url ->
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(url.itunesArtworkUrl(400)).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().blur(28.dp),
                )
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
            }
            ThumbnailStack(pick.thumbnails, pick.trackCount)
        }

        // 반응·곡 수는 왼쪽. 버블이 배경을 갖는 덕에 이모지가 지면에 겉돌지 않는다.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val mine = pick.myReaction == PickReaction.PRIMARY
            val count = pick.reactions[PickReaction.PRIMARY] ?: 0
            Bubble(
                text = if (count > 0) "${PickReaction.PRIMARY} $count" else PickReaction.PRIMARY,
                highlighted = mine,
                onClick = onReact,
            )
            // 곡 수는 표시 전용이라 알약을 안 씌운다 — 같은 버블을 두르면 누르면 뭔가
            // 일어날 것처럼 보인다. 이 행에서 배경 있는 것만 버튼이다.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(start = 4.dp),
            ) {
                Icon(
                    Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.45f),
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    stringResource(R.string.pick_track_count, pick.trackCount),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.45f),
                    maxLines = 1,
                )
            }
            // 재생 수도 같은 규칙(알약 없음). **PLAY_COUNT_FLOOR 미만이면 아예 안 그린다** —
            // "3번 재생됨"은 창작자에게 0보다 나쁜 신호다. 도달을 보여주려고 넣은 자리가
            // 안 읽혔다는 통보가 된다.
            val plays = pick.playCount
            if (plays != null && plays >= PLAY_COUNT_FLOOR) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(start = 6.dp),
                ) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        stringResource(R.string.pick_play_count, plays),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.45f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            // 9:16 이미지 카드로 내보낸다. 텍스트만 보내면 받는 쪽엔 곡이 하나도 안 보이고,
            // 픽을 열어줄 웹 페이지가 없어 링크로도 못 만든다.
            onShare?.let { share ->
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(DSColor.pickElevated)
                        .clickable(onClick = share)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Icon(
                        Icons.Filled.Share,
                        contentDescription = stringResource(R.string.share),
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun Bubble(
    text: String,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        color = if (highlighted) Color.White else Color.White.copy(alpha = 0.8f),
        modifier = modifier
            .clip(CircleShape)
            .background(if (highlighted) DSColor.brand else DSColor.pickElevated)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

/**
 * 커버 최대 3장을 겹쳐 쌓는다. iOS `PickThumbnailStack` 이식.
 *
 * 세로 카드에선 아트워크가 주인공이라 크게 잡고(150dp) 대신 겹침을 줄여 옆으로 편다.
 * 각도는 4도만 — 큰 커버가 많이 기울면 촌스럽다. 남은 곡 수는 **맨 앞 장 한가운데**에 얹어
 * 스택 전체가 "몇 곡짜리 묶음"이라는 하나의 오브젝트로 읽히게 한다.
 */
@Composable
private fun ThumbnailStack(urls: List<String>, trackCount: Int) {
    val side = 150.dp
    val shiftX = 40.dp
    val tilt = 4f
    val shown = urls.take(3)
    if (shown.isEmpty()) return
    val extra = trackCount - shown.size

    Box(
        Modifier.size(
            width = side + shiftX * (shown.size - 1).coerceAtLeast(0),
            height = side + 10.dp,
        )
    ) {
        // 뒤 장부터 그려야 1번 곡이 맨 위에 온다.
        shown.indices.reversed().forEach { index ->
            val t = if (shown.size > 1) index.toFloat() / (shown.size - 1) else 0f
            Box(
                Modifier
                    .offset(x = shiftX * t)
                    .size(side)
                    .rotate(t * tilt)
                    // 그림자가 깊이를 만든다 — 앞 장이 더 떠 보인다.
                    .shadow(
                        elevation = if (index == 0) 9.dp else 4.dp,
                        shape = RoundedCornerShape(DSRadius.large),
                    )
                    .clip(RoundedCornerShape(DSRadius.large))
                    // 다크(목록)와 라이트(만들기) 양쪽에 쓰이므로 중립 회색 자리표시.
                    .background(Color.Gray.copy(alpha = 0.25f)),
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(shown[index].itunesArtworkUrl(400)).crossfade(true).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (index == 0 && extra > 0) {
                    Box(
                        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("+$extra", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposeButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            // 브랜드색 그림자가 목록 위에 떠 있다는 걸 만든다.
            .shadow(12.dp, CircleShape, ambientColor = DSColor.brand, spotColor = DSColor.brand)
            .clip(CircleShape)
            .background(DSColor.brand)
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(14.dp))
        Text(
            stringResource(R.string.pick_new),
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun EmptyPicks(
    failed: Boolean,
    onRetry: () -> Unit,
    onCompose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DSFitOrScroll(modifier, contentPadding = PaddingValues(horizontal = 32.dp, vertical = 24.dp)) {
        if (!failed) Box(
            Modifier
                .padding(bottom = 20.dp)
                .size(72.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(DSColor.pickSurface),
            contentAlignment = Alignment.Center,
        ) { Text("🎵", fontSize = 32.sp) }
        Text(
            stringResource(if (failed) R.string.feed_load_failed else R.string.pick_empty),
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(if (failed) R.string.try_again_later else R.string.pick_empty_message),
            fontSize = 14.sp,
            color = Color.White.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
        )
        Box(
            Modifier
                .clip(RoundedCornerShape(DSRadius.medium))
                .background(if (failed) DSColor.fillOnDarkSubtle else DSColor.brand)
                .clickable(onClick = if (failed) onRetry else onCompose)
                .heightIn(min = 48.dp)
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(if (failed) R.string.feed_retry else R.string.pick_make_first),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
    }
}

/** 픽 메뉴·신고 시트의 껍데기. 픽 지면이 다크라 시트도 다크다(iOS `PickMenuSheet`). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DSColor.pickElevated,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.3f)) },
    ) {
        Column(
            Modifier.imePadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            content = content,
        )
    }
}

@Composable
private fun SheetRow(label: String, destructive: Boolean = false, onClick: () -> Unit) {
    Text(
        label,
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (destructive) DSColor.destructive else Color.White,
        // 한 줄로 자르면 "@긴닉네임 차단"에서 뒤의 "차단"이 사라진다.
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 60.dp)
            .wrapContentHeight()
            .padding(horizontal = 32.dp),
    )
}

@Composable
private fun SheetDivider() =
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Color.White.copy(alpha = 0.08f))

@Composable
private fun SheetCancel(onClick: () -> Unit) {
    Box(
        Modifier
            .padding(start = 16.dp, end = 16.dp, top = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(DSRadius.medium))
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.cancel), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

/**
 * 픽 메뉴. 픽 탭과 프로필의 내 픽 목록이 **같은 시트를 쓴다** — 내 픽에 할 수 있는 일이
 * 두 화면에서 갈리면 어느 쪽이 맞는지 알 수 없다.
 *
 * 내 픽 = 수정·삭제, 남의 픽 = 신고·차단.
 */
@Composable
internal fun PickMenuSheet(
    isMine: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    nickname: String = "",
    onReport: () -> Unit = {},
    onBlock: () -> Unit = {},
) {
    PickSheet(onDismiss) {
        if (isMine) {
            SheetRow(stringResource(R.string.pick_edit), onClick = onEdit)
            SheetDivider()
            SheetRow(stringResource(R.string.pick_delete), destructive = true, onClick = onDelete)
        } else {
            SheetRow(stringResource(R.string.report), onClick = onReport)
            SheetDivider()
            SheetRow(stringResource(R.string.block_user, nickname), destructive = true, onClick = onBlock)
        }
        SheetCancel(onDismiss)
    }
}

/** 신고 사유는 서버 enum 그대로: NICKNAME / CONTENT / OTHER. 기타는 같은 시트에서 사유를 받는다. */
@Composable
internal fun ReportSheet(
    onDismiss: () -> Unit,
    onSubmit: (reason: String, detail: String?) -> Unit,
) {
    var writing by remember { mutableStateOf(false) }
    PickSheet(onDismiss) {
        if (writing) {
            ReportDetailForm { onSubmit("OTHER", it) }
        } else {
            SheetRow(stringResource(R.string.report_reason_nickname)) { onSubmit("NICKNAME", null) }
            SheetDivider()
            SheetRow(stringResource(R.string.report_reason_content)) { onSubmit("CONTENT", null) }
            SheetDivider()
            SheetRow(stringResource(R.string.report_reason_other)) { writing = true }
            SheetCancel(onDismiss)
        }
    }
}

/**
 * 기타 사유 입력. 서버 `ReportCreate.detail`이 `@Size(max = 200)`이라 같은 상한을 건다.
 * 비우면 못 보낸다 — 기타를 고르고 아무 말도 안 쓰면 운영자가 볼 게 없다.
 */
@Composable
private fun ReportDetailForm(onSubmit: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.report_detail_title), style = DSTypography.title2, color = Color.White)
        Text(
            stringResource(R.string.report_detail_message),
            style = DSTypography.body,
            color = Color.White.copy(alpha = 0.5f),
        )
        BasicTextField(
            value = text,
            onValueChange = { text = it.take(200) },
            textStyle = DSTypography.body.copy(color = Color.White),
            cursorBrush = SolidColor(DSColor.pickAccent),
            minLines = 2,
            maxLines = 4,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .focusRequester(focus),
            decorationBox = { inner ->
                if (text.isEmpty()) {
                    Text(
                        stringResource(R.string.report_detail_hint),
                        style = DSTypography.body,
                        color = Color.White.copy(alpha = 0.35f),
                    )
                }
                inner()
            },
        )
        val canSend = text.isNotBlank()
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(DSColor.pickAccent.copy(alpha = if (canSend) 1f else 0.35f))
                .clickable(enabled = canSend) { onSubmit(text.trim()) }
                .heightIn(min = 48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.report_send), style = DSTypography.bodyMedium, color = DSColor.pickBackground)
        }
    }
}

/** "3분 전" 같은 상대 시각. 서버는 ISO-8601로 준다. 문구는 시스템 것(iOS도 시스템 포맷터다). */
private fun relativeTime(raw: String): String {
    val then = runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull() ?: return ""
    val now = System.currentTimeMillis()
    return DateUtils.getRelativeTimeSpanString(minOf(then, now), now, DateUtils.MINUTE_IN_MILLIS).toString()
}

/**
 * 상단바 + 카드 목록. 픽 탭의 목록과 "내가 만든 픽" 화면이 **같은 카드**를 쓴다 —
 * 카드 모양이 두 지면에서 갈리면 같은 것으로 안 읽힌다.
 */
@Composable
fun PickCardList(
    title: String,
    picks: List<Api.Pick>,
    /** 픽 탭은 다크 지면, 프로필의 "내가 만든 픽"은 앱 기본 흰 지면이다(iOS와 동일). */
    dark: Boolean = true,
    onBack: () -> Unit,
    onOpen: (Api.Pick) -> Unit,
    onReact: ((Api.Pick) -> Unit)?,
    onMenu: (Api.Pick) -> Unit,
    onReachEnd: (suspend () -> Unit)? = null,
) {
    val bg = if (dark) DSColor.pickBackground else DSColor.background
    val fg = if (dark) Color.White else DSColor.textPrimary
    Column(Modifier.fillMaxSize().background(bg)) {
        Row(
            Modifier.statusBarsPadding().padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = fg)
            }
            Text(title, style = DSTypography.title2, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LazyColumn(
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(picks, key = { it.pickId }) { pick ->
                PickCard(
                    pick = pick,
                    onOpen = { onOpen(pick) },
                    onReact = onReact?.let { r -> { r(pick) } },
                    onMenu = { onMenu(pick) },
                )
                if (pick.pickId == picks.lastOrNull()?.pickId) {
                    LaunchedEffect(pick.pickId) { onReachEnd?.invoke() }
                }
            }
        }
    }
}


/**
 * 픽 공유 카드를 그려 공유 창을 연다. 목록과 상세가 같이 쓴다.
 *
 * [tracks]가 null이면 곡 목록이 목록 응답에 없어서 상세를 한 번 더 부른다. 실패하면 곡 줄 없이
 * 커버·제목만으로 렌더한다 — 공유가 통째로 막히는 것보다 낫다.
 *
 * @param link 이미지와 같이 보낼 픽 링크. 주간 추천은 없다(null).
 */
@Composable
internal fun PickShare(pick: Api.Pick, tracks: List<Pair<String, String>>?, link: String?, onDone: () -> Unit) {
    val context = LocalContext.current
    var art by remember(pick.pickId) { mutableStateOf<ImageBitmap?>(null) }
    var lines by remember(pick.pickId) { mutableStateOf<List<Pair<String, String>>?>(null) }
    LaunchedEffect(pick.pickId) {
        art = loadArtwork(context, pick.thumbnails.firstOrNull()?.itunesArtworkUrl(600))
        lines = tracks ?: runCatching {
            Session.api.pickDetail(pick.pickId).items.map { it.trackName to it.artistName }
        }.getOrDefault(emptyList())
    }
    val ready = lines ?: return
    val chooser = stringResource(R.string.share)
    ShareCardRenderer(onRendered = { bmp -> shareBitmap(context, bmp, chooser, text = link); onDone() }) {
        PickShareCard(
            cover = art,
            title = pick.displayTitle(),
            nickname = pick.nickname,
            trackLines = ready,
            trackCount = pick.trackCount,
        )
    }
}
