package com.aero.launcher.ui

import android.content.Intent
import android.content.ActivityNotFoundException
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.aero.launcher.AppSearch
import com.aero.launcher.AeroLocaleManager
import com.aero.launcher.LauncherViewModel
import com.aero.launcher.files.FileExplorerViewModel
import com.aero.launcher.files.FileExplorerWindow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDateTime
import java.time.Year
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.util.Locale

@Stable
private class DrawerController(private val scope: CoroutineScope) {
    var progress by mutableFloatStateOf(0f)
        private set
    private var motionEnabled = true
    private var job: Job? = null

    val animating: Boolean get() = job?.isActive == true

    fun dragBy(delta: Float) {
        job?.cancel()
        progress = (progress + delta).coerceIn(0f, 1f)
    }

    fun settle(velocity: Float) {
        val target = if (progress + velocity * 0.18f > 0.5f) 1f else 0f
        animateTo(target, velocity)
    }

    fun open() = animateTo(1f, 0f)

    fun close() = animateTo(0f, 0f)

    fun setMotionEnabled(enabled: Boolean) {
        if (motionEnabled == enabled) return
        motionEnabled = enabled
        if (!enabled && animating) {
            val target = if (progress >= 0.5f) 1f else 0f
            job?.cancel()
            progress = target
        }
    }

    private fun animateTo(target: Float, velocity: Float) {
        job?.cancel()
        if (!motionEnabled) {
            progress = target
            return
        }
        job = scope.launch {
            animate(
                initialValue = progress,
                targetValue = target,
                initialVelocity = velocity,
                animationSpec = spring(
                    dampingRatio = AeroTheme.motion.drawerDampingRatio,
                    stiffness = AeroTheme.motion.drawerStiffness
                )
            ) { value, _ -> progress = value }
        }
    }
}

@Composable
fun LauncherScreen(homeSignal: Int = 0, backgroundActive: Boolean = true) {
    val context = LocalContext.current
    val viewModel: LauncherViewModel = viewModel()
    val fileExplorerViewModel: FileExplorerViewModel = viewModel()
    val state by viewModel.state.collectAsState()
    val fileExplorerState by fileExplorerViewModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    val controller = remember { DrawerController(scope) }

    var appQuery by remember { mutableStateOf("") }
    var showAllApps by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showQuickPanel by remember { mutableStateOf(false) }
    var showFileExplorer by remember { mutableStateOf(false) }

    LaunchedEffect(homeSignal) {
        if (homeSignal > 0) controller.close()
    }
    LaunchedEffect(state.backgroundAnimationEnabled) {
        controller.setMotionEnabled(state.backgroundAnimationEnabled)
    }

    val pinnedApps = remember(state.apps, state.pinnedKeys) {
        state.pinnedKeys.mapNotNull { key -> state.apps.firstOrNull { it.key == key } }
    }
    val dockApps = pinnedApps.take(4)
    val homeApps = pinnedApps.drop(4)
    val homePageCount = maxOf(1, (homeApps.size + 11) / 12)
    val homePagerState = rememberPagerState(pageCount = { homePageCount })
    val drawerApps = remember(state.apps, pinnedApps, appQuery, showAllApps) {
        val source = if (appQuery.isBlank() && !showAllApps) pinnedApps else state.apps
        AppSearch.filter(appQuery, source)
    }

    val drawerVisible by remember { derivedStateOf { controller.progress > 0.002f } }
    BackHandler(
        enabled = showFileExplorer || showSettings || showQuickPanel || drawerVisible || appQuery.isNotEmpty()
    ) {
        when {
            showFileExplorer -> {
                if (fileExplorerState.breadcrumbs.size <= 1 || !fileExplorerViewModel.navigateUp()) {
                    showFileExplorer = false
                }
            }
            showSettings -> showSettings = false
            showQuickPanel -> showQuickPanel = false
            appQuery.isNotEmpty() -> appQuery = ""
            else -> controller.close()
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val heightPx = constraints.maxHeight.toFloat()
        val wideLayout = when (state.layoutMode) {
            com.aero.launcher.LauncherLayoutMode.Auto -> maxWidth >= 600.dp
            com.aero.launcher.LauncherLayoutMode.Mobile -> false
            com.aero.launcher.LauncherLayoutMode.Desktop -> true
        }

        AeroBackground(
            blurRadius = { controller.progress.coerceIn(0f, 1f) * 18f },
            isActive = backgroundActive &&
                state.backgroundAnimationEnabled &&
                !drawerVisible &&
                !showQuickPanel &&
                !showSettings &&
                !showFileExplorer
        )

        val homeDragState = rememberDraggableState { delta -> controller.dragBy(-delta / heightPx) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = controller.progress.coerceIn(0f, 1f)
                    alpha = 1f - p
                    scaleX = 1f - 0.05f * p
                    scaleY = 1f - 0.05f * p
                }
                .draggable(
                    state = homeDragState,
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocity -> controller.settle(-velocity / heightPx) }
                )
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            ClockCard(
                modifier = Modifier.fillMaxWidth(),
                motionEnabled = state.backgroundAnimationEnabled
            )
            state.errorMessage?.let { message ->
                Text(
                    text = message,
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.labelSmall.copy(color = Color.White)
                )
            }

            Spacer(Modifier.height(20.dp))

            if (homeApps.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(
                            if (state.isLoading) com.aero.launcher.R.string.loading_apps
                            else com.aero.launcher.R.string.no_pinned_apps
                        ),
                        modifier = Modifier
                            .glassPanel(RoundedCornerShape(18.dp), alpha = 0.72f, elevation = 0.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyLarge.copy(color = Color(0xFF002433))
                    )
                }
            } else {
                HorizontalPager(
                    state = homePagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) { page ->
                    val pageApps = homeApps.drop(page * 12).take(12)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (wideLayout) 6 else 4),
                        modifier = Modifier.fillMaxSize(),
                        userScrollEnabled = false,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        items(pageApps, key = { it.key }) { app ->
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                BubbleIcon(
                                    app = app,
                                    onClick = { viewModel.launch(app) },
                                    onLongClick = { viewModel.setPinned(app, false) },
                                    motionEnabled = state.backgroundAnimationEnabled,
                                    onIconError = viewModel::reportIconError
                                )
                            }
                        }
                    }
                }
            }
            if (homePageCount > 1) {
                Text(
                    text = stringResource(
                        com.aero.launcher.R.string.page_indicator,
                        homePagerState.currentPage + 1,
                        homePageCount
                    ),
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .glassPanel(RoundedCornerShape(16.dp), alpha = 0.72f, elevation = 0.dp)
                        .padding(top = 4.dp),
                    style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFF002433))
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) { detectTapGestures { controller.open() } }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .width(40.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White.copy(alpha = 0.65f))
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .glassPanel(
                        RoundedCornerShape(AeroTheme.shapes.taskbar),
                        alpha = AeroTheme.materials.liquidGlassAlpha
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StartMenuButton(onClick = { controller.open() })
                if (wideLayout) {
                    TaskbarToolButton(
                        label = stringResource(com.aero.launcher.R.string.file_explorer_title),
                        glyph = "▤",
                        onClick = { showFileExplorer = true }
                    )
                    TaskbarToolButton(
                        label = stringResource(com.aero.launcher.R.string.search_apps),
                        glyph = "⌕",
                        onClick = {
                            appQuery = ""
                            showAllApps = true
                            controller.open()
                        }
                    )
                    Spacer(Modifier.weight(1f))
                }
                dockApps.take(if (wideLayout) 4 else 2).forEach { app ->
                    BubbleIcon(
                        app = app,
                        size = 48.dp,
                        showLabel = false,
                        onClick = { viewModel.launch(app) },
                        motionEnabled = state.backgroundAnimationEnabled,
                        onIconError = viewModel::reportIconError
                    )
                }
                Spacer(Modifier.weight(1f))
                TaskbarToolButton(
                    label = stringResource(com.aero.launcher.R.string.quick_settings),
                    glyph = "•••",
                    onClick = { showQuickPanel = true }
                )
                TaskbarClock()
            }
        }

        if (showQuickPanel) {
            QuickSettingsPanel(
                onDismiss = { showQuickPanel = false },
                onInternet = {
                    showQuickPanel = false
                    openSystemPanel(context, viewModel, internet = true)
                },
                onDisplay = {
                    showQuickPanel = false
                    openSystemPanel(context, viewModel, internet = false)
                },
                onSettings = {
                    showQuickPanel = false
                    showSettings = true
                }
            )
        }

        if (drawerVisible) {
            val connection = remember(heightPx) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        val y = available.y
                        return if (source == NestedScrollSource.UserInput && y < 0f && controller.progress < 1f) {
                            controller.dragBy(-y / heightPx)
                            Offset(0f, y)
                        } else Offset.Zero
                    }

                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset {
                        val y = available.y
                        return if (source == NestedScrollSource.UserInput && y > 0f && controller.progress > 0f) {
                            controller.dragBy(-y / heightPx)
                            Offset(0f, y)
                        } else Offset.Zero
                    }

                    override suspend fun onPreFling(available: Velocity): Velocity = settleIfNeeded(available)

                    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
                        settleIfNeeded(available)

                    private fun settleIfNeeded(v: Velocity): Velocity {
                        val p = controller.progress
                        return if (p > 0f && p < 1f && !controller.animating) {
                            controller.settle(-v.y / heightPx)
                            v
                        } else Velocity.Zero
                    }
                }
            }
            val drawerDragState = rememberDraggableState { delta -> controller.dragBy(-delta / heightPx) }

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = if (wideLayout) Alignment.Center else Alignment.BottomCenter
            ) {
                Box(
                modifier = Modifier
                    .fillMaxWidth(if (wideLayout) 0.78f else 1f)
                    .widthIn(max = 720.dp)
                    .fillMaxHeight(if (wideLayout) 0.86f else 1f)
                    .graphicsLayer {
                        val p = controller.progress
                        translationY = (1f - p).coerceAtLeast(0f) * size.height
                        scaleY = if (p > 1f) 1f + (p - 1f) * 0.5f else 1f
                        transformOrigin = if (wideLayout) {
                            TransformOrigin.Center
                        } else {
                            TransformOrigin(0.5f, 1f)
                        }
                    }
                    .glassPanel(
                        shape = if (wideLayout) {
                            RoundedCornerShape(AeroTheme.shapes.startMenu)
                        } else {
                            RoundedCornerShape(
                                topStart = AeroTheme.shapes.startMenu,
                                topEnd = AeroTheme.shapes.startMenu
                            )
                        },
                        alpha = AeroTheme.materials.acrylicAlpha,
                        elevation = 0.dp
                    )
                    .nestedScroll(connection)
                    .draggable(
                        state = drawerDragState,
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity -> controller.settle(-velocity / heightPx) }
                    )
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp, bottom = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier
                                .width(44.dp)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color.White.copy(alpha = 0.7f))
                        )
                    }
                    Row(
                        modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    )
                    {
                        Text(
                                text = stringResource(com.aero.launcher.R.string.start),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = Color(0xFF002433),
                                    shadow = Shadow(AeroDeep.copy(alpha = 0.5f), Offset(0f, 2f), 6f)
                                )
                        )
                        Text(
                                text = stringResource(
                                    com.aero.launcher.R.string.app_count,
                                    state.apps.size
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color(0xFF002433).copy(alpha = 0.78f)
                                )
                        )
                    }
                    AppSearchField(
                        query = appQuery,
                        onQueryChange = { appQuery = it },
                        modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp)
                    )
                    Row(
                        modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                                text = when {
                                    appQuery.isNotBlank() -> stringResource(
                                        com.aero.launcher.R.string.results
                                    )
                                    showAllApps -> stringResource(com.aero.launcher.R.string.all_apps)
                                    else -> stringResource(com.aero.launcher.R.string.pinned)
                                },
                                style = MaterialTheme.typography.titleMedium.copy(color = Color(0xFF002433))
                        )
                        Text(
                                text = stringResource(
                                    if (showAllApps) com.aero.launcher.R.string.pinned
                                    else com.aero.launcher.R.string.all_apps
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable {
                                        showAllApps = !showAllApps
                                        appQuery = ""
                                    }
                                    .background(Color.White.copy(alpha = 0.18f))
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFF002433))
                        )
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 78.dp),
                        modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        contentPadding = PaddingValues(
                            top = 16.dp,
                                bottom = 12.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        items(drawerApps, key = { it.key }) { app ->
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                BubbleIcon(app = app, onClick = {
                                        viewModel.launch(app)
                                    controller.close()
                                    }, onLongClick = {
                                        viewModel.setPinned(app, app.key !in state.pinnedKeys)
                                    }, motionEnabled = state.backgroundAnimationEnabled,
                                    onIconError = viewModel::reportIconError)
                            }
                        }
                    }
                    if (drawerApps.isEmpty() && !state.isLoading) {
                        Text(
                            text = stringResource(com.aero.launcher.R.string.no_apps_found),
                            modifier = Modifier.padding(vertical = 12.dp),
                            style = MaterialTheme.typography.bodyLarge.copy(color = Color(0xFF002433))
                        )
                    }
                    Row(
                        modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp + navBottom),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        SystemPanelButton(stringResource(com.aero.launcher.R.string.internet)) {
                                openSystemPanel(context, viewModel, internet = true)
                        }
                        SystemPanelButton(stringResource(com.aero.launcher.R.string.display)) {
                                openSystemPanel(context, viewModel, internet = false)
                        }
                        SystemPanelButton(
                                stringResource(
                                    if (state.backgroundAnimationEnabled) {
                                        com.aero.launcher.R.string.motion_on
                                    } else {
                                        com.aero.launcher.R.string.motion_off
                                    }
                                ),
                                checked = state.backgroundAnimationEnabled
                        ) {
                                viewModel.setBackgroundAnimationEnabled(!state.backgroundAnimationEnabled)
                        }
                        SystemPanelButton(stringResource(com.aero.launcher.R.string.settings)) {
                            controller.close()
                            showSettings = true
                        }
                    }
                    SystemPanelButton(
                        stringResource(com.aero.launcher.R.string.file_explorer_title)
                    ) {
                        controller.close()
                        showFileExplorer = true
                    }

                }
                }
            }
        }
        if (showSettings) {
            SettingsWindow(
                onDismiss = { showSettings = false },
                motionEnabled = state.backgroundAnimationEnabled,
                layoutMode = state.layoutMode,
                onMotionChanged = viewModel::setBackgroundAnimationEnabled,
                onLayoutModeChanged = viewModel::setLayoutMode,
                onOpenSystemPanel = { internet ->
                    openSystemPanel(context, viewModel, internet)
                },
                onOpenSystemSettings = { openSystemSettings(context, viewModel) },
                onOpenFileExplorer = {
                    showSettings = false
                    showFileExplorer = true
                }
            )
        }

        if (showFileExplorer) {
            FileExplorerWindow(
                viewModel = fileExplorerViewModel,
                onDismiss = { showFileExplorer = false }
            )
        }
    }
}

@Composable
private fun StartMenuButton(onClick: () -> Unit) {
    val label = stringResource(com.aero.launcher.R.string.open_start)
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .background(Color.White.copy(alpha = 0.58f))
            .semantics {
                contentDescription = label
                role = Role.Button
            },
        contentAlignment = Alignment.Center
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                StartTile()
                StartTile()
            }
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                StartTile()
                StartTile()
            }
        }
    }
}

@Composable
private fun TaskbarToolButton(label: String, glyph: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = label
                role = Role.Button
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = glyph,
            style = MaterialTheme.typography.titleMedium.copy(color = AeroDeep)
        )
    }
}

@Composable
private fun TaskbarClock() {
    val context = LocalContext.current
    val now by produceState(initialValue = LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    Column(
        modifier = Modifier.padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.End
    ) {
        Text(
            text = now.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault())),
            style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFF002433))
        )
        Text(
            text = now.format(DateTimeFormatter.ofPattern("d/M/yy", Locale.getDefault())),
            style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFF002433))
        )
    }
}

@Composable
private fun StartTile() {
    Box(
        Modifier
            .size(8.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(Color(0xFF002433))
    )
}

@Composable
private fun AppSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .glassPanel(RoundedCornerShape(22.dp), alpha = 0.24f, elevation = 2.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "⌕",
            style = MaterialTheme.typography.titleMedium.copy(color = Color(0xFF002433))
        )
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color(0xFF002433)),
            cursorBrush = SolidColor(Color(0xFF002433)),
            decorationBox = { innerTextField ->
                Box {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(com.aero.launcher.R.string.search_apps),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = Color(0xFF002433).copy(alpha = 0.72f)
                            )
                        )
                    }
                    innerTextField()
                }
            }
        )
        if (query.isNotEmpty()) {
            val clearLabel = stringResource(com.aero.launcher.R.string.clear_search)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable { onQueryChange("") }
                    .semantics {
                        contentDescription = clearLabel
                        role = Role.Button
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "×",
                    style = MaterialTheme.typography.titleMedium.copy(color = Color(0xFF002433))
                )
            }
        }
    }
}

@Composable
private fun SystemPanelButton(label: String, checked: Boolean? = null, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .then(
                if (checked == null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier.toggleable(
                        value = checked,
                        role = Role.Switch,
                        onValueChange = { onClick() }
                    )
                }
            )
            .background(Color.White.copy(alpha = 0.72f))
            .heightIn(min = 48.dp)
            .semantics {
                contentDescription = label
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFF002433))
        )
    }
}

private fun openSystemPanel(
    context: android.content.Context,
    viewModel: LauncherViewModel,
    internet: Boolean
) {
    val intent = if (internet && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
    } else if (internet) {
        Intent(Settings.ACTION_WIFI_SETTINGS)
    } else {
        Intent(Settings.ACTION_DISPLAY_SETTINGS)
    }
    try {
        context.startActivity(intent)
    } catch (error: ActivityNotFoundException) {
        viewModel.reportSystemActionError()
    } catch (error: SecurityException) {
        viewModel.reportSystemActionError()
    }
}

private fun openSystemSettings(context: android.content.Context, viewModel: LauncherViewModel) {
    try {
        context.startActivity(Intent(Settings.ACTION_SETTINGS))
    } catch (error: ActivityNotFoundException) {
        viewModel.reportSystemActionError()
    } catch (error: SecurityException) {
        viewModel.reportSystemActionError()
    }
}

private enum class SettingsSection {
    Personalization,
    System,
    Language
}

@Composable
private fun SettingsWindow(
    onDismiss: () -> Unit,
    motionEnabled: Boolean,
    layoutMode: com.aero.launcher.LauncherLayoutMode,
    onMotionChanged: (Boolean) -> Unit,
    onLayoutModeChanged: (com.aero.launcher.LauncherLayoutMode) -> Unit,
    onOpenSystemPanel: (Boolean) -> Unit,
    onOpenSystemSettings: () -> Unit,
    onOpenFileExplorer: () -> Unit
) {
    val context = LocalContext.current
    var section by remember { mutableStateOf(SettingsSection.Personalization) }
    val languageTag = AeroLocaleManager.currentLanguageTag(context)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wideLayout = maxWidth >= 600.dp
        val panelModifier = if (wideLayout) {
            Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 920.dp)
                .heightIn(max = 700.dp)
        } else {
            Modifier
                .fillMaxSize()
                .padding(8.dp)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f)),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = panelModifier
                    .glassPanel(
                        shape = RoundedCornerShape(AeroTheme.shapes.window),
                        alpha = 0.92f,
                        elevation = 20.dp
                    )
                    .padding(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .width(if (wideLayout) 220.dp else 128.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.74f),
                                    AeroFoam.copy(alpha = 0.62f)
                                )
                            )
                        )
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(com.aero.launcher.R.string.settings_title),
                        style = MaterialTheme.typography.titleMedium.copy(color = AeroDeep)
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingsNavItem(
                        label = stringResource(com.aero.launcher.R.string.settings_personalization),
                        selected = section == SettingsSection.Personalization
                    ) { section = SettingsSection.Personalization }
                    SettingsNavItem(
                        label = stringResource(com.aero.launcher.R.string.settings_system),
                        selected = section == SettingsSection.System
                    ) { section = SettingsSection.System }
                    SettingsNavItem(
                        label = stringResource(com.aero.launcher.R.string.settings_language),
                        selected = section == SettingsSection.Language
                    ) { section = SettingsSection.Language }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(start = 18.dp, top = 4.dp, end = 8.dp, bottom = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = when (section) {
                                SettingsSection.Personalization ->
                                    stringResource(com.aero.launcher.R.string.settings_personalization)
                                SettingsSection.System ->
                                    stringResource(com.aero.launcher.R.string.settings_system)
                                SettingsSection.Language ->
                                    stringResource(com.aero.launcher.R.string.settings_language)
                            },
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium.copy(color = AeroDeep)
                        )
                        Text(
                            text = "×",
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onDismiss)
                                .semantics {
                                    contentDescription = context.getString(
                                        com.aero.launcher.R.string.close_settings
                                    )
                                    role = Role.Button
                                },
                            style = MaterialTheme.typography.titleMedium.copy(color = AeroDeep)
                        )
                    }
                    Spacer(Modifier.height(18.dp))

                    when (section) {
                        SettingsSection.Personalization -> {
                            Text(
                                text = stringResource(com.aero.launcher.R.string.settings_look),
                                style = MaterialTheme.typography.titleMedium.copy(color = AeroDeep)
                            )
                            Spacer(Modifier.height(18.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .toggleable(
                                        value = motionEnabled,
                                        role = Role.Switch,
                                        onValueChange = onMotionChanged
                                    )
                                    .background(Color.White.copy(alpha = 0.62f))
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(
                                        com.aero.launcher.R.string.settings_motion
                                    ),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyLarge.copy(color = AeroDeep)
                                )
                                Text(
                                    text = if (motionEnabled) "●" else "○",
                                    style = MaterialTheme.typography.titleMedium.copy(color = AeroDeep)
                                )
                            }
                        }

                        SettingsSection.System -> {
                            Text(
                                text = stringResource(
                                    com.aero.launcher.R.string.settings_system_description
                                ),
                                style = MaterialTheme.typography.bodyMedium.copy(color = AeroDeep)
                            )
                            Spacer(Modifier.height(18.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SystemPanelButton(
                                    stringResource(com.aero.launcher.R.string.internet),
                                    onClick = { onOpenSystemPanel(true) }
                                )
                                SystemPanelButton(
                                    stringResource(com.aero.launcher.R.string.display),
                                    onClick = { onOpenSystemPanel(false) }
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            SystemPanelButton(
                                stringResource(com.aero.launcher.R.string.open_system_settings),
                                onClick = onOpenSystemSettings
                            )
                            Spacer(Modifier.height(8.dp))
                            SystemPanelButton(
                                stringResource(com.aero.launcher.R.string.file_explorer_title),
                                onClick = onOpenFileExplorer
                            )
                            Spacer(Modifier.height(18.dp))
                            Text(
                                text = stringResource(
                                    com.aero.launcher.R.string.settings_layout_mode
                                ),
                                style = MaterialTheme.typography.titleMedium.copy(color = AeroDeep)
                            )
                            SettingsChoiceOption(
                                label = stringResource(com.aero.launcher.R.string.layout_auto),
                                selected = layoutMode == com.aero.launcher.LauncherLayoutMode.Auto
                            ) {
                                onLayoutModeChanged(com.aero.launcher.LauncherLayoutMode.Auto)
                            }
                            SettingsChoiceOption(
                                label = stringResource(com.aero.launcher.R.string.layout_mobile),
                                selected = layoutMode == com.aero.launcher.LauncherLayoutMode.Mobile
                            ) {
                                onLayoutModeChanged(com.aero.launcher.LauncherLayoutMode.Mobile)
                            }
                            SettingsChoiceOption(
                                label = stringResource(com.aero.launcher.R.string.layout_desktop),
                                selected = layoutMode == com.aero.launcher.LauncherLayoutMode.Desktop
                            ) {
                                onLayoutModeChanged(com.aero.launcher.LauncherLayoutMode.Desktop)
                            }
                        }

                        SettingsSection.Language -> {
                            Text(
                                text = stringResource(
                                    com.aero.launcher.R.string.settings_language_description
                                ),
                                style = MaterialTheme.typography.bodyMedium.copy(color = AeroDeep)
                            )
                            Spacer(Modifier.height(18.dp))
                            SettingsChoiceOption(
                                label = stringResource(
                                    com.aero.launcher.R.string.language_system
                                ),
                                selected = languageTag.isBlank()
                            ) { AeroLocaleManager.setLanguage(context, "") }
                            SettingsChoiceOption(
                                label = stringResource(
                                    com.aero.launcher.R.string.language_english
                                ),
                                selected = languageTag.startsWith("en", ignoreCase = true)
                            ) { AeroLocaleManager.setLanguage(context, "en") }
                            SettingsChoiceOption(
                                label = stringResource(
                                    com.aero.launcher.R.string.language_spanish
                                ),
                                selected = languageTag.startsWith("es", ignoreCase = true)
                            ) { AeroLocaleManager.setLanguage(context, "es") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsNavItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .background(
                if (selected) AeroSky.copy(alpha = 0.22f) else Color.Transparent
            )
            .padding(horizontal = 12.dp, vertical = 14.dp),
        style = MaterialTheme.typography.labelSmall.copy(color = AeroDeep)
    )
}

@Composable
private fun SettingsChoiceOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .background(
                if (selected) AeroSky.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.58f)
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge.copy(color = AeroDeep)
        )
        if (selected) {
            Text("✓", style = MaterialTheme.typography.titleMedium.copy(color = AeroDeep))
        }
    }
}

@Composable
private fun QuickSettingsPanel(
    onDismiss: () -> Unit,
    onInternet: () -> Unit,
    onDisplay: () -> Unit,
    onSettings: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.16f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .fillMaxWidth(if (maxWidth < 480.dp) 0.94f else 0.52f)
                .widthIn(max = 420.dp)
                .glassPanel(
                    shape = RoundedCornerShape(28.dp),
                    alpha = 0.90f,
                    elevation = 18.dp
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(com.aero.launcher.R.string.quick_settings),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium.copy(color = AeroDeep)
                )
                TaskbarToolButton(
                    label = stringResource(com.aero.launcher.R.string.close_settings),
                    glyph = "×",
                    onClick = onDismiss
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SystemPanelButton(
                    stringResource(com.aero.launcher.R.string.internet),
                    onClick = onInternet
                )
                SystemPanelButton(
                    stringResource(com.aero.launcher.R.string.display),
                    onClick = onDisplay
                )
            }
            SystemPanelButton(
                stringResource(com.aero.launcher.R.string.settings),
                onClick = onSettings
            )
            Text(
                text = stringResource(com.aero.launcher.R.string.quick_settings_note),
                style = MaterialTheme.typography.labelSmall.copy(color = AeroDeep)
            )
        }
    }
}

@Composable
private fun ClockCard(modifier: Modifier = Modifier, motionEnabled: Boolean = true) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }

    val now by produceState(initialValue = LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }

    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    val time = remember(now.hour, now.minute, pattern) {
        now.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
    }
    val today = now.toLocalDate()
    val date = remember(today) {
        now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))
    }
    val week = remember(today) { today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) }
    val dayOfYear = today.dayOfYear
    val yearLength = remember(today.year) { Year.of(today.year).length() }

    Column(
        modifier = modifier
            .animateContentSize(
                animationSpec = if (motionEnabled) {
                    spring(
                        dampingRatio = AeroTheme.motion.drawerDampingRatio,
                        stiffness = AeroTheme.motion.drawerStiffness
                    )
                } else {
                    snap()
                }
            )
            .glassPanel(RoundedCornerShape(32.dp), alpha = 0.24f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { expanded = !expanded }
            .padding(horizontal = 24.dp, vertical = 18.dp)
    ) {
        Text(
            text = time,
            style = MaterialTheme.typography.displayLarge.copy(
                brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFD6F4FF))),
                fontFeatureSettings = "tnum",
                shadow = Shadow(AeroDeep.copy(alpha = 0.40f), Offset(0f, 4f), 12f)
            )
        )
        Text(
            text = date,
            style = MaterialTheme.typography.titleMedium.copy(
                color = Color.White.copy(alpha = 0.92f),
                shadow = Shadow(AeroDeep.copy(alpha = 0.40f), Offset(0f, 2f), 6f)
            )
        )
        if (expanded) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(com.aero.launcher.R.string.week, week, dayOfYear, yearLength),
                style = MaterialTheme.typography.titleMedium.copy(
                    color = Color.White.copy(alpha = 0.88f)
                )
            )
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.White.copy(alpha = 0.25f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(dayOfYear / yearLength.toFloat())
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(5.dp))
                        .background(Brush.horizontalGradient(listOf(AeroAqua, AeroSky)))
                )
            }
        }
    }
}