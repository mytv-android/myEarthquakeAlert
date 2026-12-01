@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalMaterial3AdaptiveApi::class,
    ExperimentalFoundationApi::class,
)

package com.github.mytv.myearthquakealert.ui.quakes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SyncProblem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.HingePolicy
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirectiveWithTwoPanesOnMediumWidth
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.ui.components.PageHeader
import com.github.mytv.myearthquakealert.ui.components.QuakeRow
import com.github.mytv.myearthquakealert.ui.components.dayLabel
import com.github.mytv.myearthquakealert.ui.components.rememberNow
import com.github.mytv.myearthquakealert.ui.main.LocalShellNavigator
import com.github.mytv.myearthquakealert.ui.main.LocalUserSettings
import kotlinx.coroutines.launch

/** How the 地震 destination arranges list and detail. */
enum class QuakesMode {
    /** One pane at a time, back returns to the list (手机, 桌面 lower half). */
    SINGLE,
    /** List | detail side by side (600 dp and wider). */
    TWO_PANE,
    /** 书本: list | detail with the boundary on the fold. */
    HINGE,
    /** List only; the selection is shown elsewhere (双屏 companion screen). */
    LIST_ONLY,
}

/** A one-off request from elsewhere in the app: open [key]'s details and/or focus search. */
@Immutable
data class QuakesRequest(val id: Long, val key: String? = null, val search: Boolean = false)

/** Settings sub-page opened by 设置位置 in the 位置未知 state. */
private const val LOCATION_PAGE = "location"

/**
 * 地震 (redesign VIEWS.quakes): top bar with 排序 and 搜索, the page header (replaced by the
 * search field while searching), filter chips and the flat catalogue grouped by day. Side
 * by side with the details on wide windows, hinges and dual screens.
 */
@Composable
fun QuakesScreen(
    vm: QuakesViewModel,
    mode: QuakesMode,
    request: QuakesRequest?,
    modifier: Modifier = Modifier,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val settings = LocalUserSettings.current
    val now = rememberNow()
    var searchActive by rememberSaveable { mutableStateOf(false) }
    // A request is applied once: coming back to 地震 later must not reopen its quake.
    var handledRequest by rememberSaveable { mutableLongStateOf(0L) }
    val pending = request?.takeIf { it.id != handledRequest }

    if (mode == QuakesMode.LIST_ONLY) {
        LaunchedEffect(pending?.id) {
            val r = pending ?: return@LaunchedEffect
            handledRequest = r.id
            r.key?.let(vm::select)
            if (r.search) searchActive = true
        }
        QuakeListPane(
            state = state,
            vm = vm,
            now = now,
            highlightSelection = true,
            searchActive = searchActive,
            onSearchActiveChange = { searchActive = it },
            onOpen = vm::select,
            modifier = modifier,
        )
        return
    }

    val info = currentWindowAdaptiveInfo()
    val directive = when (mode) {
        QuakesMode.TWO_PANE -> calculatePaneScaffoldDirectiveWithTwoPanesOnMediumWidth(info).let {
            if (it.maxHorizontalPartitions < 2) it.copy(maxHorizontalPartitions = 2) else it
        }
        QuakesMode.HINGE -> calculatePaneScaffoldDirective(info, verticalHingePolicy = HingePolicy.AlwaysAvoid).let {
            if (it.maxHorizontalPartitions < 2) it.copy(maxHorizontalPartitions = 2) else it
        }
        else -> calculatePaneScaffoldDirective(info).copy(maxHorizontalPartitions = 1)
    }
    val navigator = rememberListDetailPaneScaffoldNavigator<String>(scaffoldDirective = directive)
    val scope = rememberCoroutineScope()
    val listVisible = navigator.scaffoldValue[ListDetailPaneScaffoldRole.List] == PaneAdaptedValue.Expanded
    val detailVisible = navigator.scaffoldValue[ListDetailPaneScaffoldRole.Detail] == PaneAdaptedValue.Expanded
    val bothVisible = listVisible && detailVisible

    val open: (String) -> Unit = { key ->
        vm.select(key)
        scope.launch { navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, key) }
    }

    LaunchedEffect(pending?.id) {
        val r = pending ?: return@LaunchedEffect
        handledRequest = r.id
        r.key?.let(open)
        if (r.search) searchActive = true
    }
    // Side by side, the detail pane always shows something: the newest matching quake.
    LaunchedEffect(bothVisible, state.visible) {
        if (bothVisible && state.selected == null) state.visible.firstOrNull()?.let { vm.select(it.key) }
    }

    NavigableListDetailPaneScaffold(
        navigator = navigator,
        modifier = modifier,
        listPane = {
            AnimatedPane {
                QuakeListPane(
                    state = state,
                    vm = vm,
                    now = now,
                    highlightSelection = bothVisible,
                    searchActive = searchActive,
                    onSearchActiveChange = { searchActive = it },
                    onOpen = open,
                )
            }
        },
        detailPane = {
            AnimatedPane {
                val key = navigator.currentDestination?.contentKey ?: state.selectedKey
                val quake = key?.let { k -> state.all.firstOrNull { it.key == k } }
                if (quake == null) {
                    QuakeDetailPlaceholder()
                } else {
                    QuakeDetailPane(
                        quake = quake,
                        all = state.all,
                        user = state.user,
                        style = settings.mapStyle,
                        showBack = !listVisible,
                        onBack = { scope.launch { navigator.navigateBack() } },
                        onSelect = open,
                    )
                }
            }
        },
    )
}

@Composable
private fun QuakeListPane(
    state: QuakesViewModel.UiState,
    vm: QuakesViewModel,
    now: Long,
    highlightSelection: Boolean,
    searchActive: Boolean,
    onSearchActiveChange: (Boolean) -> Unit,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sortSheet by rememberSaveable { mutableStateOf(false) }
    val closeSearch = {
        vm.setQuery("")
        onSearchActiveChange(false)
    }
    BackHandler(enabled = searchActive, onBack = closeSearch)
    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        if (searchActive) {
            QuakeSearchBar(state.query, vm::setQuery, onCancel = closeSearch)
        } else {
            QuakesTopBar(onSort = { sortSheet = true }, onSearch = { onSearchActiveChange(true) })
        }
        val pullState = rememberPullToRefreshState()
        val refreshing = state.loading && state.hasData
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = vm::refresh,
            state = pullState,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = pullState,
                    isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
        ) {
            QuakeList(state, vm, now, showHeader = !searchActive, highlightSelection = highlightSelection, onOpen = onOpen)
        }
    }
    if (sortSheet) {
        QuakeSortSheet(
            current = state.sort,
            hasLocation = state.user != null,
            onSelect = {
                vm.setSort(it)
                sortSheet = false
            },
            onDismiss = { sortSheet = false },
        )
    }
}

/** Which list state (redesign QST) replaces the rows, if any. */
private enum class ListContent { LOADING, LOAD_FAILED, NO_MATCH, NO_LOCATION, NO_FILTER_MATCH, EMPTY }

private fun listContent(state: QuakesViewModel.UiState): ListContent? = when {
    !state.hasData && state.loading -> ListContent.LOADING
    !state.hasData && state.error -> ListContent.LOAD_FAILED
    !state.hasData -> ListContent.LOADING
    state.visible.isNotEmpty() -> null
    state.query.isNotBlank() -> ListContent.NO_MATCH
    state.filter == QuakeFilter.NEARBY && state.user == null -> ListContent.NO_LOCATION
    state.filter != QuakeFilter.ALL -> ListContent.NO_FILTER_MATCH
    else -> ListContent.EMPTY
}

@Composable
private fun QuakeList(
    state: QuakesViewModel.UiState,
    vm: QuakesViewModel,
    now: Long,
    showHeader: Boolean,
    highlightSelection: Boolean,
    onOpen: (String) -> Unit,
) {
    val nav = LocalShellNavigator.current
    val listState = rememberLazyListState()
    val grouped = state.sort == QuakeSort.TIME
    val groups = remember(state.visible, grouped, now / QuakeCatalog.DAY_MS) {
        if (grouped) QuakeCatalog.groupByDay(state.visible, now) else listOf(-1 to state.visible)
    }
    val bottomInset = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
    val clearFilters = {
        vm.setQuery("")
        vm.setFilter(QuakeFilter.ALL)
    }
    val earthquake = painterResource(R.drawable.ic_ui_earthquake)
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp + bottomInset),
    ) {
        if (showHeader) {
            item(key = "header") {
                val subtitle = if (state.hasData) {
                    val base = stringResource(R.string.ui_quakes_sub, state.all.size)
                    if (grouped) base else base + " · " + stringResource(sortLabel(state.sort))
                } else {
                    stringResource(R.string.ui_quakes_sub_empty)
                }
                PageHeader(stringResource(R.string.ui_quakes_title), subtitle = subtitle)
            }
        }
        item(key = "chips") { QuakeFilterChips(state.filter, vm::setFilter) }
        if (state.hasData && state.error) {
            item(key = "stale") { RefreshFailedNote(onRetry = vm::refresh) }
        }
        when (listContent(state)) {
            ListContent.LOADING -> item(key = "state") {
                QuakeListState(null, stringResource(R.string.rd_q_loading))
            }
            ListContent.LOAD_FAILED -> item(key = "state") {
                QuakeListState(
                    rememberVectorPainter(Icons.Outlined.SyncProblem),
                    stringResource(R.string.history_load_failed),
                    action = stringResource(R.string.retry),
                    onAction = vm::refresh,
                )
            }
            ListContent.NO_MATCH -> item(key = "state") {
                QuakeListState(
                    rememberVectorPainter(Icons.Outlined.Search),
                    stringResource(R.string.ui_quakes_empty_query, state.query.trim()),
                    action = stringResource(R.string.ui_clear_filters),
                    onAction = clearFilters,
                )
            }
            ListContent.NO_LOCATION -> item(key = "state") {
                QuakeListState(
                    rememberVectorPainter(Icons.Outlined.LocationOn),
                    stringResource(R.string.ui_quakes_empty_location),
                    action = stringResource(R.string.rd_q_set_location),
                    onAction = { nav.openSettingsPage(LOCATION_PAGE) },
                )
            }
            ListContent.NO_FILTER_MATCH -> item(key = "state") {
                QuakeListState(
                    earthquake,
                    stringResource(R.string.ui_quakes_empty_filter),
                    action = stringResource(R.string.ui_clear_filters),
                    onAction = clearFilters,
                )
            }
            ListContent.EMPTY -> item(key = "state") {
                QuakeListState(earthquake, stringResource(R.string.no_earthquakes), action = stringResource(R.string.retry), onAction = vm::refresh)
            }
            null -> groups.forEach { (daysAgo, items) ->
                if (daysAgo >= 0 && items.isNotEmpty()) {
                    stickyHeader(key = "day:$daysAgo") {
                        DayHeader(dayLabel(daysAgo, items.first().epochMillis ?: now))
                    }
                }
                itemsIndexed(items, key = { _, q -> q.key }) { i, q ->
                    QuakeRow(
                        quake = q,
                        now = now,
                        selected = highlightSelection && q.key == state.selectedKey,
                        timeOnly = daysAgo >= 0,
                        showDivider = i < items.lastIndex,
                        onClick = { onOpen(q.key) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

/** Used by the 桌面 / 双屏 map panes to follow the selection of the list. */
@Composable
fun SelectedQuakeMap(vm: QuakesViewModel, modifier: Modifier = Modifier, fallback: @Composable () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val settings = LocalUserSettings.current
    val quake = state.selected
    if (quake == null) {
        fallback()
    } else {
        QuakeDetailMap(quake, state.all, state.user, settings.mapStyle, modifier, onQuakeClick = vm::select)
    }
}

/** The 双屏 companion of the list: details of the selection, or a prompt. */
@Composable
fun SelectedQuakeDetail(vm: QuakesViewModel, modifier: Modifier = Modifier) {
    val state by vm.state.collectAsStateWithLifecycle()
    val settings = LocalUserSettings.current
    LaunchedEffect(state.visible) {
        if (state.selected == null) state.visible.firstOrNull()?.let { vm.select(it.key) }
    }
    val quake = state.selected
    if (quake == null) {
        QuakeDetailPlaceholder(modifier)
    } else {
        QuakeDetailPane(quake, state.all, state.user, settings.mapStyle, showBack = false, onBack = {}, onSelect = vm::select, modifier = modifier)
    }
}
