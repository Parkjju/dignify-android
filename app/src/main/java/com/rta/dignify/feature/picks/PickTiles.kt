package com.rta.dignify.feature.picks

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.rta.dignify.core.auth.AuthState
import com.rta.dignify.core.auth.Session
import kotlinx.coroutines.launch
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.rta.dignify.R
import com.rta.dignify.core.designsystem.DSColor
import com.rta.dignify.core.designsystem.DSRadius
import com.rta.dignify.core.designsystem.DSTypography
import com.rta.dignify.core.network.Api
import com.rta.dignify.core.network.itunesArtworkUrl
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

// MARK: 카드 값 (서버 `PickCard`)

const val PICK_KIND_USER = "user"
const val PICK_KIND_EDITOR = "editor"
const val PICK_KIND_WEEKLY = "weekly"

/** 유저 픽만 🔥·신고·수정·길게 누르기가 있다. 에디터·주간은 `Dignify`. */
val Api.PickCard.isUser: Boolean get() = kind == PICK_KIND_USER

/** 리스트 키. id가 kind마다 따로라 kind를 붙이고, 1번 전체보기는 같은 픽이 바퀴마다 다시 오므로 round도. */
val Api.PickCard.listKey: String get() = "$kind-$id-${round ?: 0}"

/** 차단·신고 숨김(로컬). 유저 픽만 대상. */
val Api.PickCard.isHidden: Boolean
    get() = isUser && (nickname in LocalModeration.blocked || id.toString() in LocalModeration.hiddenPickIds)

@Composable
fun Api.PickCard.authorLabel(): String =
    if (isUser) "@${nickname.orEmpty()}" else stringResource(R.string.pick_author_official)

/**
 * 표시 제목. 주간은 서버가 제목을 안 준다(문구 미정, 시안 임시 「11월 5주차 주간 추천」).
 * 유저 픽이 null이면 옛 픽(제목 비움) — 카드엔 폴백 조립 재료(첫 곡·아티스트)가 없어 「닉네임의 픽」.
 */
@Composable
fun Api.PickCard.displayTitle(): String {
    title?.takeIf { it.isNotBlank() }?.let { return it }
    if (kind == PICK_KIND_WEEKLY) {
        val locale = Locale.getDefault()
        val date = runCatching { Instant.parse(publishedAt).atZone(ZoneId.of("Asia/Seoul")).toLocalDate() }.getOrNull()
            ?: return stringResource(R.string.pick_others_weekly)
        return stringResource(
            R.string.pick_weekly_title,
            date.month.getDisplayName(TextStyle.SHORT, locale),
            (date.dayOfMonth - 1) / 7 + 1,
        )
    }
    return stringResource(R.string.pick_untitled, authorLabel())
}

/** 정보줄 `@유저 · 장르1, 장르2 · N곡`. 장르 순서·개수는 서버 값 그대로. */
@Composable
fun Api.PickCard.infoLine(): String = buildList {
    add(authorLabel())
    if (genres.isNotEmpty()) add(genres.joinToString(", "))
    add(stringResource(R.string.pick_track_count, trackCount))
}.joinToString(" · ")

/** 공유 카드는 옛 `Api.Pick`을 받는다. 닉네임 자리는 에디터·주간이면 `Dignify`. */
fun Api.PickCard.toSharePick(title: String, author: String) = Api.Pick(
    pickId = id,
    title = title,
    nickname = if (isUser) nickname.orEmpty() else author,
    isMine = isMine,
    isOfficial = !isUser,
    createdAt = publishedAt,
    trackCount = trackCount,
    thumbnails = listOfNotNull(coverUrl),
)

/** 낙관적 🔥 토글. */
fun Api.PickCard.toggledFire(on: Boolean): Api.PickCard =
    copy(myFire = on, fireCount = (fireCount + if (on) 1 else -1).coerceAtLeast(0))

// MARK: 공용 조각

/** 카드 길게 누르기 0.5초(시안 = iOS 기본값). 안드로이드 기본은 0.4초라 이 안에서만 늘린다. */
@Composable
fun PickLongPress(content: @Composable () -> Unit) {
    val base = LocalViewConfiguration.current
    val config = remember(base) {
        object : ViewConfiguration by base {
            override val longPressTimeoutMillis = 500L
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides config, content = content)
}

/** 탭 = 상세, 길게 누르기 = 메뉴(유저 픽만 — null이면 길게 누르기 없음). */
@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.pickPress(onClick: () -> Unit, onLongClick: (() -> Unit)?): Modifier =
    combinedClickable(onClick = onClick, onLongClick = onLongClick)

@Composable
private fun Cover(url: String?, modifier: Modifier, size: Int = 600) =
    CoverArt(url?.itunesArtworkUrl(size), DSColor.pickElevated, modifier)

/** 픽 커버. 주소가 없거나 못 받으면 음표를 얹는다 — 받는 중엔 빈 칸이다(iOS `RemoteImage.missingIcon`). */
@Composable
fun CoverArt(url: String?, background: Color, modifier: Modifier, contentDescription: String? = null) {
    var missing by remember(url) { mutableStateOf(url == null) }
    Box(modifier.background(background), contentAlignment = Alignment.Center) {
        if (missing) Icon(Icons.Filled.MusicNote, null, tint = DSColor.textTertiary, modifier = Modifier.size(20.dp))
        AsyncImage(
            model = url,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            onError = { missing = true },
        )
    }
}

@Composable
private fun InfoText(text: String) {
    Text(text, fontSize = 13.sp, color = DSColor.textOnDarkTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** 섹션 제목 `title2` 흰색 + 「전체보기」(`pickAccent`). 좌우 20. */
@Composable
fun PickSectionHeader(title: String, onSeeAll: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = DSTypography.title2,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onSeeAll != null) {
            Text(
                stringResource(R.string.see_all),
                style = DSTypography.callout,
                color = DSColor.pickAccent,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onSeeAll).padding(4.dp),
            )
        }
    }
}

/** 전체보기·상세 내비: 뒤로 + 왼쪽 정렬 제목(`title2`). */
@Composable
fun PickNavBar(title: String?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White) }
        if (title != null) Text(title, style = DSTypography.title2, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 켤 때 튀는 시간. 피드 좋아요 버튼과 같다. */
private const val FIRE_POP_MS = 300

/**
 * 🔥 원. 곡 하트와 같은 감각 — 토글, 누르는 동안 0.9, 켜지면 `brand` 채움.
 * 켤 때만 1.35배로 튀고 같은 순간 진동한다. 게스트는 안 켜지므로 아무것도 안 한다.
 * [onClick]이 null이면 표시만(내 픽, 50%).
 */
@Composable
fun PickFireButton(on: Boolean, size: Dp, onClick: (() -> Unit)?, shape: androidx.compose.ui.graphics.Shape = CircleShape) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, label = "fireScale")
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val pop = remember { Animatable(1f) }
    val click = {
        if (!on && Session.state != AuthState.GUEST) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            scope.launch {
                pop.animateTo(1.35f, tween(FIRE_POP_MS / 2, easing = EaseOut))
                pop.animateTo(1f, tween(FIRE_POP_MS / 2, easing = EaseOut))
            }
        }
        onClick?.invoke()
    }
    Box(
        Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale * pop.value
                scaleY = scale * pop.value
                alpha = if (onClick == null) 0.5f else 1f
            }
            .clip(shape)
            .background(if (on) DSColor.brand else DSColor.fillOnDarkSubtle)
            .let { if (onClick != null) it.clickable(interactionSource = source, indication = null) { click() } else it },
        contentAlignment = Alignment.Center,
    ) { Text(PickReaction.PRIMARY, fontSize = if (size > 40.dp) 20.sp else 14.sp) }
}

// MARK: 타일

/** 누름 효과를 커버 모서리에 맞춘다. 아래는 각지게 — 둥글리면 마지막 줄 첫 글자가 깎인다. */
private val TileShape = RoundedCornerShape(topStart = DSRadius.medium, topEnd = DSRadius.medium)

/** 메인 1번: 185 정사각 커버 + 제목. 한 줄 제목도 두 줄 자리를 잡아 줄 높이가 들쭉날쭉하지 않다. */
@Composable
fun PickRailTile(card: Api.PickCard, onOpen: () -> Unit, onMenu: (() -> Unit)?) {
    Column(Modifier.width(185.dp).clip(TileShape).pickPress(onOpen, onMenu)) {
        Cover(card.coverUrl, Modifier.size(185.dp).clip(RoundedCornerShape(DSRadius.medium)))
        Text(
            card.displayTitle(),
            style = DSTypography.body,
            color = Color.White,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** 메인 2번: 썸네일 64 + 제목 1줄(`bodyMedium`) + 정보줄 + 🔥 원 32. 목록엔 🔥 숫자 없음. */
@Composable
fun PickRowTile(card: Api.PickCard, onOpen: () -> Unit, onMenu: (() -> Unit)?, onFire: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().pickPress(onOpen, onMenu).padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Cover(card.coverUrl, Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)), size = 200)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(card.displayTitle(), style = DSTypography.bodyMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            InfoText(card.infoLine())
        }
        if (card.isUser) PickFireButton(on = card.myFire, size = 32.dp, onClick = onFire)
    }
}

/**
 * 1번 전체보기: 1열 큰 카드. 커버는 **가운데 크롭 1.7:1**, 뒤에 같은 커버 blur — 이미지가 늦게 와도 빈 칸이 안 보이게.
 * (minSdk 26이라 31 미만은 blur 없이 어둡게만.)
 */
@Composable
fun PickWideTile(card: Api.PickCard, onOpen: () -> Unit, onMenu: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(TileShape).pickPress(onOpen, onMenu)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.7f).clip(RoundedCornerShape(DSRadius.medium)).background(DSColor.pickElevated)) {
            AsyncImage(
                model = card.coverUrl?.itunesArtworkUrl(200),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(28.dp),
            )
            CoverArt(card.coverUrl?.itunesArtworkUrl(800), Color.Transparent, Modifier.fillMaxSize())
        }
        Text(
            card.displayTitle(),
            style = DSTypography.body,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
        )
        InfoText(card.infoLine())
    }
}

/** 2번·유저 픽 전체보기: 2열 그리드 칸. 정사각 커버 + 제목 1줄 + 정보줄. */
@Composable
fun PickGridTile(card: Api.PickCard, onOpen: () -> Unit, onMenu: (() -> Unit)?) {
    Column(Modifier.clip(TileShape).pickPress(onOpen, onMenu)) {
        Cover(card.coverUrl, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(DSRadius.medium)))
        Text(
            card.displayTitle(),
            style = DSTypography.bodyMedium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
        )
        InfoText(card.infoLine())
    }
}

/** 상세 아래 「다른 픽」: 140 정사각 + 제목 1줄 + 「N곡」. */
@Composable
fun PickMiniTile(card: Api.PickCard, onOpen: () -> Unit) {
    Column(Modifier.width(140.dp).clip(TileShape).clickable(onClick = onOpen)) {
        Cover(card.coverUrl, Modifier.size(140.dp).clip(RoundedCornerShape(DSRadius.medium)), size = 400)
        Text(
            card.displayTitle(),
            style = DSTypography.bodyMedium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
        )
        InfoText(stringResource(R.string.pick_track_count, card.trackCount))
    }
}
