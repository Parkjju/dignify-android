package com.rta.dignify.feature.picks

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rta.dignify.core.designsystem.DSToast
import com.rta.dignify.core.network.Api
import com.rta.dignify.core.network.ApiException
import com.rta.dignify.core.network.PickDraft
import com.rta.dignify.core.network.isConnectionFailure

/** 곡 한 줄의 최소 정보. 작성 시트의 후보와 같은 값. */
interface PickTrackLike {
    val trackId: Int
    val trackName: String
    val artistName: String
    val artworkUrl: String
}

/** 픽의 커버. iOS `ComposeCover`와 같다. */
sealed interface PickCover {
    /** 고른 곡의 앨범. [trackId]가 null이면 지금 첫 곡을 따라가고, 직접 고르면 순서를 바꿔도 그 곡에 남는다. */
    data class Album(val trackId: Int? = null) : PickCover

    /** 「내 사진」 한 장(id로 보낸다). */
    data class Photo(val photo: Api.CoverPhoto) : PickCover

    /** 수정할 때만: 이미 걸려 있는 사진. 서버가 사진 id를 안 내려 줘서 「그대로」라고만 보낸다. */
    data class Current(val url: String) : PickCover

    /** 커버가 되는 곡. 고른 곡이 픽에서 빠졌으면 첫 곡. 사진이면 null. */
    fun albumTrack(tracks: List<PickTrackLike>): PickTrackLike? =
        if (this is Album) tracks.firstOrNull { it.trackId == trackId } ?: tracks.firstOrNull() else null

    fun url(tracks: List<PickTrackLike>): String? = when (this) {
        is Album -> albumTrack(tracks)?.artworkUrl
        is Photo -> photo.url
        is Current -> url
    }

    /** 서버에 보낼 곡 id. 첫 곡을 따라가는 중이거나 고른 곡이 빠졌으면 null. */
    fun trackId(tracks: List<PickTrackLike>): Int? =
        (this as? Album)?.trackId?.takeIf { id -> tracks.any { it.trackId == id } }

    companion object {
        /** 수정 화면에 들어올 때의 커버. 곡의 앨범이면 그 곡, 아니면 올려 둔 사진이다. */
        fun existing(url: String?, tracks: List<PickTrackLike>): PickCover {
            if (url == null) return Album()
            val index = tracks.indexOfFirst { it.artworkUrl == url }
            return if (index < 0) Current(url) else Album(tracks[index].trackId.takeIf { index > 0 })
        }
    }
}

/** 새 픽 설정 화면의 입력과 상태. 새 픽([PickComposeSheet])과 픽 수정([PickEditSheet])이 같이 쓴다. */
@Stable
class PickSettingsState(val editing: Boolean) {
    var title by mutableStateOf("")
    var description by mutableStateOf("")
    var cover by mutableStateOf<PickCover>(PickCover.Album())
    /** ≡로 순서를 바꿨나(PostHog `reordered`). */
    var reordered by mutableStateOf(false)
    var isSubmitting by mutableStateOf(false)
    var showCoverPicker by mutableStateOf(false)
    /** 서버가 커버 사진을 검수로 막았다(422 `PICK_COVER_BLOCKED`). */
    var blocked by mutableStateOf(false)
    /** 연결이 끊겨 팝업을 띄운 화면(`network_error_shown`의 `screen`). null이면 안 뜬다. */
    var connectionLostOn by mutableStateOf<String?>(null)

    fun draft(title: String?, tracks: List<PickTrackLike>) = PickDraft(
        title = title,
        trackIds = tracks.map { it.trackId },
        description = PickTitle.normalized(description),
        coverPhotoId = (cover as? PickCover.Photo)?.photo?.id,
        coverTrackId = cover.trackId(tracks),
        keepCover = cover is PickCover.Current,
    )

    /**
     * 비운 제목은 [fallback](플레이스홀더로 보이던 자동 제목)을 저장한다 — 카드엔 폴백을 조립할 재료가 없다.
     *
     * 자동 제목(곡명·가수명)이 금칙어에 걸리면 유저가 고칠 제목이 없으니 제목 없이 한 번 더 보낸다. 직접 쓴 제목이면
     * 그대로 실패다. 소개가 걸린 것이면 코드가 같아 두 번째에도 막힌다.
     *
     * @return 저장된 제목.
     */
    suspend fun submit(tracks: List<PickTrackLike>, fallback: String, send: suspend (PickDraft) -> Unit): String? {
        val typed = PickTitle.normalized(title)
        try {
            val title = typed ?: PickTitle.normalized(fallback)
            send(draft(title, tracks))
            return title
        } catch (e: ApiException) {
            if (e.code != "PICK_TITLE_BLOCKED" || typed != null) throw e
        }
        send(draft(null, tracks))
        return null
    }

    /**
     * 저장 실패를 화면에 알린다. 시트는 닫지 않는다 — 입력 그대로 두고 다시 누르면 된다.
     * @return 계측 `reason`(server / network / blocked).
     */
    fun onSubmitFailed(error: Throwable, context: Context, @StringRes message: Int): String = when {
        error is ApiException && error.code == "PICK_COVER_BLOCKED" -> {
            // 차단된 사진은 서버가 「내 사진」에서 뺐다. 앨범으로 돌리고 팝업 → 커버 고르기.
            cover = PickCover.Album()
            blocked = true
            "blocked"
        }
        error is ApiException -> {
            // 금칙어 문구만 서버가 제목/소개를 가려 기기 언어로 준다. 나머지 서버 문구는 한국어 고정이라 안 쓴다.
            val reason = error.message?.takeIf { error.code == "PICK_TITLE_BLOCKED" && it.isNotBlank() }
            DSToast.show(reason ?: context.getString(message))
            "server"
        }
        else -> {
            if (error.isConnectionFailure) connectionLostOn = "pick_settings" else DSToast.show(context.getString(message))
            "network"
        }
    }
}
