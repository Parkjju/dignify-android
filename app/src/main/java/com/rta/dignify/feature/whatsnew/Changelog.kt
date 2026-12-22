package com.rta.dignify.feature.whatsnew

import com.rta.dignify.R

/**
 * 릴리즈 노트. iOS `Changelog` 이식.
 *
 * **1.0.0이 안드로이드의 첫 출시라 로그가 여기서 시작한다.** 그 앞의 빌드는 전부 내부 테스트라
 * 유저에게는 없던 버전이고, iOS 노트를 옮겨 적으면 "새로 생긴 것"이 아니라 "원래 있던 것"을
 * 새 소식이라 말하게 된다. 그래서 1.0.0 항목은 변경점이 아니라 **이 앱이 무엇인지**를 적는다
 * ("이제", "더 이상" 같은 상대 표현이 한 줄도 없는 이유).
 *
 * 첫 실행에 이게 뜨면 안 된다 — 갓 깐 사람에게 "새 소식"은 뜻이 없다. 막는 건
 * [shouldShow]의 `isReturningUser` 하나뿐이니 그 판정을 건드릴 땐 이 문단을 같이 본다.
 */
data class Release(val version: String, val notes: List<Int>)

object Changelog {
    // 최신이 위. WhatsNewSheet가 이 순서 그대로 그린다.
    val releases: List<Release> = listOf(
        // 네 줄 다 이 릴리즈에서 실제로 나간 것이다(백그라운드 재생·잠금화면 컨트롤·
        // 백그라운드 자동 넘김·잠금화면 하입). **노트는 만든 뒤에 적는다** — 안 만든 걸
        // 새 소식이라 말하면 그대로 거짓말이 된다.
        //
        // 1.1.2까지 iOS와 이름이 갈려 있었는데 이 릴리즈에서 다시 맞춘다(iOS도 1.2.0).
        // 백엔드는 어차피 versionCode로만 가르므로 이름 자체는 자유지만,
        // **노트는 versionName을 정확히 따라가야 한다** — `shouldShow`가 노트 없는 버전을
        // 걸러내므로 한 글자만 어긋나도 새 소식 화면이 통째로 안 뜬다.
        // iOS 1.3.0 노트 3줄을 그대로 가져왔다(`WhatsNewView.swift`).
        // iOS 1.3.2 노트 4줄 + iOS 1.3.1 노트 3줄. 1.3.1 몫(추천 기준 곡 개편·트레이·흐리게)은
        // vc15가 이름 1.3.0 그대로 노트 없이 실어 냈다 — 여기서 처음 알린다.
        // iOS 1.4.0과 같은 문구. 네 번째 줄(길게 누르기 메뉴)은 두 앱 문구를 정한 뒤 넣는다(TODO 「릴리즈」).
        Release(
            version = "1.4.0",
            notes = listOf(
                R.string.whatsnew_140_home,
                R.string.whatsnew_140_detail,
                R.string.whatsnew_140_compose,
            ),
        ),
        Release(
            version = "1.3.2",
            notes = listOf(
                R.string.whatsnew_132_first,
                R.string.whatsnew_132_notify,
                R.string.whatsnew_132_weekly,
                R.string.whatsnew_132_settings,
                R.string.whatsnew_131_seeds,
                R.string.whatsnew_131_tray,
                R.string.whatsnew_131_dim,
            ),
        ),
        Release(
            version = "1.3.0",
            notes = listOf(
                R.string.whatsnew_130_like,
                R.string.whatsnew_130_detail,
                R.string.whatsnew_130_heart,
            ),
        ),
        Release(
            version = "1.2.0",
            notes = listOf(
                R.string.whatsnew_120_background,
                R.string.whatsnew_120_controls,
                R.string.whatsnew_120_autoadvance,
                R.string.whatsnew_120_hype,
            ),
        ),
        Release(
            version = "1.1.2",
            notes = listOf(
                R.string.whatsnew_112_onboarding,
                R.string.whatsnew_112_compose,
                R.string.whatsnew_112_plays,
            ),
        ),
        // 이 다섯 줄은 **이미 1.0.1로 나간 기능들**이다. 그땐 노트를 안 달아서 아무도 통보받지 못했고,
        // `shouldShow`가 노트 없는 버전을 걸러내니 그 유저들은 화면 자체를 못 봤다.
        // 1.1.0에 와서야 이름과 노트가 붙는다 — 코드 변경 없이 번호만 올린 릴리즈인 이유가 이것이다.
        Release(
            version = "1.1.0",
            notes = listOf(
                R.string.whatsnew_110_hypefeed,
                R.string.whatsnew_110_genres,
                R.string.whatsnew_110_seeds,
                R.string.whatsnew_110_random,
                R.string.whatsnew_110_because,
            ),
        ),
        Release(
            version = "1.0.0",
            notes = listOf(
                R.string.whatsnew_100_hypefeed,
                R.string.whatsnew_100_feed,
                R.string.whatsnew_100_picks,
                R.string.whatsnew_100_profile,
                R.string.whatsnew_100_share,
            ),
        ),
    )

    fun has(version: String) = releases.any { it.version == version }

    /**
     * 업데이트로 들어온 유저에게만 What's New를 띄운다.
     *
     *  - `lastSeen` 있음: 다른 버전이면 표시(일반 업데이트).
     *  - `lastSeen` 빈 값: 이 키가 처음 생긴 빌드의 첫 실행 → **기존 유저면 표시**,
     *    신규 설치(온보딩 대상)는 제외. 갓 깔고 들어온 사람에게 "새 소식"은 뜻이 없다.
     *
     * 노트 없는 버전은 항상 제외 — 보여줄 게 없는데 화면만 뜨는 걸 막는다.
     */
    fun shouldShow(lastSeen: String, current: String, isReturningUser: Boolean): Boolean {
        if (!has(current)) return false
        if (lastSeen.isEmpty()) return isReturningUser
        return lastSeen != current
    }
}
