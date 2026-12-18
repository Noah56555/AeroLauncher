package com.aero.launcher.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.aero.launcher.AppInfo
import com.aero.launcher.AppRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.Year
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.util.Locale

@Stable
private class DrawerController(private val scope: CoroutineScope) {
    var progress by mutableFloatStateOf(0f)
        private set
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

    private fun animateTo(target: Float, velocity: Float) {
        job?.cancel()
        job = scope.launch {
            animate(
                initialValue = progress,
                targetValue = target,
                initialVelocity = velocity,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                )
            ) { value, _ -> progress = value }
        }
    }
}

@Composable
fun LauncherScreen(homeSignal: Int = 0) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember { DrawerController(scope) }

    var apps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var dockPackages by remember { mutableStateOf<List<String>>(emptyList()) }
    var reloadTick by remember { mutableIntStateOf(0) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                reloadTick++
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    LaunchedEffect(reloadTick) {
        val loaded = withContext(Dispatchers.Default) {
            AppRepository.loadApps(context) to AppRepository.dockPackages(context)
        }
        apps = loaded.first
        dockPackages = loaded.second
    }

    LaunchedEffect(homeSignal) {
        if (homeSignal > 0) controller.close()
    }

    val dockApps = remember(apps, dockPackages) {
        val preferred = dockPackages
            .mapNotNull { pkg -> apps.firstOrNull { it.packageName == pkg } }
            .take(4)
        if (preferred.size >= 4) preferred
        else preferred + apps.filter { a -> preferred.none { it.key == a.key } }.take(4 - preferred.size)
    }
    val homeApps = remember(apps, dockApps) {
        apps.filter { a -> dockApps.none { it.key == a.key } }.take(12)
    }

    val drawerVisible by remember { derivedStateOf { controller.progress > 0.002f } }
    BackHandler(enabled = true) {
        if (drawerVisible) controller.close()
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val heightPx = constraints.maxHeight.toFloat()

        AeroBackground(
            blurRadius = { controller.progress.coerceIn(0f, 1f) * 18f }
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
            ClockCard(Modifier.fillMaxWidth())
            Spacer(Modifier.height(20.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                userScrollEnabled = false,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                items(homeApps, key = { it.key }) { app ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        BubbleIcon(app = app, onClick = { AppRepository.launch(context, app) })
                    }
                }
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
                    .glassPanel(RoundedCornerShape(32.dp), alpha = 0.26f)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                dockApps.forEach { app ->
                    BubbleIcon(
                        app = app,
                        size = 60.dp,
                        showLabel = false,
                        onClick = { AppRepository.launch(context, app) }
                    )
                }
            }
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
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = controller.progress
                        translationY = (1f - p).coerceAtLeast(0f) * size.height
                        scaleY = if (p > 1f) 1f + (p - 1f) * 0.5f else 1f
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .glassPanel(
                        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
                        alpha = 0.30f,
                        elevation = 0.dp
                    )
                    .nestedScroll(connection)
                    .draggable(
                        state = drawerDragState,
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity -> controller.settle(-velocity / heightPx) }
                    )
            ) {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp, bottom = 8.dp),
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
                    Text(
                        text = "Apps",
                        modifier = Modifier.padding(horizontal = 28.dp),
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = Color.White,
                            shadow = Shadow(AeroDeep.copy(alpha = 0.5f), Offset(0f, 2f), 6f)
                        )
                    )
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 16.dp,
                            bottom = 24.dp + navBottom
                        ),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        items(apps, key = { it.key }) { app ->
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                BubbleIcon(app = app, onClick = {
                                    AppRepository.launch(context, app)
                                    controller.close()
                                })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClockCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }

    val now by produceState(initialValue = LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(1000L - System.currentTimeMillis() % 1000L)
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
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                )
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
                text = "Week $week · Day $dayOfYear of $yearLength",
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