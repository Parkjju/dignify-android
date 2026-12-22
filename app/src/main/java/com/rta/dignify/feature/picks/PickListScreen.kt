package com.rta.dignify.feature.picks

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
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import java.time.temporal.ChronoUnit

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

    LaunchedEffect(Unit) {
        Analytics.capture("pick_list_viewed")
        load()
    }

    val match = PickEdits.visible(home?.match.orEmpty())
    val latest = PickEdits.visible(home?.latest.orEmpty())
    val fire: (Api.PickCard) -> Unit = { card -> scope.launch { PickEdits.toggleFire(card, "list") } }
    val menuFor: (Api.PickCard) -> (() -> Unit)? = { card -> if (card.isUser) ({ if (Session.requireAccount()) menuTarget = card }) else null }

    Box(Modifier.fillMaxSize().background(DSColor.pickBackground)) {
        when {
            isLoading && home == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = DSColor.pickAccent)
            }

            match.isEmpty() && latest.isEmpty() -> EmptyPicks(
                failed = loadFailed,
                onRetry = { scope.launch { load() } },
                onCompose = { if (Session.requireAccount()) showCompose = true },
                modifier = Modifier.align(Alignment.Center),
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
                                    modifier = Modifier.padding(bottom = 12.dp),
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
                                    modifier = Modifier.padding(bottom = 12.dp),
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
                onClick = { if (Session.requireAccount()) showCompose = true },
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
    /** 카드 길게 누르기(0.5초). 1.4.0에서 `···` 버튼을 대신한다. */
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
            // weight를 주지 않는다 — 주면 남는 폭을 전부 먹으려다 짧은 닉네임까지 잘린다.
            // iOS도 닉네임만 lineLimit(1)이고, 시간은 fixedSize라 절대 안 잘린다.
            Text(
                "@${pick.nickname}",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
            // 목록엔 숫자를 안 적는다(1.4.0 — 숫자는 상세에서만).
            Bubble(
                text = PickReaction.PRIMARY,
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
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = if (highlighted) Color.White else Color.White.copy(alpha = 0.7f),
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
            .height(48.dp)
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
    Column(
        modifier.padding(horizontal = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(if (failed) R.string.feed_load_failed else R.string.pick_empty),
            style = DSTypography.title2,
            color = Color.White,
        )
        if (failed) {
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.feed_retry), color = DSColor.pickAccent)
            }
        } else {
            Text(
                stringResource(R.string.pick_empty_message),
                style = DSTypography.body,
                color = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.padding(bottom = 8.dp),
            )
            ComposeButton(onClick = onCompose)
        }
    }
}

/**
 * 픽 `···`. 픽 탭과 프로필의 내 픽 목록이 **같은 시트를 쓴다** — 내 픽에 할 수 있는 일이
 * 두 화면에서 갈리면 어느 쪽이 맞는지 알 수 없다.
 *
 * @param onRename null이면 이름 바꾸기 행이 빠진다(남의 픽).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PickMenuSheet(
    isMine: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onRename: (() -> Unit)? = null,
    onReport: (() -> Unit)? = null,
    onBlock: (() -> Unit)? = null,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DSColor.background) {
        Column(Modifier.navigationBarsPadding()) {
            // 내 픽엔 신고·차단이 없다(자기 자신을 신고할 일이 없다). 남의 픽엔 삭제가 없다.
            // `onReport == null`도 같이 본다 — 내 픽 목록에서 연 시트는 서버가 isMine을
            // 안 채워 보내도 비어 있으면 안 된다.
            if (isMine || onReport == null) {
                if (onRename != null) {
                    MenuRow(Icons.Filled.Edit, stringResource(R.string.pick_rename), false, onRename)
                    HorizontalDivider(Modifier.padding(start = 20.dp), color = DSColor.borderLight)
                }
                MenuRow(Icons.Filled.Delete, stringResource(R.string.pick_delete), true, onDelete)
            } else if (onReport != null && onBlock != null) {
                MenuRow(Icons.Outlined.Flag, stringResource(R.string.report), false, onReport)
                HorizontalDivider(Modifier.padding(start = 20.dp), color = DSColor.borderLight)
                MenuRow(Icons.Outlined.Block, stringResource(R.string.block), true, onBlock)
            }
        }
    }
}

/**
 * 제목 바꾸기 한 칸짜리 알럿. 비워서 저장하면 곡 구성에서 조립한 폴백 제목으로 돌아간다 —
 * 그래서 "지우기"가 아니라 정상 동작이고, 플레이스홀더가 그 결과를 미리 보여준다.
 */
@Composable
internal fun PickRenameDialog(
    current: String?,
    /** 비워서 저장했을 때 보일 제목. */
    placeholder: String,
    onDismiss: () -> Unit,
    onSubmit: (String?) -> Unit,
) {
    var draft by remember { mutableStateOf(current.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pick_rename)) },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { if (it.length <= PickTitle.MAX_LENGTH) draft = it },
                singleLine = true,
                placeholder = { Text(placeholder, maxLines = 1) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = DSColor.brand,
                    cursorColor = DSColor.brand,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(PickTitle.normalized(draft)) }) {
                Text(stringResource(R.string.save), color = DSColor.brand)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = DSColor.textSecondary)
            }
        },
        containerColor = DSColor.background,
    )
}

@Composable
private fun MenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    destructive: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp)
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val tint = if (destructive) DSColor.destructive else DSColor.textPrimary
        Icon(icon, null, tint = tint, modifier = Modifier.width(24.dp))
        Text(label, fontSize = 16.sp, color = tint)
    }
}

/** 신고 사유는 서버 enum 그대로: NICKNAME / CONTENT / OTHER. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportSheet(
    onDismiss: () -> Unit,
    onSubmit: (reason: String, detail: String?) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DSColor.background) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            // iOS 사유 시트엔 제목이 없다 — 세 줄이 전부 "신고 사유"라 제목이 같은 말을 반복한다.
            // 기타는 사유를 못 받으면 운영자가 판단할 근거가 없다. 그 자리에서 입력을 연다.
            var detail by remember { mutableStateOf<String?>(null) }
            listOf(
                "NICKNAME" to R.string.report_reason_nickname,
                "CONTENT" to R.string.report_reason_content,
                "OTHER" to R.string.report_reason_other,
            ).forEach { (reason, label) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (reason == "OTHER") detail = "" else onSubmit(reason, null)
                        }
                        .padding(horizontal = 20.dp)
                        .height(52.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(label), fontSize = 16.sp, color = DSColor.textPrimary)
                }
            }

            detail?.let { current ->
                ReportDetailDialog(
                    text = current,
                    onTextChange = { detail = it },
                    onDismiss = { detail = null },
                    onSubmit = { onSubmit("OTHER", it) },
                )
            }
        }
    }
}

/** "3분 전" 같은 상대 시각. 서버는 ISO-8601로 준다. */
@Composable
private fun relativeTime(raw: String): String {
    val then = runCatching { Instant.parse(raw) }.getOrNull() ?: return ""
    val minutes = ChronoUnit.MINUTES.between(then, Instant.now()).coerceAtLeast(0)
    return when {
        minutes < 1 -> stringResource(R.string.time_just_now)
        minutes < 60 -> stringResource(R.string.time_minutes, minutes)
        minutes < 60 * 24 -> stringResource(R.string.time_hours, minutes / 60)
        else -> stringResource(R.string.time_days, minutes / (60 * 24))
    }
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
            Text(title, style = DSTypography.title2, color = fg)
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
 * 기타 사유 입력. 서버 `ReportCreate.detail`이 `@Size(max = 200)`이라 같은 상한을 건다.
 * 비워도 보낼 수 있게 두지 않는다 — 기타를 고르고 아무 말도 안 쓰면 운영자가 볼 게 없다.
 */
@Composable
private fun ReportDetailDialog(
    text: String,
    onTextChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.report_reason_other)) },
        text = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(DSColor.surface)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                BasicTextField(
                    value = text,
                    onValueChange = { if (it.length <= 200) onTextChange(it) },
                    textStyle = TextStyle(fontSize = 15.sp, color = DSColor.textPrimary),
                    cursorBrush = SolidColor(DSColor.brand),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (text.isEmpty()) {
                            Text(
                                stringResource(R.string.report_detail_hint),
                                fontSize = 15.sp,
                                color = DSColor.textTertiary,
                            )
                        }
                        inner()
                    },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(text.trim()) },
                enabled = text.isNotBlank(),
            ) {
                Text(
                    stringResource(R.string.report),
                    color = if (text.isBlank()) DSColor.textTertiary else DSColor.destructive,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = DSColor.textSecondary)
            }
        },
        containerColor = DSColor.background,
    )
}

/**
 * 픽 공유 카드를 그려 공유 창을 연다. 목록과 상세가 같이 쓴다.
 *
 * [tracks]가 null이면 곡 목록이 목록 응답에 없어서 상세를 한 번 더 부른다. 실패하면 곡 줄 없이
 * 커버·제목만으로 렌더한다 — 공유가 통째로 막히는 것보다 낫다.
 */
@Composable
internal fun PickShare(pick: Api.Pick, tracks: List<Pair<String, String>>?, onDone: () -> Unit) {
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
    ShareCardRenderer(onRendered = { bmp -> shareBitmap(context, bmp, chooser); onDone() }) {
        PickShareCard(
            cover = art,
            title = pick.displayTitle(),
            nickname = pick.nickname,
            trackLines = ready,
            trackCount = pick.trackCount,
        )
    }
}
