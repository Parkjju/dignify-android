package com.rta.dignify.feature.picks

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.rta.dignify.R
import com.rta.dignify.core.analytics.Analytics
import com.rta.dignify.core.auth.Session
import com.rta.dignify.core.designsystem.DSColor
import com.rta.dignify.core.network.Api
import io.ktor.http.isSuccess
import kotlinx.coroutines.launch

/**
 * 픽 지면 사이에 공유하는 낙관적 수정(🔥·제목·삭제). 메인 · 전체보기 · 상세가 같은 픽을 따로 들고 있어서,
 * 한 곳에서 🔥를 누르고 뒤로 가도 다른 곳이 옛 값을 보이지 않게 여기서 덮어 그린다.
 * 서버 값과 결국 같아지므로 비우지 않는다(앱 실행 단위).
 */
object PickEdits {
    private val patched = mutableStateMapOf<String, Api.PickCard>()
    private val deleted = mutableStateListOf<String>()

    private val Api.PickCard.editKey get() = "$kind-$id"

    fun apply(card: Api.PickCard): Api.PickCard =
        patched[card.editKey]?.let { card.copy(title = it.title, myFire = it.myFire, fireCount = it.fireCount) } ?: card

    /** 숨김(차단·신고)·삭제를 거르고 수정을 덮는다. */
    fun visible(cards: List<Api.PickCard>): List<Api.PickCard> =
        cards.filterNot { it.isHidden || it.editKey in deleted }.map(::apply)

    private fun put(card: Api.PickCard) { patched[card.editKey] = card }

    /** 🔥 토글. 게스트는 로그인 유도, 내 픽·운영 픽은 무반응. 실패는 조용히 되돌린다. */
    suspend fun toggleFire(card: Api.PickCard, location: String) {
        if (!card.isUser || card.isMine || !Session.requireAccount()) return
        val current = apply(card)
        val on = !current.myFire
        put(current.toggledFire(on))
        Analytics.capture("pick_reacted", mapOf("pick_id" to card.id, "on" to on, "location" to location))
        if (PickMock.active) return
        val ok = runCatching {
            if (on) Session.api.setReaction(card.id, PickReaction.PRIMARY).status.isSuccess()
            else Session.api.deleteReaction(card.id).status.isSuccess()
        }.getOrDefault(false)
        if (!ok) put(current)
    }

    suspend fun rename(card: Api.PickCard, title: String?) {
        val current = apply(card)
        if (current.title == title) return
        put(current.copy(title = title))
        val ok = runCatching { Session.api.updatePickTitle(card.id, title).status.isSuccess() }.getOrDefault(false)
        if (!ok) put(current) else Analytics.capture("pick_renamed", mapOf("cleared" to (title == null)))
    }

    fun delete(card: Api.PickCard) {
        deleted.add(card.editKey)
    }
}

/** `pick_detail_viewed` — 카드 탭 = 상세(1.4.0). `reason`은 메인 1번·1번 전체보기에만 있다. */
fun capturePickDetailViewed(card: Api.PickCard, source: String, position: Int?) {
    Analytics.capture(
        "pick_detail_viewed",
        buildMap {
            put("pick_id", card.id)
            put("kind", card.kind)
            put("source", source)
            position?.let { put("position", it) }
            card.reason?.let { put("reason", it) }
        },
    )
}

/**
 * 카드 길게 누르기 메뉴와 거기서 이어지는 대화상자(제목 수정·삭제·신고·차단). 로직은 1.4.0 전 `···` 메뉴 그대로.
 * 유저 픽만 들어온다(에디터·주간은 길게 누르기가 없다).
 */
@Composable
fun PickMenuHost(target: Api.PickCard?, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var rename by remember { mutableStateOf<Api.PickCard?>(null) }
    var delete by remember { mutableStateOf<Api.PickCard?>(null) }
    var report by remember { mutableStateOf<Api.PickCard?>(null) }
    var block by remember { mutableStateOf<Api.PickCard?>(null) }

    LaunchedEffect(target) {
        target?.let { Analytics.capture("pick_menu_opened", mapOf("pick_id" to it.id, "is_mine" to it.isMine)) }
    }
    target?.let { card ->
        PickMenuSheet(
            isMine = card.isMine,
            onDismiss = onDismiss,
            onDelete = { onDismiss(); delete = card },
            onRename = { onDismiss(); rename = card },
            onReport = { onDismiss(); report = card },
            onBlock = { onDismiss(); block = card },
        )
    }

    rename?.let { card ->
        val shown = PickEdits.apply(card)
        PickRenameDialog(
            current = shown.title,
            placeholder = shown.displayTitle(),
            onDismiss = { rename = null },
            onSubmit = { title ->
                rename = null
                scope.launch { PickEdits.rename(card, title) }
            },
        )
    }

    report?.let { card ->
        ReportSheet(
            onDismiss = { report = null },
            onSubmit = { reason, detail ->
                report = null
                Analytics.capture("pick_reported", mapOf("reason" to reason, "has_detail" to (detail != null)))
                // 신고한 픽은 즉시 숨긴다 — 신고해놓고 계속 보이면 신고가 무의미하다.
                LocalModeration.hidePick(card.id)
                scope.launch { PickMock.skipIfMock { Session.api.reportPick(card.id, reason, detail) } }
            },
        )
    }

    block?.let { card ->
        val nickname = card.nickname.orEmpty()
        AlertDialog(
            onDismissRequest = { block = null },
            title = { Text(stringResource(R.string.block_user, nickname)) },
            text = { Text(stringResource(R.string.block_message)) },
            confirmButton = {
                TextButton(onClick = { LocalModeration.block(nickname); block = null }) {
                    Text(stringResource(R.string.block), color = DSColor.destructive)
                }
            },
            dismissButton = {
                TextButton(onClick = { block = null }) { Text(stringResource(R.string.cancel), color = DSColor.textSecondary) }
            },
            containerColor = DSColor.background,
        )
    }

    delete?.let { card ->
        AlertDialog(
            onDismissRequest = { delete = null },
            title = { Text(stringResource(R.string.pick_delete_title)) },
            confirmButton = {
                TextButton(onClick = {
                    delete = null
                    Analytics.capture("pick_deleted", mapOf("source" to "picks"))
                    PickEdits.delete(card)
                    scope.launch { PickMock.skipIfMock { Session.api.deletePick(card.id) } }
                }) { Text(stringResource(R.string.withdraw_confirm), color = DSColor.destructive) }
            },
            dismissButton = {
                TextButton(onClick = { delete = null }) { Text(stringResource(R.string.cancel), color = DSColor.textSecondary) }
            },
            containerColor = DSColor.background,
        )
    }
}
