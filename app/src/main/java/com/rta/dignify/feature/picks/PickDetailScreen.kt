package com.rta.dignify.feature.picks

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.border
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import com.rta.dignify.core.network.ApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.rta.dignify.R
import com.rta.dignify.core.analytics.Analytics
import com.rta.dignify.core.auth.Session
import com.rta.dignify.core.designsystem.DSColor
import com.rta.dignify.core.designsystem.DSRadius
import com.rta.dignify.core.designsystem.DSTypography
import com.rta.dignify.core.designsystem.rememberReduceMotion
import com.rta.dignify.core.network.Api
import com.rta.dignify.core.network.itunesArtworkUrl
import com.rta.dignify.feature.feed.TrackDetailSheet
import kotlinx.coroutines.launch

/**
 * 픽 상세(Picks 화면 개선 1.0 항목 6). 카드 탭이 바로 재생이던 자리 — **진입 시 자동재생 없음.**
 * 「전체 재생」 = 첫 곡부터, 곡 행 탭 = 그 곡부터. 둘 다 기존 픽 재생(피드 화면)으로 넘긴다.
 *
 * 상세(`GET /picks/{kind}/{id}`)는 재생 수를 안 센다. 유저 픽은 재생을 시작할 때 옛 `GET /picks/{id}`를 불러
 * 서버가 거기서 센다 — 곡 목록은 상세가 받은 것을 그대로 쓴다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PickDetailScreen(
    kind: String,
    id: Long,
    /** PostHog: 어디서 들어왔나 · 몇 번째 카드였나. */
    source: String,
    position: Int?,
    onBack: () -> Unit,
    onPlay: (card: Api.PickCard, tracks: List<Api.FeedItem>, startIndex: Int) -> Unit,
    onOpenPick: (card: Api.PickCard, source: String, position: Int) -> Unit,
    onSeeAll: (PickSection) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var detail by remember(kind, id) { mutableStateOf<Api.PickBoardDetail?>(null) }
    var others by remember(kind, id) { mutableStateOf<List<Api.PickCard>>(emptyList()) }
    var loadFailed by remember(kind, id) { mutableStateOf(false) }
    // 지워진 픽(공유 링크·옛 목록). 다시 시도해도 안 나오니 안내만 한다.
    var gone by remember(kind, id) { mutableStateOf(false) }
    var reloadTick by remember { mutableIntStateOf(0) }
    var detailTrackId by remember { mutableStateOf<Int?>(null) }
    var sharing by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    // 상세와 다른 픽을 다 받은 뒤 한 번에 그린다 — 따로 그리면 아래 영역이 나중에 끼어든다.
    // 픽 수정이 저장되면 다시 받는다(그동안 옛 내용이 그대로 보인다).
    LaunchedEffect(kind, id, reloadTick, PickEdits.editTick) {
        loadFailed = false
        coroutineScope {
            // 다른 픽은 없어도 화면이 선다 — 실패는 줄째 숨긴다.
            val othersRequest = async { runCatching { Session.api.pickOthers(kind, id, null).items }.getOrNull() }
            try {
                val loaded = Session.api.pickBoardDetail(kind, id)
                others = othersRequest.await() ?: others
                detail = loaded
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                othersRequest.cancel()
                if (e is ApiException && e.code == "PICK_DOES_NOT_EXIST") {
                    if (!gone) Analytics.capture("pick_unavailable", mapOf("pick_id" to id, "kind" to kind, "source" to source))
                    gone = true
                } else {
                    loadFailed = true
                }
            }
        }
    }

    val loaded = detail
    val card = loaded?.pick?.let(PickEdits::apply)
    val tracks = loaded?.tracks

    val play: (Int, String) -> Unit = { index, mode ->
        if (card != null && !tracks.isNullOrEmpty()) {
            Analytics.capture(
                "pick_opened",
                buildMap {
                    put("pick_id", card.id)
                    put("kind", card.kind)
                    put("mode", mode)             // all | track
                    put("track_index", index)
                    put("source", source)
                    position?.let { put("position", it) }
                    card.reason?.let { put("reason", it) }
                },
            )
            // 재생 수는 옛 엔드포인트에서만 센다. 응답은 버린다(곡 목록은 이미 있다).
            if (card.isUser && !PickMock.active) scope.launch { runCatching { Session.api.pickDetail(card.id) } }
            onPlay(card, tracks, index)
        }
    }

    val reduceMotion = rememberReduceMotion()
    Box(Modifier.fillMaxSize().background(DSColor.pickBackground)) {
        if (card == null) {
            Column(Modifier.fillMaxSize()) {
                PickNavBar(null, onBack)
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (gone) Text(stringResource(R.string.pick_gone), style = DSTypography.body, color = DSColor.textOnDarkSecondary)
                    else if (loadFailed) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.feed_load_failed), style = DSTypography.bodyMedium, color = Color.White)
                        TextButton(onClick = { reloadTick++ }) {
                            Text(stringResource(R.string.feed_retry), color = DSColor.pickAccent)
                        }
                    } else CircularProgressIndicator(color = DSColor.pickAccent)
                }
            }
            return@Box
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
            item { Hero(card, loaded.genres, onBack) }
            item {
                // 재생 줄: 「전체 재생」 + 🔥 + 공유, 모두 높이 56. 에디터·주간은 🔥 없음.
                Row(
                    Modifier.padding(horizontal = 20.dp).padding(top = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clip(RoundedCornerShape(DSRadius.medium))
                            .background(DSColor.brand)
                            .clickable(enabled = !tracks.isNullOrEmpty()) { play(0, "all") },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Text(
                            stringResource(R.string.pick_play_all),
                            maxLines = 1,
                            style = DSTypography.headline,
                            color = Color.White,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    if (card.isUser) {
                        PickFireButton(
                            on = card.myFire,
                            size = 56.dp,
                            // 내 픽은 표시만(시안).
                            onClick = if (card.isMine) null else ({ scope.launch { PickEdits.toggleFire(card, "detail") } }),
                            shape = RoundedCornerShape(DSRadius.medium),
                        )
                    }
                    SquareButton(background = DSColor.fillOnDarkSubtle, onClick = {
                        Analytics.capture("pick_shared", mapOf("pick_id" to card.id, "kind" to card.kind, "location" to "detail"))
                        sharing = true
                    }) {
                        Icon(Icons.Filled.Share, stringResource(R.string.share), tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
            item {
                Text(
                    stringResource(R.string.pick_track_count, tracks?.size ?: card.trackCount),
                    style = DSTypography.title2,
                    color = Color.White,
                    modifier = Modifier.padding(start = 20.dp, top = 32.dp, bottom = 6.dp),
                )
            }
            itemsIndexed(tracks.orEmpty(), key = { _, it -> it.trackId }) { index, track ->
                TrackRow(
                    track = track,
                    // ponytail: 보이는 행 기준이 아니라 순번 기준 엇갈림(6행 주기, iOS와 같음). 긴 목록 아래쪽이 늦게 시작하지 않게.
                    delayMs = (index % 6) * 600,
                    reduceMotion = reduceMotion,
                    onClick = { play(index, "track") },
                    onMore = { if (Session.requireAccount("track_detail")) detailTrackId = track.trackId },
                )
            }
            val visibleOthers = PickEdits.visible(others)
            if (visibleOthers.isNotEmpty()) {
                item {
                    val title = when (card.kind) {
                        PICK_KIND_EDITOR -> stringResource(R.string.pick_others_editor)
                        PICK_KIND_WEEKLY -> stringResource(R.string.pick_others_weekly)
                        else -> stringResource(R.string.pick_others_user, card.nickname.orEmpty())
                    }
                    // 유저 픽은 다른 픽이 3개 이상일 때만 전체보기(적은데 있으면 콘텐츠가 없어 보인다).
                    val seeAll = !card.isUser || loaded.otherCount >= 3
                    PickSectionHeader(
                        title,
                        onSeeAll = if (seeAll) ({ onSeeAll(PickSection.Others(card.kind, card.id, title)) }) else null,
                        modifier = Modifier.padding(top = 40.dp, bottom = 14.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(visibleOthers, key = { _, it -> it.listKey }) { index, other ->
                            PickMiniTile(other) { onOpenPick(other, "detail_others", index) }
                        }
                    }
                }
            }
            item { Box(Modifier.navigationBarsPadding()) }
        }
    }

    detailTrackId?.let { TrackDetailSheet(trackId = it, onDismiss = { detailTrackId = null }) }
    if (sharing && card != null) {
        PickShare(
            card.toSharePick(card.displayTitle(), stringResource(R.string.pick_author_official)),
            tracks?.map { it.trackName to it.artistName },
            link = PickLink.url(card.kind, card.id),
        ) { sharing = false }
    }
}

/** 흐린 커버 배경 + 커버 180 + 제목 + `작성자 • 🔥 N` + 장르 칩 전부 + 한 줄 소개. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Hero(card: Api.PickCard, genres: List<String>, onBack: () -> Unit) {
    val cover = card.coverUrl?.itunesArtworkUrl(600)
    Box(Modifier.fillMaxWidth()) {
        if (cover != null) {
            // 시안: blur 40, 70%, 아래로 지면색에 녹는다. minSdk 26이라 31 미만은 blur가 안 걸리고 어둡게만 깔린다.
            AsyncImage(
                model = cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().blur(40.dp).graphicsLayer { alpha = 0.7f },
            )
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.2f), DSColor.pickBackground)),
                ),
            )
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            PickNavBar(null, onBack, Modifier.fillMaxWidth())
            CoverArt(cover, DSColor.pickElevated, Modifier.size(180.dp).clip(RoundedCornerShape(DSRadius.medium)))
            Text(
                card.displayTitle(),
                style = DSTypography.title1,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 20.dp).padding(top = 20.dp),
            )
            Row(
                Modifier.padding(horizontal = 20.dp).padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    card.authorLabel(),
                    fontSize = 14.sp,
                    color = DSColor.textOnDarkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // 0이면 🔥 부분을 통째로 안 그린다(시안). 에디터·주간은 늘 0.
                if (card.fireCount > 0) {
                    Box(Modifier.size(3.dp).clip(CircleShape).background(DSColor.textOnDarkTertiary))
                    Text("${PickReaction.PRIMARY} ${card.fireCount}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
                }
            }
            if (genres.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(horizontal = 20.dp).padding(top = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    genres.forEach { genre ->
                        Box(
                            Modifier
                                .heightIn(min = 26.dp)
                                .clip(CircleShape)
                                .background(DSColor.fillOnDarkSubtle)
                                .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(genre, fontSize = 12.sp, color = Color.White) }
                    }
                }
            }
            card.description?.takeIf { it.isNotBlank() }?.let { Description(card.id, it) }
        }
    }
}

/** 한 줄 소개 3줄 + 「더보기」. **3줄을 넘을 때만** 붙고, 누르면 높이가 펼쳐진다. */
@Composable
private fun Description(pickId: Long, text: String) {
    var expanded by remember(text) { mutableStateOf(false) }
    var overflows by remember(text) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 16.dp).animateContentSize(),
    ) {
        Text(
            text,
            style = DSTypography.bodySmall,
            color = DSColor.textOnDarkSecondary,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
        )
        if (overflows && !expanded) {
            Text(
                stringResource(R.string.pick_more),
                style = DSTypography.callout.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        Analytics.capture("pick_description_expanded", mapOf("pick_id" to pickId))
                        expanded = true
                    }
                    .padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun SquareButton(background: Color, onClick: (() -> Unit)?, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(DSRadius.medium))
            .background(background)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** 썸네일 52 · 곡명 `bodyMedium` · 가수 13 · ···(곡 상세). */
@Composable
private fun TrackRow(
    track: Api.FeedItem,
    delayMs: Int,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = track.artworkUrl.itunesArtworkUrl(200),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(DSColor.pickElevated),
        )
        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Marquee(track.trackName, DSTypography.bodyMedium.copy(color = Color.White), delayMs, reduceMotion)
            Marquee(
                track.artistName,
                TextStyle(fontSize = 13.sp, color = Color.White.copy(alpha = 0.45f)),
                delayMs + 800,
                reduceMotion,
            )
        }
        IconButton(onClick = onMore) {
            Icon(Icons.Filled.MoreHoriz, null, tint = Color.White.copy(alpha = 0.6f))
        }
    }
}

/**
 * 칸을 넘는 줄만 한 방향으로 흐른다: 1.5초 멈춤 → 같은 글자가 40dp 뒤에서 따라오며 한 바퀴(30dp/s). 오른쪽 끝 12dp 흐림.
 * `basicMarquee`는 애니메이션을 끈 기기에서도 흘러서, 그때는 말줄임으로 그린다.
 */
@Composable
private fun Marquee(text: String, style: TextStyle, startDelayMs: Int, reduceMotion: Boolean) {
    if (reduceMotion) {
        Text(text, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }
    var boxWidth by remember { mutableIntStateOf(0) }
    var textWidth by remember { mutableIntStateOf(0) }
    val fade = with(LocalDensity.current) { 12.dp.toPx() }
    Box(
        Modifier
            .fillMaxWidth()
            .onSizeChanged { boxWidth = it.width }
            .let {
                if (textWidth <= boxWidth) it else it
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            Brush.horizontalGradient(
                                0f to Color.Black,
                                ((size.width - fade) / size.width) to Color.Black,
                                1f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    }
            },
    ) {
        Text(
            text,
            style = style,
            maxLines = 1,
            softWrap = false,
            onTextLayout = { textWidth = it.size.width },
            modifier = Modifier.basicMarquee(
                iterations = Int.MAX_VALUE,
                repeatDelayMillis = 1_500,
                initialDelayMillis = 1_500 + startDelayMs,
                spacing = MarqueeSpacing(40.dp),
                velocity = 30.dp,
            ),
        )
    }
}
