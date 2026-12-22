package com.rta.dignify.feature.picks

import com.rta.dignify.core.network.isConnectionFailure
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rta.dignify.R
import com.rta.dignify.core.analytics.Analytics
import com.rta.dignify.core.auth.Session
import com.rta.dignify.core.designsystem.DSColor
import com.rta.dignify.core.network.Api
import kotlinx.coroutines.launch

/** 전체보기 대상. 섹션마다 페이지네이션이 따로다. */
sealed interface PickSection {
    /** 「내 취향과 겹치는 Pick」 — 1열 큰 카드, 끝없이 반복될 수 있다. */
    data object Match : PickSection

    /** 「새로 올라온 Pick」 — 2열 그리드, 최신순 무한 스크롤. */
    data object Latest : PickSection

    /** 상세 아래 「다른 픽」(유저·에디터·주간). 2열 그리드. */
    data class Others(val kind: String, val id: Long, val title: String) : PickSection
}

private val PickSection.source: String
    get() = when (this) {
        PickSection.Match -> "all_match"
        PickSection.Latest -> "all_latest"
        is PickSection.Others -> "all_others"
    }

private val PickSection.analyticsName: String
    get() = when (this) {
        PickSection.Match -> "match"
        PickSection.Latest -> "latest"
        is PickSection.Others -> "others_${kind}"
    }

/**
 * 전체보기. 내비 = 뒤로 + 왼쪽 제목, 탭바 없음(시안).
 *
 * ponytail: 「스크롤 시 내비 아래 블러」는 반투명 지면으로 대신한다 — minSdk 26엔 뒤 흐림이 없다.
 */
@Composable
fun PickAllScreen(
    section: PickSection,
    onBack: () -> Unit,
    onOpen: (card: Api.PickCard, source: String, position: Int) -> Unit,
) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    var cards by remember(section) { mutableStateOf<List<Api.PickCard>>(emptyList()) }
    var cursor by remember(section) { mutableStateOf<String?>(null) }
    var reachedEnd by remember(section) { mutableStateOf(false) }
    var loading by remember(section) { mutableStateOf(false) }
    var failed by remember(section) { mutableStateOf(false) }
    var pages by remember(section) { mutableIntStateOf(0) }
    var menuTarget by remember { mutableStateOf<Api.PickCard?>(null) }
    var connectionLost by remember(section) { mutableStateOf(false) }

    suspend fun loadMore() {
        if (loading || reachedEnd) return
        loading = true
        // 스크롤할 때마다 다시 부르므로, 끊긴 채로는 팝업을 처음 한 번만 띄운다.
        val alreadyFailed = failed
        failed = false
        runCatching {
            when (section) {
                PickSection.Match -> Session.api.pickMatch(cursor)
                PickSection.Latest -> Session.api.pickLatest(cursor)
                is PickSection.Others -> Session.api.pickOthers(section.kind, section.id, cursor)
            }
        }.onSuccess { page ->
            // 같은 카드가 또 오면 거른다 — 키가 겹치면 리스트가 죽는다.
            cards = (cards + page.items).distinctBy { it.listKey }
            cursor = page.nextCursor
            reachedEnd = page.nextCursor == null || page.items.isEmpty()
            pages++
            // 스크롤 깊이 = 받은 페이지 수. 첫 페이지는 진입과 같으므로 2부터가 뜻이 있다.
            Analytics.capture("pick_all_paged", mapOf("section" to section.analyticsName, "page" to pages))
        }.onFailure {
            failed = true
            if (!alreadyFailed && it.isConnectionFailure) connectionLost = true
        }
        loading = false
    }

    LaunchedEffect(section) {
        Analytics.capture("pick_all_viewed", mapOf("section" to section.analyticsName))
        loadMore()
    }

    val visible = PickEdits.visible(cards)
    val menuFor: (Api.PickCard) -> (() -> Unit)? = { card -> if (card.isUser) ({ if (Session.requireAccount("pick_menu")) menuTarget = card }) else null }
    val title = when (section) {
        PickSection.Match -> stringResource(R.string.pick_section_match)
        PickSection.Latest -> stringResource(R.string.pick_section_latest)
        is PickSection.Others -> section.title
    }

    Column(Modifier.fillMaxSize().background(DSColor.pickBackground)) {
        PickNavBar(title, onBack, Modifier.fillMaxWidth().background(DSColor.pickBackground.copy(alpha = 0.92f)))
        Box(Modifier.weight(1f)) {
            PickLongPress {
                if (section == PickSection.Match) {
                    val state = rememberLazyListState()
                    LoadMoreNearEnd(section, { cards }, { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index }) { loadMore() }
                    LazyColumn(
                        state = state,
                        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(28.dp),
                        modifier = Modifier.navigationBarsPadding(),
                    ) {
                        // 서버가 같은 순서를 반복해 내려 주므로 키에 바퀴(round)가 들어간다(listKey).
                        itemsIndexed(visible, key = { _, it -> it.listKey }) { index, card ->
                            PickWideTile(card, onOpen = { onOpen(card, section.source, index) }, onMenu = menuFor(card))
                        }
                        footer(loading, failed) { scope.launch { loadMore() } }
                    }
                } else {
                    val state = rememberLazyGridState()
                    LoadMoreNearEnd(section, { cards }, { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index }) { loadMore() }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        state = state,
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        modifier = Modifier.navigationBarsPadding(),
                    ) {
                        itemsIndexed(visible, key = { _, it -> it.listKey }) { index, card ->
                            PickGridTile(card, onOpen = { onOpen(card, section.source, index) }, onMenu = menuFor(card))
                        }
                        if (loading || failed) {
                            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
                                FooterContent(loading, failed) { scope.launch { loadMore() } }
                            }
                        }
                    }
                }
            }
        }
    }

    PickMenuHost(menuTarget) { menuTarget = null }
    ConnectionLostPopup("pick_all".takeIf { connectionLost }) { connectionLost = false }
}

/**
 * 끝에서 3번째 카드가 보이면 다음 페이지. 받은 수를 같이 본다 — 2열 그리드는 첫 페이지부터 끝이 보여서
 * 「끝에 가까워졌다」만 보면 값이 안 바뀌고, 다음 페이지를 영영 안 부른다.
 */
@Composable
private fun LoadMoreNearEnd(key: Any, cards: () -> List<Api.PickCard>, lastVisible: () -> Int?, loadMore: suspend () -> Unit) {
    LaunchedEffect(key) {
        snapshotFlow { ((lastVisible() ?: 0) >= PickEdits.visible(cards()).size - 3) to cards().size }
            .collect { (nearEnd, count) -> if (nearEnd && count > 0) loadMore() }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.footer(loading: Boolean, failed: Boolean, onRetry: () -> Unit) {
    if (loading || failed) item { FooterContent(loading, failed, onRetry) }
}

@Composable
private fun FooterContent(loading: Boolean, failed: Boolean, onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        if (loading) CircularProgressIndicator(color = DSColor.pickAccent)
        else if (failed) TextButton(onClick = onRetry) { Text(stringResource(R.string.feed_retry), color = DSColor.pickAccent) }
    }
}
