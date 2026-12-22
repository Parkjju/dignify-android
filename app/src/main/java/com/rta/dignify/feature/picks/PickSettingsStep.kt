package com.rta.dignify.feature.picks

import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.rta.dignify.core.network.ApiException
import com.rta.dignify.core.network.failWhenOffline
import com.rta.dignify.core.network.isConnectionFailure
import com.rta.dignify.core.network.itunesArtworkUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 한 줄 소개 상한(서버 `PICK_DESCRIPTION_INVALID`와 같다). */
const val PICK_DESCRIPTION_MAX = 100
const val PICK_DESCRIPTION_MAX_NEWLINES = 3

/** 넘치게 붙여넣으면 버리지 않고 자른다. 줄바꿈은 뒤에서부터 지운다(iOS `PickDescription.limited`). */
fun limitedDescription(text: String): String {
    var result = text
    while (result.count { it == '\n' } > PICK_DESCRIPTION_MAX_NEWLINES) result = result.removeRange(result.lastIndexOf('\n').let { it..it })
    return result.takeWhole(PICK_DESCRIPTION_MAX)
}

private val ROW_HEIGHT = 56.dp
private val ROW_GAP = 8.dp

/**
 * 「새 픽 설정」·「픽 수정」(시안 `pick-settings`). 커버 96 · 제목 · 한 줄 소개(선택) · N곡(≡로 순서 변경) · 「올리기」/「저장」.
 * 카드 미리보기·그래버 없음 — 왼쪽 위 뒤로만. 실패해도 시트는 닫지 않는다(입력 그대로, 다시 누르면 재시도).
 * 팝업·토스트는 시트 창 위에 그려야 보여서 이 안에 둔다.
 *
 * @param placeholder 수정할 픽을 받는 동안(또는 실패) 내용 대신 보일 것.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T : PickTrackLike> PickSettingsStep(
    state: PickSettingsState,
    selected: SnapshotStateList<T>,
    titlePlaceholder: String,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
    placeholder: (@Composable () -> Unit)? = null,
) {
    // 차단 팝업이 떠 있는 동안은 시트도 안 닫힌다(딤 탭·끌기·뒤로). 커버 고르기 중 뒤로는 커버 고르기만 닫는다.
    // 수정은 저장 중에도 잠근다 — 시트가 사라지면 요청이 취소돼 저장됐는지 알 수 없다(새 픽은 곡 고르기 시트가 남아 이어 간다).
    val locked = state.blocked || (state.editing && state.isSubmitting)
    val isLocked by rememberUpdatedState(locked)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true) { it != SheetValue.Hidden || !isLocked }
    val focusManager = LocalFocusManager.current
    // 키보드가 팝업을 가리지 않게.
    LaunchedEffect(state.blocked, state.connectionLostOn) {
        if (state.blocked || state.connectionLostOn != null) focusManager.clearFocus()
    }
    ModalBottomSheet(
        onDismissRequest = { if (!locked) onBack() },
        sheetState = sheetState,
        containerColor = DSColor.background,
        dragHandle = null,
        // 뒤로는 아래 BackHandler와 팝업이 받는다. material3 1.3은 Android 13+에서 이 값을 시트가 열릴 때 한 번만 읽어,
        // 상태에 따라 바꾸면 커버 고르기에서 뒤로를 눌러도 시트가 통째로 닫힌다.
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
    ) {
        // 나중에 등록된 쪽이 먼저 받는다 — 팝업보다 앞에 둬야 팝업이 떠 있을 때 팝업부터 닫힌다.
        BackHandler {
            when {
                locked -> Unit
                state.showCoverPicker -> state.showCoverPicker = false
                else -> onBack()
            }
        }
        Box(Modifier.fillMaxHeight(0.94f)) {
            when {
                placeholder != null -> Column(Modifier.fillMaxSize()) {
                    SheetNav(stringResource(R.string.pick_edit), onBack)
                    placeholder()
                }

                state.showCoverPicker -> CoverPicker(
                    tracks = selected,
                    current = state.cover,
                    onBack = { state.showCoverPicker = false },
                    onConfirm = { state.cover = it; state.showCoverPicker = false },
                    onConnectionLost = { state.connectionLostOn = "pick_cover" },
                )

                else -> SettingsContent(state, selected, titlePlaceholder, { if (!locked) onBack() }, onSubmit)
            }
            DSToastHost(Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
            // 검수 차단: 버튼으로만 닫힌다(딤·뒤로 무반응). 「확인」 → 커버 고르기.
            DSPopup(visible = state.blocked, onDismiss = null) {
                NoticeCard(stringResource(R.string.pick_cover_blocked_title), stringResource(R.string.pick_cover_blocked_message)) {
                    state.blocked = false
                    state.showCoverPicker = true
                }
            }
            ConnectionLostPopup(state.connectionLostOn) { state.connectionLostOn = null }
        }
    }
}

/**
 * 「네트워크 연결이 끊어졌어요」. 연결 실패·시간 초과에만 띄운다(서버가 답한 실패는 토스트).
 * @param screen 띄울 화면 이름(`network_error_shown`). null이면 안 뜬다.
 */
@Composable
fun ConnectionLostPopup(screen: String?, onDismiss: () -> Unit) {
    LaunchedEffect(screen) {
        if (screen != null) Analytics.capture("network_error_shown", mapOf("screen" to screen))
    }
    DSPopup(visible = screen != null, onDismiss = onDismiss) {
        NoticeCard(stringResource(R.string.connection_lost_title), stringResource(R.string.connection_lost_message), onDismiss)
    }
}

@Composable
private fun <T : PickTrackLike> SettingsContent(
    state: PickSettingsState,
    selected: SnapshotStateList<T>,
    titlePlaceholder: String,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
) {
    val scroll = rememberScrollState()
    var viewport by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Column(Modifier.fillMaxSize()) {
        SheetNav(stringResource(if (state.editing) R.string.pick_edit else R.string.pick_settings_title), onBack)
        Column(
            Modifier
                .weight(1f)
                .onGloballyPositioned { viewport = it }
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 24.dp),
        ) {
            Label(stringResource(R.string.pick_cover))
            Box(
                Modifier.size(96.dp).clickable {
                    Analytics.capture("pick_cover_picker_opened")
                    state.showCoverPicker = true
                },
            ) {
                CoverArt(
                    url = state.cover.url(selected)?.itunesArtworkUrl(600),
                    background = DSColor.surface,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                    contentDescription = stringResource(R.string.pick_cover_choose),
                )
                // ✎ 배지 → 커버 고르기
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.92f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Edit, null, tint = DSColor.textPrimary, modifier = Modifier.size(14.dp)) }
            }

            Label(stringResource(R.string.pick_title_label), Modifier.padding(top = 24.dp))
            OutlineField(
                value = state.title,
                onValueChange = { state.title = PickTitle.limited(it) },
                placeholder = titlePlaceholder,
                singleLine = true,
            )

            Label(stringResource(R.string.pick_description_label), Modifier.padding(top = 24.dp))
            OutlineField(
                value = state.description,
                onValueChange = { state.description = limitedDescription(it) },
                placeholder = stringResource(R.string.pick_description_placeholder),
                singleLine = false,
            )

            Label(stringResource(R.string.pick_track_count, selected.size), Modifier.padding(top = 24.dp))
            ReorderableTracks(selected, scroll, { viewport }) { state.reordered = true }
        }
        HorizontalDivider(color = DSColor.borderLight)
        Box(
            Modifier
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(DSRadius.medium))
                .background(DSColor.brand)
                .clickable(enabled = !state.isSubmitting, onClick = onSubmit),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(
                    when {
                        state.editing -> if (state.isSubmitting) R.string.pick_saving else R.string.save
                        else -> if (state.isSubmitting) R.string.pick_posting else R.string.pick_post
                    },
                ),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
    }
}

/**
 * ≡ 손잡이를 끌거나 행을 길게 눌러 끌어 순서를 바꾼다. 행 높이가 고정이라 반 칸 넘게 끌면 이웃과 자리를 바꾼다.
 * 끄는 행이 화면 끝에 닿으면 저절로 스크롤된다. 30곡 상한이라 지연 목록 없이 Column으로 충분하다.
 */
@Composable
private fun <T : PickTrackLike> ReorderableTracks(
    selected: SnapshotStateList<T>,
    scroll: ScrollState,
    viewport: () -> LayoutCoordinates?,
    onReordered: () -> Unit,
) {
    val density = LocalDensity.current
    val step = with(density) { (ROW_HEIGHT + ROW_GAP).toPx() }
    val scrollSpeed = with(density) { 10.dp.toPx() }
    val haptic = LocalHapticFeedback.current
    var draggingId by remember { mutableStateOf<Int?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    var draggedRow by remember { mutableStateOf<LayoutCoordinates?>(null) }

    fun start(id: Int) { draggingId = id; offset = 0f }
    fun stop() { draggingId = null; offset = 0f; draggedRow = null }
    fun move(id: Int, dy: Float) {
        offset += dy
        val index = selected.indexOfFirst { it.trackId == id }
        val target = when {
            offset > step / 2 && index < selected.lastIndex -> index + 1
            offset < -step / 2 && index > 0 -> index - 1
            else -> return
        }
        selected.add(target, selected.removeAt(index))
        offset -= if (target > index) step else -step
        onReordered()
    }

    LaunchedEffect(draggingId) {
        val id = draggingId ?: return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val port = viewport()?.takeIf { it.isAttached } ?: continue
            val row = draggedRow?.takeIf { it.isAttached } ?: continue
            val box = port.localBoundingBoxOf(row, clipBounds = false)
            val index = selected.indexOfFirst { it.trackId == id }
            val delta = when {
                box.bottom > port.size.height -> scrollSpeed
                box.top < 0f && index > 0 -> -scrollSpeed
                else -> continue
            }
            // 목록이 움직인 만큼 행을 되돌려야 손가락 밑에 남는다.
            move(id, scroll.scrollBy(delta))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(ROW_GAP)) {
        // key가 있어야 자리를 바꾼 뒤에도 끌던 행(pointerInput)이 같은 곡에 붙어 있다.
        selected.forEach { track -> key(track.trackId) {
            val dragging = draggingId == track.trackId
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(ROW_HEIGHT)
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer { translationY = if (dragging) offset else 0f }
                    .onGloballyPositioned { if (draggingId == track.trackId) draggedRow = it }
                    .background(DSColor.background),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .pointerInput(track.trackId) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    start(track.trackId)
                                },
                                onDragEnd = ::stop,
                                onDragCancel = ::stop,
                            ) { change, amount -> change.consume(); move(track.trackId, amount.y) }
                        },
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
                }
                Box(
                    Modifier
                        .size(44.dp)
                        .pointerInput(track.trackId) {
                            detectDragGestures(
                                onDragStart = { start(track.trackId) },
                                onDragEnd = ::stop,
                                onDragCancel = ::stop,
                            ) { change, amount -> change.consume(); move(track.trackId, amount.y) }
                        },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.DragHandle, null, tint = DSColor.textTertiary) }
            }
        } }
    }
}

/**
 * 커버 고르기(시안 `pick-cover`). 큰 미리보기 240 · 「고른 곡의 앨범 커버」(고른 곡 전부) · 「내 사진」(맨 앞은 늘 + 칸).
 * 지금 커버인 칸에 brand 2 테두리(들어올 때부터). 칸을 누르면 미리보기가 바뀌고, 확인 = 적용, 뒤로 = 안 바뀜.
 */
@Composable
private fun CoverPicker(
    tracks: List<PickTrackLike>,
    current: PickCover,
    onBack: () -> Unit,
    onConfirm: (PickCover) -> Unit,
    onConnectionLost: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf(current) }
    var photos by remember { mutableStateOf<List<Api.CoverPhoto>>(emptyList()) }
    var uploading by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { Session.api.coverPhotos() }.onSuccess { photos = it }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        uploading = true
        scope.launch {
            // 사진 읽기 실패도 IOException일 수 있어 업로드와 따로 잡는다 — 섞으면 연결이 끊긴 것으로 보인다.
            val jpeg = runCatching { withContext(Dispatchers.Default) { squareCoverJpeg(context, uri) } }.getOrNull()
            val result = runCatching {
                failWhenOffline(context) { Session.api.uploadCoverPhoto(checkNotNull(jpeg)) }
            }
            ensureActive()
            result.onSuccess { photo ->
                Analytics.capture("pick_cover_photo_uploaded", mapOf("ok" to true))
                photos = listOf(photo) + photos.filterNot { it.id == photo.id }
                pending = PickCover.Photo(photo)
            }.onFailure { error ->
                val reason = when {
                    jpeg == null -> "read"
                    error is ApiException -> error.code ?: "server"
                    else -> "network"
                }
                Analytics.capture("pick_cover_photo_uploaded", mapOf("ok" to false, "reason" to reason))
                if (error.isConnectionFailure) onConnectionLost()
                else DSToast.show(context.getString(R.string.pick_cover_upload_failed))
            }
            uploading = false
        }
    }
    val pickPhoto = { if (!uploading) picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    Column(Modifier.fillMaxSize()) {
        SheetNav(stringResource(R.string.pick_cover_choose), onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 24.dp)) {
            CoverArt(
                url = pending.url(tracks)?.itunesArtworkUrl(600),
                background = DSColor.surface,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(240.dp)
                    .clip(RoundedCornerShape(DSRadius.large)),
            )

            Label(stringResource(R.string.pick_cover_album), Modifier.padding(horizontal = 20.dp).padding(top = 28.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(tracks, key = { it.trackId }) { track ->
                    Column(
                        Modifier.width(72.dp).clickable { pending = PickCover.Album(track.trackId) },
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        CoverCell(
                            track.artworkUrl.itunesArtworkUrl(200),
                            selected = pending.albumTrack(tracks)?.trackId == track.trackId,
                        )
                        Text(
                            track.trackName,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = DSColor.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Text(track.artistName, fontSize = 11.sp, color = DSColor.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        modifier = Modifier.padding(bottom = 8.dp).clickable(onClick = pickPhoto),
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
                    Box(Modifier.clickable { pending = PickCover.Photo(photo) }) {
                        CoverCell(photo.url, selected = pending.isPhoto(photo))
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
                stringResource(if (pending is PickCover.Album) R.string.pick_cover_set_album else R.string.pick_cover_set_photo),
                style = DSTypography.body,
                color = DSColor.textSecondary,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .padding(start = 12.dp)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(DSRadius.medium))
                    .background(DSColor.brand)
                    .clickable { onConfirm(pending) }
                    .padding(horizontal = 28.dp),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.ok), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
        }
    }
}

private fun PickCover.isPhoto(photo: Api.CoverPhoto): Boolean = when (this) {
    is PickCover.Album -> false
    is PickCover.Photo -> this.photo.id == photo.id
    is PickCover.Current -> url == photo.url
}

@Composable
private fun CoverCell(url: String, selected: Boolean) {
    val shape = RoundedCornerShape(DSRadius.medium)
    CoverArt(
        url = url,
        background = DSColor.surface,
        modifier = Modifier
            .size(72.dp)
            .clip(shape)
            .let { if (selected) it.border(BorderStroke(2.dp, DSColor.brand), shape) else it },
    )
}

/** 알림 카드 — 광고성 동의 팝업과 같은 모양(폭 화면−40·안쪽 20·사이 14·반경 24), 「확인」 한 칸. */
@Composable
private fun NoticeCard(title: String, message: String, onConfirm: () -> Unit) {
    Column(
        Modifier
            .safeDrawingPadding()
            .padding(20.dp)
            .fillMaxWidth()
            .background(DSColor.background, RoundedCornerShape(DSRadius.large))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = DSColor.textPrimary, textAlign = TextAlign.Center)
        Text(
            message,
            fontSize = 14.sp,
            lineHeight = (14 * 1.66f).sp,
            color = DSColor.textSecondary,
            textAlign = TextAlign.Center,
        )
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(DSRadius.medium)).background(DSColor.brand).clickable(onClick = onConfirm),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.ok), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
    }
}

/** 흰 바탕 + 1 `border`, 높이 48(여러 줄이면 글을 따라 늘어남), 포커스 중 brand 1.5. 플레이스홀더만 연하게. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OutlineField(value: String, onValueChange: (String) -> Unit, placeholder: String, singleLine: Boolean) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    // 줄이 늘면 칸 전체를 다시 보이게 한다 — 텍스트 필드가 스스로 따라가지 않아 새 줄이 버튼에 가린다.
    val requester = remember { BringIntoViewRequester() }
    var lines by remember { mutableIntStateOf(1) }
    LaunchedEffect(lines) { if (focused) requester.bringIntoView() }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        interactionSource = source,
        textStyle = TextStyle(fontSize = 15.sp, color = DSColor.textPrimary),
        cursorBrush = SolidColor(DSColor.brand),
        onTextLayout = { lines = it.lineCount },
        modifier = Modifier.fillMaxWidth().bringIntoViewRequester(requester),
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
        Text(title, style = DSTypography.title2, color = DSColor.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = DSColor.textSecondary, modifier = modifier.padding(bottom = 8.dp))
}
