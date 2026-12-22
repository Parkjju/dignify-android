package com.rta.dignify.feature.picks

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.rta.dignify.R
import com.rta.dignify.core.analytics.Analytics
import com.rta.dignify.core.auth.Session
import com.rta.dignify.core.designsystem.DSColor
import com.rta.dignify.core.designsystem.DSPopup
import com.rta.dignify.core.designsystem.DSRadius
import com.rta.dignify.core.designsystem.DSToast
import com.rta.dignify.core.designsystem.DSToastHost
import com.rta.dignify.core.designsystem.DSTypography
import com.rta.dignify.core.network.Api
import com.rta.dignify.core.network.itunesArtworkUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 한 줄 소개 상한(서버 `PICK_DESCRIPTION_INVALID`와 같다). */
const val PICK_DESCRIPTION_MAX = 100
const val PICK_DESCRIPTION_MAX_NEWLINES = 3

/** 커버. 앨범 = 늘 첫 곡 앨범(서버가 저장 안 함, 곡 순서를 따라간다). 사진만 「내 사진」 id로 올린다. */
sealed interface PickCover {
    data object Album : PickCover
    data class Photo(val photo: Api.CoverPhoto) : PickCover
}

/** 곡 한 줄의 최소 정보. 작성 시트의 후보와 같은 값. */
interface PickTrackLike {
    val trackId: Int
    val trackName: String
    val artistName: String
    val artworkUrl: String
}

private val ROW_HEIGHT = 56.dp
private val ROW_GAP = 8.dp

/**
 * 「새 픽 설정」(제목 단계 대체, 시안 `pick-settings`). 커버 96 · 제목 · 한 줄 소개(선택) · N곡(≡로 순서 변경) · 「올리기」.
 * 카드 미리보기·그래버 없음 — 왼쪽 위 뒤로만. 실패해도 시트는 닫지 않는다(입력 그대로, 「올리기」로 재시도).
 * 검수 차단 팝업·토스트는 시트 창 위에 그려야 보여서 이 안에 둔다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T : PickTrackLike> PickSettingsStep(
    selected: SnapshotStateList<T>,
    title: String,
    onTitleChange: (String) -> Unit,
    titlePlaceholder: String,
    description: String,
    onDescriptionChange: (String) -> Unit,
    cover: PickCover,
    onCoverChange: (PickCover) -> Unit,
    onReordered: () -> Unit,
    isSubmitting: Boolean,
    blocked: Boolean,
    onBlockedConfirm: () -> Unit,
    showCoverPicker: Boolean,
    onShowCoverPicker: (Boolean) -> Unit,
    onBack: () -> Unit,
    onPost: () -> Unit,
) {
    // 차단 팝업이 떠 있는 동안은 시트도 안 닫힌다(딤 탭·끌기·뒤로). 커버 고르기 중 뒤로는 커버 고르기만 닫는다.
    val locked by rememberUpdatedState(blocked)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true) { it != SheetValue.Hidden || !locked }
    ModalBottomSheet(
        onDismissRequest = { if (!blocked) onBack() },
        sheetState = sheetState,
        containerColor = DSColor.background,
        dragHandle = null,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !blocked && !showCoverPicker),
    ) {
        Box(Modifier.fillMaxHeight(0.94f)) {
            if (showCoverPicker) {
                CoverPicker(
                    first = selected.firstOrNull(),
                    current = cover,
                    onBack = { onShowCoverPicker(false) },
                    onConfirm = { onCoverChange(it); onShowCoverPicker(false) },
                )
            } else {
                SettingsContent(
                    selected, title, onTitleChange, titlePlaceholder, description, onDescriptionChange,
                    cover, onReordered, isSubmitting, onOpenCover = {
                        Analytics.capture("pick_cover_picker_opened")
                        onShowCoverPicker(true)
                    }, onBack, onPost,
                )
            }
            DSToastHost(Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
            // 검수 차단: 버튼으로만 닫힌다(딤·뒤로 무반응). 「확인」 → 커버 고르기.
            DSPopup(visible = blocked, onDismiss = null) { BlockedCard(onBlockedConfirm) }
        }
    }
}

@Composable
private fun <T : PickTrackLike> SettingsContent(
    selected: SnapshotStateList<T>,
    title: String,
    onTitleChange: (String) -> Unit,
    titlePlaceholder: String,
    description: String,
    onDescriptionChange: (String) -> Unit,
    cover: PickCover,
    onReordered: () -> Unit,
    isSubmitting: Boolean,
    onOpenCover: () -> Unit,
    onBack: () -> Unit,
    onPost: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        SheetNav(stringResource(R.string.pick_settings_title), onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 24.dp),
        ) {
            Label(stringResource(R.string.pick_cover))
            Box(Modifier.size(96.dp).clickable(onClick = onOpenCover)) {
                AsyncImage(
                    model = coverUrl(cover, selected.firstOrNull()),
                    contentDescription = stringResource(R.string.pick_cover_choose),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(DSRadius.medium)).background(DSColor.surface),
                )
                // ✎ 배지 → 커버 고르기
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(DSColor.brand),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Edit, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
            }

            Label(stringResource(R.string.pick_title_label), Modifier.padding(top = 24.dp))
            OutlineField(
                value = title,
                onValueChange = { if (it.length <= PickTitle.MAX_LENGTH && '\n' !in it) onTitleChange(it) },
                placeholder = titlePlaceholder,
                singleLine = true,
            )

            Label(stringResource(R.string.pick_description_label), Modifier.padding(top = 24.dp))
            OutlineField(
                value = description,
                onValueChange = {
                    if (it.length <= PICK_DESCRIPTION_MAX && it.count { c -> c == '\n' } <= PICK_DESCRIPTION_MAX_NEWLINES) {
                        onDescriptionChange(it)
                    }
                },
                placeholder = stringResource(R.string.pick_description_placeholder),
                singleLine = false,
            )

            Label(stringResource(R.string.pick_track_count, selected.size), Modifier.padding(top = 24.dp))
            ReorderableTracks(selected, onReordered)
        }
        HorizontalDivider(color = DSColor.borderLight)
        Box(
            Modifier
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(DSRadius.medium))
                .background(DSColor.brand)
                .clickable(enabled = !isSubmitting, onClick = onPost),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(if (isSubmitting) R.string.pick_posting else R.string.pick_post),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
    }
}

/**
 * ≡ 손잡이를 끌어 순서를 바꾼다. 행 높이가 고정이라 반 칸 넘게 끌면 이웃과 자리를 바꾼다.
 * 30곡 상한이라 지연 목록 없이 Column으로 충분하다.
 */
@Composable
private fun <T : PickTrackLike> ReorderableTracks(selected: SnapshotStateList<T>, onReordered: () -> Unit) {
    val step = with(LocalDensity.current) { (ROW_HEIGHT + ROW_GAP).toPx() }
    var draggingId by remember { mutableStateOf<Int?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    Column(verticalArrangement = Arrangement.spacedBy(ROW_GAP)) {
        // key가 있어야 자리를 바꾼 뒤에도 끌던 손잡이(pointerInput)가 같은 곡에 붙어 있다.
        selected.forEach { track -> key(track.trackId) {
            val dragging = draggingId == track.trackId
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(ROW_HEIGHT)
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer { translationY = if (dragging) offset else 0f }
                    .background(DSColor.background),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AsyncImage(
                    model = track.artworkUrl.itunesArtworkUrl(200),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(DSColor.surface),
                )
                Column(Modifier.weight(1f)) {
                    Text(track.trackName, style = DSTypography.bodyMedium, color = DSColor.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artistName, fontSize = 13.sp, color = DSColor.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    Modifier
                        .size(44.dp)
                        .pointerInput(track.trackId) {
                            detectDragGestures(
                                onDragStart = { draggingId = track.trackId; offset = 0f },
                                onDragEnd = { draggingId = null; offset = 0f },
                                onDragCancel = { draggingId = null; offset = 0f },
                            ) { change, amount ->
                                change.consume()
                                offset += amount.y
                                val index = selected.indexOfFirst { it.trackId == track.trackId }
                                val target = when {
                                    offset > step / 2 && index < selected.lastIndex -> index + 1
                                    offset < -step / 2 && index > 0 -> index - 1
                                    else -> return@detectDragGestures
                                }
                                selected.add(target, selected.removeAt(index))
                                offset -= if (target > index) step else -step
                                onReordered()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.DragHandle, null, tint = DSColor.textTertiary) }
            }
        } }
    }
}

/**
 * 커버 고르기(시안 `pick-cover`). 큰 미리보기 240 · 「고른 곡의 앨범 커버」(첫 곡) · 「내 사진」(맨 앞은 늘 + 칸).
 * 칸을 누르면 미리보기가 바뀌고 brand 2 테두리(들어올 땐 테두리 없음). 확인 = 적용, 뒤로 = 안 바뀜.
 */
@Composable
private fun CoverPicker(
    first: PickTrackLike?,
    current: PickCover,
    onBack: () -> Unit,
    onConfirm: (PickCover) -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf(current) }
    var touched by remember { mutableStateOf(false) }
    var photos by remember { mutableStateOf<List<Api.CoverPhoto>>(emptyList()) }
    var uploading by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { Session.api.coverPhotos() }.onSuccess { photos = it }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        uploading = true
        scope.launch {
            val result = runCatching {
                val jpeg = withContext(Dispatchers.Default) { squareCoverJpeg(context, uri) }
                Session.api.uploadCoverPhoto(jpeg)
            }
            Analytics.capture("pick_cover_photo_uploaded", mapOf("ok" to result.isSuccess))
            result.onSuccess { photo ->
                photos = listOf(photo) + photos
                pending = PickCover.Photo(photo)
                touched = true
            }.onFailure { DSToast.show(context.getString(R.string.pick_cover_upload_failed)) }
            uploading = false
        }
    }
    val pickPhoto = { if (!uploading) picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    Column(Modifier.fillMaxSize()) {
        SheetNav(stringResource(R.string.pick_cover_choose), onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 24.dp)) {
            AsyncImage(
                model = coverUrl(pending, first),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(240.dp)
                    .clip(RoundedCornerShape(DSRadius.large))
                    .background(DSColor.surface),
            )

            Label(stringResource(R.string.pick_cover_album), Modifier.padding(horizontal = 20.dp).padding(top = 28.dp))
            if (first != null) {
                Row(
                    Modifier.padding(horizontal = 20.dp).fillMaxWidth().clickable { pending = PickCover.Album; touched = true },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    CoverCell(first.artworkUrl.itunesArtworkUrl(200), selected = touched && pending == PickCover.Album)
                    Column(Modifier.weight(1f)) {
                        Text(first.trackName, style = DSTypography.bodyMedium, color = DSColor.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(first.artistName, fontSize = 13.sp, color = DSColor.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Row(
                Modifier.padding(horizontal = 20.dp).padding(top = 28.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Label(stringResource(R.string.pick_cover_photos), Modifier.weight(1f))
                if (photos.isNotEmpty()) {
                    Text(
                        stringResource(R.string.pick_cover_add),
                        style = DSTypography.callout,
                        color = DSColor.brand,
                        modifier = Modifier.padding(bottom = 10.dp).clickable(onClick = pickPhoto),
                    )
                }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // 맨 앞 + 칸은 사진이 있어도 늘 남긴다(시안).
                item {
                    Box(
                        Modifier.size(72.dp).clip(RoundedCornerShape(DSRadius.medium)).background(DSColor.surface).clickable(onClick = pickPhoto),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (uploading) CircularProgressIndicator(color = DSColor.brand, modifier = Modifier.size(24.dp))
                        else Icon(Icons.Filled.Add, stringResource(R.string.pick_cover_add), tint = DSColor.textSecondary)
                    }
                }
                items(photos, key = { it.id }) { photo ->
                    Box(Modifier.clickable { pending = PickCover.Photo(photo); touched = true }) {
                        CoverCell(photo.url, selected = touched && (pending as? PickCover.Photo)?.photo?.id == photo.id)
                    }
                }
            }
        }
        HorizontalDivider(color = DSColor.borderLight)
        Row(
            Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(if (pending is PickCover.Photo) R.string.pick_cover_set_photo else R.string.pick_cover_set_album),
                style = DSTypography.body,
                color = DSColor.textSecondary,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(DSRadius.medium))
                    .background(DSColor.brand)
                    .clickable { onConfirm(pending) }
                    .padding(horizontal = 28.dp),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.ok), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
        }
    }
}

@Composable
private fun CoverCell(url: String, selected: Boolean) {
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(72.dp)
            .clip(RoundedCornerShape(DSRadius.medium))
            .background(DSColor.surface)
            .let { if (selected) it.border(BorderStroke(2.dp, DSColor.brand), RoundedCornerShape(DSRadius.medium)) else it },
    )
}

/** 검수 차단 카드 — 광고성 동의 팝업과 같은 모양(폭 화면−40·안쪽 20·사이 14·반경 24), 버튼 한 칸. */
@Composable
private fun BlockedCard(onConfirm: () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .background(DSColor.background, RoundedCornerShape(DSRadius.large))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            stringResource(R.string.pick_cover_blocked_title),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = DSColor.textPrimary,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.pick_cover_blocked_message),
            fontSize = 14.sp,
            lineHeight = (14 * 1.66f).sp,
            color = DSColor.textSecondary,
            textAlign = TextAlign.Center,
        )
        Box(
            Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(DSRadius.medium)).background(DSColor.brand).clickable(onClick = onConfirm),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.ok), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
    }
}

/** 흰 바탕 + 1 `border`, 높이 48(여러 줄이면 글을 따라 늘어남), 포커스 중 brand 1.5. 플레이스홀더만 연하게. */
@Composable
private fun OutlineField(value: String, onValueChange: (String) -> Unit, placeholder: String, singleLine: Boolean) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        interactionSource = source,
        textStyle = TextStyle(fontSize = 15.sp, color = DSColor.textPrimary),
        cursorBrush = SolidColor(DSColor.brand),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .background(DSColor.background, RoundedCornerShape(DSRadius.medium))
                    .border(
                        if (focused) 1.5.dp else 1.dp,
                        if (focused) DSColor.brand else DSColor.border,
                        RoundedCornerShape(DSRadius.medium),
                    )
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(placeholder, fontSize = 15.sp, color = DSColor.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                inner()
            }
        },
    )
}

@Composable
private fun SheetNav(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = DSColor.textPrimary) }
        Text(title, style = DSTypography.title2, color = DSColor.textPrimary)
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = DSColor.textSecondary, modifier = modifier.padding(bottom = 10.dp))
}

private fun coverUrl(cover: PickCover, first: PickTrackLike?): String? = when (cover) {
    is PickCover.Photo -> cover.photo.url
    PickCover.Album -> first?.artworkUrl?.itunesArtworkUrl(600)
}
