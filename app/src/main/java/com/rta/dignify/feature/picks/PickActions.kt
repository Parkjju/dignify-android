package com.rta.dignify.feature.picks

import android.content.Context
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.rta.dignify.R
import com.rta.dignify.core.analytics.Analytics
import com.rta.dignify.core.auth.Session
import com.rta.dignify.core.designsystem.DSColor
import com.rta.dignify.core.designsystem.DSToast
import com.rta.dignify.core.network.Api
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 픽 지면 사이에 공유하는 수정(🔥·제목·커버·삭제). 메인 · 전체보기 · 상세가 같은 픽을 따로 들고 있어서,
 * 한 곳에서 🔥를 누르고 뒤로 가도 다른 곳이 옛 값을 보이지 않게 여기서 덮어 그린다.
 * 서버 값과 결국 같아지므로 비우지 않는다(앱 실행 단위).
 */
object PickEdits {
    private class Text(val title: String?, val coverUrl: String?)

    private val fires = mutableStateMapOf<String, Api.PickCard>()
    private val texts = mutableStateMapOf<Long, Text>()
    private val deleted = mutableStateListOf<String>()

    /** 픽 수정이 저장되면 오른다. 소개·곡 순서까지 보여 주는 메인·상세·프로필은 이걸 보고 다시 받는다. */
    var editTick by mutableIntStateOf(0)
        private set

    private val Api.PickCard.editKey get() = "$kind-$id"

    fun apply(card: Api.PickCard): Api.PickCard {
        val fired = fires[card.editKey]?.let { card.copy(myFire = it.myFire, fireCount = it.fireCount) } ?: card
        val text = texts[card.id]?.takeIf { card.isUser } ?: return fired
        return fired.copy(title = text.title, coverUrl = text.coverUrl ?: card.coverUrl)
    }

    /** 서버가 수정을 받은 뒤에만 부른다. */
    fun edited(pickId: Long, title: String?, coverUrl: String?) {
        texts[pickId] = Text(title, coverUrl)
        editTick++
    }

    /** 숨김(차단·신고)·삭제를 거르고 수정을 덮는다. */
    fun visible(cards: List<Api.PickCard>): List<Api.PickCard> =
        cards.filterNot { it.isHidden || it.editKey in deleted }.map(::apply)

    private fun put(card: Api.PickCard) { fires[card.editKey] = card }

    /** 🔥 토글. 게스트는 로그인 유도, 내 픽·운영 픽은 무반응. 실패는 조용히 되돌린다. */
    suspend fun toggleFire(card: Api.PickCard, location: String) {
        if (!card.isUser || card.isMine || !Session.requireAccount("pick_reaction")) return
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

    /** 서버가 삭제를 받은 뒤에만 부른다. */
    fun delete(pickId: Long) {
        deleted.add("$PICK_KIND_USER-$pickId")
    }

    fun isDeleted(pickId: Long) = "$PICK_KIND_USER-$pickId" in deleted

}

/** `pick_detail_viewed` — 카드 탭 = 상세(1.4.0). `reason`은 메인 1번·1번 전체보기에만 있다. */
fun capturePickDetailViewed(kind: String, id: Long, source: String, position: Int? = null, reason: String? = null) {
    Analytics.capture(
        "pick_detail_viewed",
        buildMap {
            put("pick_id", id)
            put("kind", kind)
            put("source", source)
            position?.let { put("position", it) }
            reason?.let { put("reason", it) }
        },
    )
}

/**
 * 카드 길게 누르기 메뉴와 거기서 이어지는 화면(픽 수정·삭제·신고·차단).
 * 유저 픽만 들어온다(에디터·주간은 길게 누르기가 없다).
 */
@Composable
fun PickMenuHost(target: Api.PickCard?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var edit by remember { mutableStateOf<Api.PickCard?>(null) }
    var report by remember { mutableStateOf<Api.PickCard?>(null) }
    var block by remember { mutableStateOf<Api.PickCard?>(null) }
    // 닉네임 신고가 접수된 유저. 이어서 차단을 묻는다. 그 사이 화면을 떠났으면 안 묻는다.
    var askBlock by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(target) {
        target?.let { Analytics.capture("pick_menu_opened", mapOf("pick_id" to it.id, "is_mine" to it.isMine)) }
    }
    target?.let { card ->
        PickMenuSheet(
            isMine = card.isMine,
            nickname = card.nickname.orEmpty(),
            onDismiss = onDismiss,
            onDelete = {
                onDismiss()
                Analytics.capture("pick_deleted", mapOf("source" to "picks"))
                // 앱 스코프 — 결과가 오기 전에 화면을 떠나도 목록에서 빠져야 한다.
                Session.appScope.launch { deletePick(context, card.id) }
            },
            onEdit = { onDismiss(); edit = card },
            onReport = { onDismiss(); report = card },
            onBlock = { onDismiss(); block = card },
        )
    }

    edit?.let { card -> PickEditSheet(card.id) { edit = null } }

    report?.let { card ->
        ReportSheet(
            onDismiss = { report = null },
            onSubmit = { reason, detail ->
                report = null
                // 앱 스코프 — 결과가 오기 전에 화면을 떠나도 숨김과 토스트까지 끝나야 한다.
                Session.appScope.launch {
                    if (sendReport(context, card.id, reason, detail) && reason == "NICKNAME") askBlock = card.nickname
                }
            },
        )
    }

    val nickname = block?.nickname ?: askBlock
    if (nickname != null) {
        val close = { block = null; askBlock = null }
        AlertDialog(
            onDismissRequest = close,
            title = {
                Text(stringResource(if (block != null) R.string.block_user else R.string.block_after_report_title, nickname))
            },
            text = {
                Text(stringResource(if (block != null) R.string.block_message else R.string.block_after_report_message))
            },
            confirmButton = {
                TextButton(onClick = { LocalModeration.block(nickname); close() }) {
                    Text(stringResource(R.string.block), color = DSColor.destructive)
                }
            },
            dismissButton = {
                TextButton(onClick = close) { Text(stringResource(R.string.cancel), color = DSColor.textSecondary) }
            },
            containerColor = DSColor.background,
        )
    }
}

private suspend fun deletePick(context: Context, pickId: Long) {
    if (!PickMock.active) runCatching { Session.api.deletePick(pickId) }.onFailure {
        DSToast.show(context.getString(R.string.pick_delete_failed))
        return
    }
    PickEdits.delete(pickId)
}

/** 접수됐으면 true. 접수된 뒤에만 숨기고 센다 — 실패하면 픽이 그대로 보여야 다시 신고할 수 있다. */
private suspend fun sendReport(context: Context, pickId: Long, reason: String, detail: String?): Boolean {
    try {
        if (!PickMock.active) Session.api.reportPick(pickId, reason, detail)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        DSToast.show(context.getString(R.string.report_failed))
        return false
    }
    Analytics.capture("pick_reported", mapOf("reason" to reason, "has_detail" to (detail != null)))
    LocalModeration.hidePick(pickId)
    DSToast.show(context.getString(R.string.report_sent), context.getString(R.string.report_sent_message))
    return true
}
