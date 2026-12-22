package com.rta.dignify.feature.picks

import java.net.URI

/**
 * `https://dignify.web.app/pick/user/123`. 앱이 있으면 픽 상세, 없으면 `dignify-web/pick.html`이 스토어로 보낸다.
 * 카카오톡처럼 자체 브라우저로 여는 앱에서는 그 페이지가 `dignify://pick/user/123`으로 앱을 연다. iOS `PickLink`와 같다.
 */
data class PickLink(val kind: String, val id: Long) {
    companion object {
        private const val HOST = "dignify.web.app"

        /** 주간 추천은 본인만 볼 수 있어 링크가 없다. */
        fun url(kind: String, id: Long): String? =
            if (kind == PICK_KIND_USER || kind == PICK_KIND_EDITOR) "https://$HOST/pick/$kind/$id" else null

        /** 우리 링크가 아니면 null. 주소는 밖에서 오므로 모양이 정확히 맞을 때만 받는다. */
        fun parse(raw: String): PickLink? {
            val uri = runCatching { URI(raw) }.getOrNull() ?: return null
            val path = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
            val parts = when {
                uri.scheme == "dignify" -> listOf(uri.host.orEmpty()) + path
                uri.scheme == "https" && uri.host == HOST -> path
                else -> return null
            }
            if (parts.size != 3 || parts[0] != "pick") return null
            val kind = parts[1].takeIf { it == PICK_KIND_USER || it == PICK_KIND_EDITOR } ?: return null
            val id = parts[2].toLongOrNull()?.takeIf { it > 0 } ?: return null
            return PickLink(kind, id)
        }
    }
}
