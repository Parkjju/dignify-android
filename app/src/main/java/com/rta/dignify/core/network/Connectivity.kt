package com.rta.dignify.core.network

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * [block]을 돌리는 동안 기기 연결이 1초 넘게 끊기면 멈추고 IOException. 시간 초과까지 안 기다리려는 것이다.
 * 1초를 보는 이유: Wi-Fi에서 셀룰러로 넘어가는 순간은 끊긴 게 아니다.
 *
 * ponytail: 0.5초마다 묻는다(사진 업로드 몇 초 동안만). Wi-Fi엔 붙어 있는데 인터넷만 안 되면 모른다 — 그때는 요청 시간 초과가 잡는다.
 */
suspend fun <T> failWhenOffline(context: Context, block: suspend () -> T): T = coroutineScope {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val watcher = launch {
        while (true) {
            if (manager.activeNetwork == null) {
                delay(1_000)
                if (manager.activeNetwork == null) throw IOException("device offline")
            }
            delay(500)
        }
    }
    block().also { watcher.cancel() }
}
