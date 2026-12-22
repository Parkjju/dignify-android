package com.rta.dignify.core.network

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.plugin
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import io.ktor.util.AttributeKey
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import com.rta.dignify.BuildConfig
import java.io.IOException
import java.util.Locale

/**
 * 인증 엔드포인트 표식. 이게 붙은 요청은 **Authorization을 아예 안 달고 나가고**, 401이 나도
 * 갱신을 트리거하지 않는다(refresh가 스스로를 다시 부르면 무한 루프다).
 *
 * 헤더를 안 다는 게 핵심이다 — 백엔드 d9a3e12부터 permitAll 경로도 유효하지 않은 Bearer면
 * 401이라, 만료된 액세스 토큰을 붙여 `/auth/refresh`로 가면 갱신 자체가 막힌다.
 */
private val SkipAuth = AttributeKey<Unit>("SkipAuth")

@Serializable
private data class GoogleSignInBody(val idToken: String)

@Serializable
private data class RefreshBody(val refreshToken: String)

/** deviceToken이 null이면 키째 빠진다(encodeDefaults 꺼짐). 서버는 모르는 키를 무시한다. */
@Serializable
private data class LogoutBody(val refreshToken: String, val deviceToken: String? = null)

@Serializable
private data class DiggingModeBody(val enabled: Boolean)

@Serializable
private data class SeedTracksBody(val trackIds: List<Long>)

@Serializable
private data class NicknameBody(val nickname: String)

/**
 * 새 픽(`POST /picks`)과 픽 수정(`PUT /picks/{id}`)의 내용. 기본값인 칸은 키째 빠진다(encodeDefaults 꺼짐).
 *
 * 커버는 셋 중 하나만: [coverPhotoId](내 사진) · [coverTrackId]([trackIds]에 있는 곡의 앨범) · [keepCover](수정 때만,
 * 걸려 있는 사진 그대로). 전부 비면 첫 곡의 앨범을 따라간다. 둘을 같이 보내면 서버가 400이다.
 */
@Serializable
data class PickDraft(
    val title: String?,
    val trackIds: List<Int>,
    val description: String? = null,
    val coverPhotoId: Long? = null,
    val coverTrackId: Int? = null,
    val keepCover: Boolean = false,
)

@Serializable
private data class EmojiBody(val emoji: String)

@Serializable
private data class ReportBody(val pickId: Long, val reason: String, val detail: String?)

@Serializable
private data class ArtistNameBody(val artistName: String)

@Serializable
private data class AdPushConsentBody(val adPush: Boolean)

@Serializable
private data class NightPushConsentBody(val nightPush: Boolean)

@Serializable
private data class OptOutBody(val deviceToken: String)

/**
 * `environment`는 APNs의 sandbox/production 분기용이라 FCM엔 대응 개념이 없는데,
 * 서버가 @NotBlank로 받으므로 비울 수 없다. 안드로이드는 아무 값이나 발송에 영향이 없다.
 */
@Serializable
private data class DeviceTokenBody(
    val token: String,
    val environment: String,
    val platform: String,
    val timeZone: String,
)

/** 서버가 답한 실패(4xx·5xx). [code]는 서버 `ErrorCode` 이름. 연결 실패는 [java.io.IOException]으로 온다. */
class ApiException(val status: Int, val code: String?, override val message: String?) : Exception(message)

/** 연결 실패·시간 초과인가(Ktor의 시간 초과 예외도 전부 IOException이다). 서버가 답한 실패와 취소는 아니다. */
val Throwable.isConnectionFailure: Boolean get() = this is IOException

/** 이 클라이언트엔 `expectSuccess`가 없어 4xx·5xx도 그냥 돌아온다. 실패를 알아야 하는 호출은 이걸 거친다. */
private suspend fun HttpResponse.orThrow(): HttpResponse {
    if (status.isSuccess()) return this
    val error = runCatching { body<Api.ErrorBody>() }.getOrNull()
    throw ApiException(status.value, error?.code, error?.message)
}

/** OkHttp 기본(10초)보다 오래 걸릴 수 있는 요청용. [idle]은 데이터가 멈춘 채 기다리는 시간이고, iOS `timeout`과 같은 뜻이다. */
private fun HttpRequestBuilder.waitUpTo(seconds: Long, idle: Long = seconds) = timeout {
    requestTimeoutMillis = seconds * 1_000
    socketTimeoutMillis = idle * 1_000
}

/**
 * 백엔드 호출 전부. iOS는 `Endpoint` 값 타입 + `APIClient` 액터로 나눠져 있지만,
 * Ktor가 요청 조립과 직렬화를 해주므로 여기선 함수 하나 = 엔드포인트 하나다.
 *
 * 인증은 Ktor `Auth` 플러그인 대신 손으로 붙였다. 그 플러그인은 401 응답의
 * `WWW-Authenticate` 헤더를 보고 갱신을 트리거하는데, **이 서버는 그 헤더를 안 보낸다**
 * (실측: 401 본문만 `{"code":"AUTH_TOKEN_INVALID"}`). 그래서 상태 코드만 보고 판단한다.
 */
class ApiClient(
    private val store: TokenStore,
    private val baseUrl: String = BASE_URL,
    engine: HttpClientEngine? = null,
    /** refresh까지 실패해 세션이 끊겼을 때. 화면이 로그아웃 상태로 돌아가는 데 쓴다. */
    private val onAuthFailure: () -> Unit = {},
) {
    private val refreshMutex = Mutex()

    private val client: HttpClient = buildClient(engine).apply {
        plugin(HttpSend).intercept { request ->
            val sent = if (request.attributes.contains(SkipAuth)) null else store.tokens
            // `header()`가 아니라 `headers[...] =` 인 게 중요하다 — 전자는 덧붙이기라
            // 재시도 때 낡은 Authorization이 남고 서버는 첫 번째 것을 읽어 또 401을 낸다.
            sent?.let { request.headers[HttpHeaders.Authorization] = "Bearer ${it.accessToken}" }

            val call = execute(request)
            // sent == null이면 붙일 토큰이 없었다는 뜻 = 게스트이거나 인증 엔드포인트다. 둘 다 갱신 대상이 아니다.
            if (call.response.status != HttpStatusCode.Unauthorized || sent == null) {
                return@intercept call
            }

            // 401 → 갱신 후 원 요청 1회 재시도. 실패하면 원래 401을 그대로 올려보낸다.
            val fresh = refresh(sent.accessToken) ?: return@intercept call
            request.headers[HttpHeaders.Authorization] = "Bearer ${fresh.accessToken}"
            execute(request)
        }
    }

    /**
     * refresh는 동시에 여러 요청이 401을 받아도 **한 번만** 돈다. 서버가 refresh 토큰을
     * rotation하기 때문에, 두 번 돌면 나중 것이 이미 폐기된 토큰을 들고 가 세션이 끊긴다.
     *
     * @param seenAccessToken 401을 받은 요청이 들고 갔던 access token. 락을 잡은 사이
     *   다른 요청이 이미 갱신했으면 이 값과 달라지므로, 그땐 갱신하지 않고 새 토큰만 돌려준다.
     */
    private suspend fun refresh(seenAccessToken: String): AuthTokens? = refreshMutex.withLock {
        val current = store.tokens ?: return null
        if (current.accessToken != seenAccessToken) return current

        return try {
            val new: AuthTokens = client.post("$baseUrl/auth/refresh") {
                attributes.put(SkipAuth, Unit)
                contentType(ContentType.Application.Json)
                setBody(RefreshBody(current.refreshToken))
            }.body()
            store.tokens = new
            new
        } catch (e: Exception) {
            // 슬라이딩 윈도우 refresh 실패 → 재로그인 필요.
            store.tokens = null
            onAuthFailure()
            null
        }
    }

    // MARK: Auth

    /** Credential Manager가 받아온 Google ID 토큰을 우리 세션으로 바꾼다. */
    suspend fun signInWithGoogle(idToken: String): AuthTokens {
        val tokens: AuthTokens = client.post("$baseUrl/auth/google") {
            attributes.put(SkipAuth, Unit)
            contentType(ContentType.Application.Json)
            setBody(GoogleSignInBody(idToken))
        }.body()
        store.tokens = tokens
        return tokens
    }

    /** 서버에 refresh 토큰 폐기를 요청하고 로컬을 비운다. 서버 실패해도 로컬은 정리한다. */
    suspend fun logout(deviceToken: String?) {
        val refreshToken = store.tokens?.refreshToken
        if (refreshToken != null) {
            runCatching {
                client.post("$baseUrl/auth/logout") {
                    contentType(ContentType.Application.Json)
                    setBody(LogoutBody(refreshToken, deviceToken))
                }
            }
        }
        store.tokens = null
    }

    val isAuthenticated: Boolean get() = store.tokens != null

    // MARK: Feed

    suspend fun feed(cursor: String? = null): Api.FeedResponse =
        client.get("$baseUrl/feed") { cursor?.let { parameter("cursor", it) } }.body()

    /** 전 유저 동일 내용이라 개인화 파라미터도 커서도 없다. */
    suspend fun curation(): Api.CurationResponse =
        client.get("$baseUrl/feed/curation").body()

    suspend fun search(query: String, cursor: String? = null): Api.FeedResponse =
        client.get("$baseUrl/feed/search") {
            parameter("q", query)
            cursor?.let { parameter("cursor", it) }
        }.body()

    /** 알림이 실어 온 곡(신곡·주간 추천)을 그 순서대로. 내려간 곡은 서버가 뺀다. */
    suspend fun feedTracks(ids: List<Int>): Api.FeedResponse =
        client.get("$baseUrl/feed/tracks") { parameter("ids", ids.joinToString(",")) }.body()

    /** 좋아요한 아티스트의 최근 7일 신곡(안 들은 것). 알림·광고성 동의와 무관하다. */
    suspend fun newReleases(): Api.FeedResponse = client.get("$baseUrl/feed/new-releases").body()

    /** 이 곡들과 무드가 가까운 곡(신곡 연관 구간). 평소 피드의 진행 위치는 안 바뀐다. */
    suspend fun related(seeds: List<Int>): Api.FeedResponse =
        client.get("$baseUrl/feed/related") { parameter("seeds", seeds.joinToString(",")) }.body()

    // MARK: Tracks

    /** 트랙 상세 + 먼저 하입한 유저 최대 5명. 인증 필수라 게스트는 호출하면 401이다. */
    suspend fun trackDetail(trackId: Int): Api.TrackDetail =
        client.get("$baseUrl/tracks/$trackId").body()

    suspend fun hype(trackId: Int): HttpResponse = client.post("$baseUrl/tracks/$trackId/hype")

    suspend fun unhype(trackId: Int): HttpResponse = client.delete("$baseUrl/tracks/$trackId/hype")

    suspend fun listen(trackId: Int): HttpResponse = client.post("$baseUrl/tracks/$trackId/listen")

    // MARK: Users

    suspend fun myProfile(): Api.UserProfile = client.get("$baseUrl/users/me").body()

    /** 하입 따라가기 on/off. 204만 온다 — 몸통이 없으므로 응답을 읽지 않는다. */
    suspend fun setDiggingMode(enabled: Boolean) {
        client.patch("$baseUrl/users/me/digging-mode") {
            contentType(ContentType.Application.Json)
            setBody(DiggingModeBody(enabled))
        }
    }

    /**
     * 추천 기준 곡 고정. 최대 3개, 빈 배열이면 해제(= 최근 하입 3곡으로 복귀).
     * 하입한 적 없는 트랙은 서버가 조용히 버린다.
     */
    suspend fun setSeedTracks(trackIds: List<Int>) {
        client.put("$baseUrl/users/me/seeds") {
            contentType(ContentType.Application.Json)
            setBody(SeedTracksBody(trackIds.map { it.toLong() }))
        }
    }

    /** 온보딩에서 고르는 인기곡 풀. 인증 필수 — 게스트가 부르면 401이다. 페이지네이션 없음. */
    suspend fun onboardingSeedPool(): Api.SeedPoolResponse =
        client.get("$baseUrl/onboarding/seed-pool").body()

    suspend fun completeOnboarding() {
        client.post("$baseUrl/users/me/onboarding/complete")
    }

    /**
     * 내가 하입한 트랙. 최신순, 페이지 10 고정. cursor는 마지막으로 받은 userHypeTrackId.
     * @param genreId 이 장르만(추천 기준 곡 장르 칩). null = 전체.
     */
    suspend fun myHypes(cursor: Long? = null, genreId: Int? = null): Api.HypeListResponse =
        client.get("$baseUrl/users/me/hypes") {
            cursor?.let { parameter("cursor", it) }
            genreId?.let { parameter("genreId", it) }
        }.body()

    /** 하입한 곡의 장르별 수(많은 순) + 전체 수. 목록이 커서 페이지라 클라에서 못 센다. */
    suspend fun myHypeGenres(): Api.HypeGenresResponse =
        client.get("$baseUrl/users/me/hypes/genres").body()

    /** @param range "all"(기본) 또는 "week"(최근 7일). 그 외 값은 서버가 전체로 처리한다. */
    suspend fun myStats(range: String = "all"): Api.UserStats =
        client.get("$baseUrl/users/me/stats") { parameter("range", range) }.body()

    /** 409=중복, 400=규칙 위반. 화면이 상태 코드로 갈라 문구를 낸다(서버 문구는 한국어 고정). */
    suspend fun updateNickname(nickname: String): Api.NicknameResponse =
        client.patch("$baseUrl/users/me/nickname") {
            contentType(ContentType.Application.Json)
            setBody(NicknameBody(nickname))
        }.body()

    /**
     * 회원 탈퇴. 서버가 픽·하입·장르까지 CASCADE로 지운다. 성공하면 로컬 토큰도 비운다.
     *
     * **refreshToken을 바디로 보내야 한다.** 서버는 액세스 토큰이 아니라 이 값으로 유저를
     * 찾는다(`AuthController.withdraw`가 `@RequestBody @Valid AuthTokenRequest`를 받고
     * `refreshToken`이 `@NotBlank`). 1.0.1까지 바디 없이 POST만 던졌고, 그러면 서버는
     * 400으로 떨어져 **삭제 로직이 한 줄도 안 돈다** — 그런데 이 클라이언트엔
     * `expectSuccess`가 없어서 4xx가 예외를 안 던지므로 아래 토큰 정리가 그대로 실행됐다.
     * 앱은 탈퇴에 성공한 화면을 보여주고 서버 데이터는 남아 있었다. iOS는 처음부터
     * `Endpoints.withdraw(refreshToken:)`로 보내고 있었다.
     *
     * 그래서 여기서만은 **상태 코드를 직접 본다.** 실패를 삼키면 같은 버그가 조용히 돌아온다.
     */
    suspend fun withdraw() {
        // 토큰이 없으면 서버에 지울 세션도 없다. 로컬만 비우고 끝낸다(iOS `AppSession.withdraw`와 같다).
        val refreshToken = store.tokens?.refreshToken
        if (refreshToken == null) {
            store.tokens = null
            return
        }
        val response = client.post("$baseUrl/auth/withdraw") {
            contentType(ContentType.Application.Json)
            setBody(RefreshBody(refreshToken))
        }
        check(response.status.isSuccess()) { "withdraw failed: ${response.status}" }
        store.tokens = null
    }

    // MARK: Picks

    /** @param mine true면 내 픽만. 인증이 없으면 서버가 401을 낸다(공개 목록은 mine=false). */
    suspend fun picks(cursor: String? = null, mine: Boolean = false): Api.PickListResponse =
        client.get("$baseUrl/picks") {
            cursor?.let { parameter("cursor", it) }
            if (mine) parameter("mine", true)
        }.orThrow().body()

    /**
     * 픽 상세. **피드와 같은 `FeedResponse`가 온다** — 그래서 픽 재생은 새 플레이어를 만들지 않고
     * 피드 화면을 모드만 바꿔 그대로 태운다.
     */
    suspend fun pickDetail(pickId: Long): Api.FeedResponse =
        client.get("$baseUrl/picks/$pickId").body()

    /**
     * 실패는 [ApiException]: 422 `PICK_COVER_BLOCKED` = 커버 검수 차단, 400 `PICK_TITLE_BLOCKED` = 제목·소개 금칙어.
     * 사진 커버면 서버가 검수까지 하고 답해서 오래 걸린다.
     */
    suspend fun createPick(draft: PickDraft) {
        client.post("$baseUrl/picks") {
            waitUpTo(60)
            contentType(ContentType.Application.Json)
            setBody(draft)
        }.orThrow()
    }

    /** 통째로 바꾸는 요청이다 — 빠진 키는 지워진다. 곡은 순서만 바꿀 수 있다(더하거나 빼면 400). */
    suspend fun updatePick(pickId: Long, draft: PickDraft) {
        client.put("$baseUrl/picks/$pickId") {
            waitUpTo(60)
            contentType(ContentType.Application.Json)
            setBody(draft)
        }.orThrow()
    }

    // Picks 1.4.0 (서버 `PickController`). GET은 전부 게스트 허용.
    // orThrow를 빼면 안 된다 — 목록 DTO는 전 필드에 기본값이 있어 에러 바디가 「빈 목록」으로 풀린다.

    suspend fun pickHome(): Api.PickHome = client.get("$baseUrl/picks/home").orThrow().body()

    suspend fun pickMatch(cursor: String?): Api.PickCardPage =
        client.get("$baseUrl/picks/match") { cursor?.let { parameter("cursor", it) } }.orThrow().body()

    suspend fun pickLatest(cursor: String?): Api.PickCardPage =
        client.get("$baseUrl/picks/latest") { cursor?.let { parameter("cursor", it) } }.orThrow().body()

    /** 재생 수를 안 센다. 유저 픽 재생은 [pickDetail]이 센다. 지워진 픽이면 404 `PICK_DOES_NOT_EXIST`. */
    suspend fun pickBoardDetail(kind: String, id: Long): Api.PickBoardDetail =
        client.get("$baseUrl/picks/$kind/$id").orThrow().body()

    /** 유저 = 같은 유저 다른 픽, 에디터 = 다른 세트, 주간 = 내 지난 주간 추천. */
    suspend fun pickOthers(kind: String, id: Long, cursor: String?): Api.PickCardPage =
        client.get("$baseUrl/picks/$kind/$id/others") { cursor?.let { parameter("cursor", it) } }.orThrow().body()

    /** 정사각 1080px JPEG. 검수는 여기서 안 하고 픽을 올릴 때 한다. */
    suspend fun uploadCoverPhoto(jpeg: ByteArray): Api.CoverPhoto {
        val response = client.submitFormWithBinaryData(
            "$baseUrl/picks/cover-photos",
            formData {
                append("file", jpeg, Headers.build {
                    append(HttpHeaders.ContentType, "image/jpeg")
                    append(HttpHeaders.ContentDisposition, "filename=\"cover.jpg\"")
                })
            },
        ) { waitUpTo(60, idle = 10) } // 느려도 올라가는 중이면 끊지 않는다.
        return response.orThrow().body()
    }

    suspend fun coverPhotos(): List<Api.CoverPhoto> = client.get("$baseUrl/picks/cover-photos").body()

    suspend fun deletePick(pickId: Long): HttpResponse = client.delete("$baseUrl/picks/$pickId").orThrow()

    /** 이모지 하나. 같은 픽에 다시 부르면 교체된다(반응은 유저당 하나). */
    suspend fun setReaction(pickId: Long, emoji: String): HttpResponse =
        client.put("$baseUrl/picks/$pickId/reaction") {
            contentType(ContentType.Application.Json)
            setBody(EmojiBody(emoji))
        }

    suspend fun deleteReaction(pickId: Long): HttpResponse =
        client.delete("$baseUrl/picks/$pickId/reaction")

    /** @param reason NICKNAME / CONTENT / OTHER */
    suspend fun reportPick(pickId: Long, reason: String, detail: String?) {
        client.post("$baseUrl/reports") {
            waitUpTo(20)
            contentType(ContentType.Application.Json)
            setBody(ReportBody(pickId, reason, detail))
        }.orThrow()
    }

    // MARK: Artist requests

    suspend fun requestArtist(artistName: String): HttpResponse =
        client.post("$baseUrl/artist-requests") {
            contentType(ContentType.Application.Json)
            setBody(ArtistNameBody(artistName))
        }

    suspend fun artistRequests(): Api.ArtistRequestListResponse =
        client.get("$baseUrl/artist-requests").body()

    suspend fun deleteArtistRequest(id: Long): HttpResponse =
        client.delete("$baseUrl/artist-requests/$id")

    // MARK: Push

    /** 알림을 눌렀다고 서버 발송 이력에 알린다. 토큰을 안 붙인다 — 만료 토큰이면 permitAll 경로에서도 401이다. */
    suspend fun reportPushOpened(pushId: String) {
        client.post("$baseUrl/push/$pushId/opened") { attributes.put(SkipAuth, Unit) }
    }

    /** 광고성 알림 수신 동의·거부. 처리 시각이 결과 통지 문구의 날짜가 된다(정보통신망법 제50조 7항). */
    suspend fun setAdPushConsent(consent: Boolean): Api.AdPushConsent =
        client.put("$baseUrl/users/me/push-consent") {
            contentType(ContentType.Application.Json)
            setBody(AdPushConsentBody(consent))
        }.body()

    /** 야간 광고성 동의. 광고성 동의 없이 켜면 409(`AD_PUSH_CONSENT_REQUIRED`) — 응답을 읽으니 던진다. */
    suspend fun setNightPushConsent(consent: Boolean): Api.NightPushConsent =
        client.put("$baseUrl/users/me/push-consent/night") {
            contentType(ContentType.Application.Json)
            setBody(NightPushConsentBody(consent))
        }.body()

    /**
     * 알림의 「수신거부」. **로그인을 요구하면 위반이라** 토큰을 안 붙이고 기기 토큰으로 주인을 찾는다.
     * 응답을 읽으므로 4xx면 파싱에서 던진다.
     */
    suspend fun optOutPush(pushId: String, deviceToken: String): Api.AdPushConsent =
        client.post("$baseUrl/push/$pushId/opt-out") {
            attributes.put(SkipAuth, Unit)
            contentType(ContentType.Application.Json)
            setBody(OptOutBody(deviceToken))
        }.body()

    /**
     * FCM 토큰 등록. 같은 엔드포인트를 iOS가 APNs 토큰으로 쓰고 있고, `platform`이 발송 경로를 가른다.
     *
     * 타임존을 같이 올려야 서버가 기기 로컬 시각으로 공지를 쏜다 — 유저가 한국과 미국으로 갈려 있어
     * UTC 고정 발송은 한쪽이 반드시 새벽이 된다.
     */
    suspend fun registerDeviceToken(token: String, timeZone: String): HttpResponse =
        client.post("$baseUrl/users/me/device-token") {
            contentType(ContentType.Application.Json)
            setBody(DeviceTokenBody(token, environment = "production", platform = "android", timeZone = timeZone))
        }

    companion object {
        // ponytail: base URL 상수 하나. 환경 분기 필요해지면 그때 BuildConfig로.
        const val BASE_URL = "https://dignify-backend-460750160818.us-central1.run.app"

        private fun buildClient(engine: HttpClientEngine?): HttpClient {
            val config: io.ktor.client.HttpClientConfig<*>.() -> Unit = {
                // 기본값은 안 준다(OkHttp 기본 10초 그대로). [waitUpTo]를 부른 요청만 늘어난다.
                install(HttpTimeout)
                install(ContentNegotiation) {
                    // 서버가 필드를 추가해도 앱이 안 깨져야 한다 — iOS가 optional로 푸는 문제와 같다.
                    json(Json { ignoreUnknownKeys = true })
                }
                defaultRequest {
                    // 장르명·에러 문구를 서버가 이 헤더로 현지화한다. 안 보내면 영어로 온다.
                    headers.append("Accept-Language", Locale.getDefault().toLanguageTag())
                    // 서버가 UA에서 `dignify/<빌드번호>`를 주워 담아 푸시를 버전별로 갈라 쏜다
                    // (iOS는 URLSession 기본 UA가 이미 이 모양이라 안 건드렸다). 기본 UA인
                    // "okhttp/4.x"를 두면 빌드가 null로 남아 minBuild 조건부 발송에서 통째로 빠진다.
                    headers.append(HttpHeaders.UserAgent, "dignify/${BuildConfig.VERSION_CODE}")
                }
            }
            return if (engine == null) HttpClient(OkHttp, config) else HttpClient(engine, config)
        }
    }
}

/**
 * iTunes 아트워크 URL의 `WxH` 사이즈 세그먼트를 임의 크기로 바꾼다.
 * 'x'가 숫자 사이에 오는 곳은 사이즈 세그먼트뿐이라(경로 해시는 hex) 정규식이 안전.
 * 백엔드가 iTunes 원본 URL(대부분 100×100)을 그대로 저장하므로 표시 전 키워야 한다.
 */
fun String.itunesArtworkUrl(size: Int): String =
    replace(Regex("[0-9]+x[0-9]+"), "${size}x$size")
