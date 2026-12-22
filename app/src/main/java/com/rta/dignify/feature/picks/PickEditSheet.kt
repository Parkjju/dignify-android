package com.rta.dignify.feature.picks

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.rta.dignify.R
import com.rta.dignify.core.analytics.Analytics
import com.rta.dignify.core.auth.Session
import com.rta.dignify.core.designsystem.DSColor
import com.rta.dignify.core.designsystem.DSToast
import com.rta.dignify.core.model.toFeed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 내 픽 수정. 새 픽 설정 화면을 그대로 쓴다(iOS `PickComposeView(editing:)`). 픽 탭 메뉴와 프로필 「내가 만든 픽」이 연다.
 * 고칠 수 있는 것은 제목·소개·커버·곡 순서다. 곡은 더하거나 빼지 못한다(서버가 400).
 */
@Composable
fun PickEditSheet(pickId: Long, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { PickSettingsState(editing = true) }
    val tracks = remember { mutableStateListOf<Candidate>() }
    var loadFailed by remember { mutableStateOf(false) }
    var retryTick by remember { mutableIntStateOf(0) }
    // 들어올 때의 값(제목·소개·커버). 무엇을 바꿨는지 `pick_edited`에 싣는다.
    var original by remember { mutableStateOf(Triple("", "", state.cover)) }

    LaunchedEffect(retryTick) {
        loadFailed = false
        val detail = try {
            Session.api.pickBoardDetail(PICK_KIND_USER, pickId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (detail == null || detail.tracks.isEmpty()) {
            loadFailed = true
            return@LaunchedEffect
        }
        tracks.addAll(detail.tracks.map { it.toFeed().toCandidate() })
        // 자동 제목으로 올린 픽은 빈칸으로 연다 — 자동 제목은 30자를 넘을 수 있어 입력칸에 넣으면 잘린 채 저장된다.
        state.title = detail.pick.title.orEmpty().takeIf { it != PickTitle.fallback(context, previewPick(tracks)) }.orEmpty()
        state.description = detail.pick.description.orEmpty()
        state.cover = PickCover.existing(detail.pick.coverUrl, tracks)
        original = Triple(state.title, state.description, state.cover)
        Analytics.capture("pick_edit_opened", mapOf("pick_id" to pickId))
    }

    val fallbackTitle = if (tracks.isEmpty()) "" else PickTitle.fallback(context, previewPick(tracks))
    PickSettingsStep(
        state = state,
        selected = tracks,
        titlePlaceholder = fallbackTitle,
        onBack = onDismiss,
        onSubmit = {
            state.isSubmitting = true
            scope.launch {
                try {
                    val saved = state.submit(tracks, fallbackTitle) { Session.api.updatePick(pickId, it) }
                    Analytics.capture(
                        "pick_edited",
                        mapOf(
                            "pick_id" to pickId,
                            "reordered" to state.reordered,
                            "has_desc" to (PickTitle.normalized(state.description) != null),
                            "title_changed" to (state.title != original.first),
                            "desc_changed" to (state.description != original.second),
                            "cover_changed" to (state.cover != original.third),
                            "cover_type" to if (state.cover is PickCover.Album) "album" else "photo",
                        ),
                    )
                    PickEdits.edited(pickId, saved, state.cover.url(tracks))
                    DSToast.show(context.getString(R.string.pick_updated))
                    onDismiss()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 만들기 퍼널(`pick_submit_failed`)에 수정 실패가 섞이지 않게 이름을 가른다.
                    val reason = state.onSubmitFailed(e, context, R.string.pick_save_failed)
                    Analytics.capture("pick_edit_failed", mapOf("pick_id" to pickId, "reason" to reason))
                    state.isSubmitting = false
                }
            }
        },
        placeholder = if (tracks.isNotEmpty()) null else ({
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (loadFailed) TextButton(onClick = { retryTick++ }) {
                    Text(stringResource(R.string.feed_retry), color = DSColor.textSecondary)
                } else CircularProgressIndicator(color = DSColor.brand)
            }
        }),
    )
}
