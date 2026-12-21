package com.logcatviewer.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.logcatviewer.mobile.core.CrashSummary
import com.logcatviewer.mobile.core.LEVEL_ORDER
import com.logcatviewer.mobile.core.LogEntry
import com.logcatviewer.mobile.core.formatEntry
import com.logcatviewer.mobile.service.LogSession
import com.logcatviewer.mobile.ui.theme.Accent
import com.logcatviewer.mobile.ui.theme.Amber
import com.logcatviewer.mobile.ui.theme.Bg
import com.logcatviewer.mobile.ui.theme.BgAlt
import com.logcatviewer.mobile.ui.theme.Border
import com.logcatviewer.mobile.ui.theme.BorderStrong
import com.logcatviewer.mobile.ui.theme.Card
import com.logcatviewer.mobile.ui.theme.CardAlt
import com.logcatviewer.mobile.ui.theme.Continuation
import com.logcatviewer.mobile.ui.theme.CrashBg
import com.logcatviewer.mobile.ui.theme.CrashStartBg
import com.logcatviewer.mobile.ui.theme.CrashText
import com.logcatviewer.mobile.ui.theme.Green
import com.logcatviewer.mobile.ui.theme.Input
import com.logcatviewer.mobile.ui.theme.Muted
import com.logcatviewer.mobile.ui.theme.MutedDim
import com.logcatviewer.mobile.ui.theme.Purple
import com.logcatviewer.mobile.ui.theme.Red
import com.logcatviewer.mobile.ui.theme.TextPrimary
import com.logcatviewer.mobile.ui.theme.levelColor
import kotlinx.coroutines.flow.collectLatest

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LogcatScreen(
    vm: LogcatViewModel,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onExportVisible: () -> Unit,
    onExportFull: () -> Unit,
    onRecord: () -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val live = vm.stats.state == LogSession.State.LIVE ||
        vm.stats.state == LogSession.State.PAUSED ||
        vm.stats.state == LogSession.State.STARTING ||
        vm.stats.state == LogSession.State.RECONNECTING

    LaunchedEffect(vm.scrollToBottomTick, vm.follow, vm.rows.size) {
        if (vm.follow && vm.rows.isNotEmpty()) {
            listState.scrollToItem(vm.rows.lastIndex)
        }
    }
    LaunchedEffect(vm.scrollTarget) {
        val target = vm.scrollTarget ?: return@LaunchedEffect
        if (target in vm.rows.indices) {
            vm.stopFollowing()
            listState.animateScrollToItem(target)
            vm.consumeScrollTarget()
        } else {
            vm.consumeScrollTarget()
        }
    }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) vm.stopFollowing()
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.canScrollForward }.collectLatest { canScrollForward ->
            if (!canScrollForward && !vm.follow) vm.startFollowing()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        Scaffold(
            containerColor = Bg,
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg),
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LogoBadge(34)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        "Logcat Viewer",
                                        color = TextPrimary,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                    Text(
                                        subtitle(vm),
                                        color = Muted,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(onClick = { if (live) onStop() else onStart() }) {
                                Icon(
                                    if (live) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = if (live) "Stop stream" else "Start stream",
                                    tint = if (live) Red else Green,
                                )
                            }
                            if (live) {
                                IconButton(onClick = vm::togglePause) {
                                    Icon(
                                        if (vm.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                        contentDescription = if (vm.paused) "Resume view" else "Pause view",
                                        tint = if (vm.paused) Amber else TextPrimary,
                                    )
                                }
                            }
                            if (!wide) {
                                IconButton(onClick = vm::openCrashPanel) {
                                    BadgedBox(
                                        badge = {
                                            if (vm.stats.crashCount > 0) {
                                                Badge(containerColor = Red) {
                                                    Text(
                                                        if (vm.stats.crashCount > 99) "99+"
                                                        else vm.stats.crashCount.toString(),
                                                    )
                                                }
                                            }
                                        },
                                    ) {
                                        Icon(
                                            Icons.Rounded.BugReport,
                                            contentDescription = "Crash inspector",
                                            tint = if (vm.stats.crashCount > 0) CrashText else TextPrimary,
                                        )
                                    }
                                }
                            }
                            Box {
                                IconButton(onClick = { showMenu = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "More")
                                }
                                DropdownMenu(
                                    expanded = showMenu,
                                    onDismissRequest = { showMenu = false },
                                    containerColor = Card,
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (vm.stats.recording) "Stop recording"
                                                else "Record filtered log",
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Flag, contentDescription = null)
                                        },
                                        onClick = {
                                            showMenu = false
                                            onRecord()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Export visible log…") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Download, contentDescription = null)
                                        },
                                        onClick = {
                                            showMenu = false
                                            onExportVisible()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Export full buffer…") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Download, contentDescription = null)
                                        },
                                        onClick = {
                                            showMenu = false
                                            onExportFull()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Copy visible log") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                                        },
                                        onClick = {
                                            showMenu = false
                                            vm.copyVisibleLog()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Clear local buffer") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null)
                                        },
                                        onClick = {
                                            showMenu = false
                                            vm.clearLogs()
                                        },
                                    )
                                    HorizontalDivider(color = Border)
                                    DropdownMenuItem(
                                        text = { Text(if (live) "Stop stream" else "Start stream") },
                                        leadingIcon = {
                                            Icon(
                                                if (live) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            if (live) onStop() else onStart()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Settings") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Settings, contentDescription = null)
                                        },
                                        onClick = {
                                            showMenu = false
                                            vm.openSettings()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("About") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Info, contentDescription = null)
                                        },
                                        onClick = {
                                            showMenu = false
                                            vm.openAbout()
                                        },
                                    )
                                }
                            }
                        },
                    )
                    FilterBar(
                        vm = vm,
                        live = live,
                        onStart = onStart,
                        onRecord = onRecord,
                    )
                }
            },
            bottomBar = { StatusBar(vm, shownLines = vm.rows.size) },
            floatingActionButton = {
                if (!vm.follow && vm.rows.isNotEmpty()) {
                    ExtendedFloatingActionButton(
                        onClick = vm::jumpToLive,
                        icon = { Icon(Icons.Rounded.ArrowDownward, contentDescription = null) },
                        text = { Text("Jump to live") },
                        containerColor = Accent,
                        contentColor = Color.White,
                    )
                }
            },
        ) { padding ->
            Row(Modifier.padding(padding)) {
                Box(Modifier.weight(1f)) {
                    if (vm.rows.isEmpty()) {
                        EmptyState(vm = vm, live = live, onStart = onStart)
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Bg),
                            contentPadding = PaddingValues(bottom = 8.dp),
                        ) {
                            items(items = vm.rows, key = { it.key }) { row ->
                                LogLineItem(
                                    row = row,
                                    fontSize = vm.settings.fontSize,
                                    highlighted = vm.highlightSeq == row.entry.seq,
                                    onLongClick = { vm.openContextMenu(row.entry) },
                                )
                            }
                        }
                    }
                }
                if (wide) {
                    VerticalDivider(color = Border)
                    CrashSidePanel(vm)
                }
            }
        }

        if (!wide && vm.showCrashes) {
            CrashSheet(vm)
        }
        if (vm.showFilters) {
            FilterSheet(vm)
        }
        if (vm.contextEntry != null) {
            EntryContextSheet(vm)
        }
    }
}

private fun subtitle(vm: LogcatViewModel): String =
    "elitemods.org  ·  ${vm.stats.device.label}"

@Composable
fun LogoBadge(size: Int) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.28f).dp))
            .background(Color(0xFF152238)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            ">_",
            color = Color(0xFF6CB6FF),
            fontSize = (size * 0.38f).sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun FilterBar(
    vm: LogcatViewModel,
    live: Boolean,
    onStart: () -> Unit,
    onRecord: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Bg)
            .padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchField(
                value = vm.searchText,
                onValueChange = vm::onSearchChanged,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            FilterButton(
                active = vm.includeTags.isNotBlank() ||
                    vm.excludeTags.isNotBlank() ||
                    vm.crashOnly ||
                    vm.pidFilter != null,
                onClick = vm::openFilters,
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (level in LEVEL_ORDER) {
                LevelChip(
                    level = level,
                    selected = level in vm.levels,
                    onClick = { vm.toggleLevel(level) },
                )
            }
            VerticalDivider(
                modifier = Modifier.height(22.dp),
                color = BorderStrong,
            )
            AssistChip(
                onClick = vm::openPackagePicker,
                label = {
                    Text(
                        appChipLabel(vm),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 12.sp,
                    )
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Apps, contentDescription = null, Modifier.size(16.dp))
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = Card,
                    labelColor = TextPrimary,
                    leadingIconContentColor = Muted,
                ),
                border = AssistChipDefaults.assistChipBorder(
                    enabled = true,
                    borderColor = BorderStrong,
                ),
            )
            if (vm.pidFilter != null) {
                AssistChip(
                    onClick = vm::clearPidFilter,
                    label = { Text("PID ${vm.pidFilter}", fontSize = 12.sp) },
                    trailingIcon = {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear PID", Modifier.size(15.dp))
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = Color(0x332F6FED),
                        labelColor = Color(0xFF9CC0FF),
                        trailingIconContentColor = Color(0xFF9CC0FF),
                    ),
                    border = AssistChipDefaults.assistChipBorder(
                        enabled = true,
                        borderColor = Accent,
                    ),
                )
            }
            FilterChip(
                selected = vm.crashOnly,
                onClick = { vm.onCrashOnlyChanged(!vm.crashOnly) },
                label = { Text("Crashes", fontSize = 12.sp) },
                leadingIcon = {
                    Icon(Icons.Rounded.BugReport, contentDescription = null, Modifier.size(16.dp))
                },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = Card,
                    labelColor = TextPrimary,
                    iconColor = Muted,
                    selectedContainerColor = Color(0x33FF6B6B),
                    selectedLabelColor = CrashText,
                    selectedLeadingIconColor = CrashText,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = vm.crashOnly,
                    borderColor = BorderStrong,
                    selectedBorderColor = Red,
                ),
            )
            if (vm.includeTags.isNotBlank() || vm.excludeTags.isNotBlank()) {
                AssistChip(
                    onClick = vm::openFilters,
                    label = { Text("Tags", fontSize = 12.sp) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = Color(0x223B82F6),
                        labelColor = Color(0xFF9CC0FF),
                    ),
                    border = AssistChipDefaults.assistChipBorder(
                        enabled = true,
                        borderColor = Accent,
                    ),
                )
            }
            if (!live) {
                Button(
                    onClick = onStart,
                    modifier = Modifier.height(30.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Text("Start", fontSize = 12.sp)
                }
            }
        }
        if (vm.stats.recording) {
            Spacer(Modifier.height(6.dp))
            RecordingBanner(vm = vm, onRecord = onRecord)
        }
        if ((vm.backendStatus.kind == com.logcatviewer.mobile.data.BackendKind.APP_ONLY ||
                vm.backendStatus.needsShizukuPermission) &&
            !vm.backendStatus.detecting
        ) {
            Spacer(Modifier.height(6.dp))
            AppOnlyBanner(vm)
        }
    }
}

private fun appChipLabel(vm: LogcatViewModel): String {
    val selected = vm.selectedPackages
    return when {
        selected.isEmpty() -> "All apps"
        selected.size == 1 -> {
            val pkg = selected[0]
            val label = vm.packages.firstOrNull { it.packageName == pkg }?.label ?: pkg
            if (label.length > 26) label.take(25) + "…" else label
        }
        else -> "${selected.size} apps"
    }
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(10.dp),
        color = Input,
        border = BorderStroke(1.dp, BorderStrong),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = Muted,
                modifier = Modifier.size(18.dp),
            )
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = TextPrimary,
                    fontSize = 13.5.sp,
                ),
                cursorBrush = SolidColor(Accent),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) {
                            Text(
                                "Search tag/message or pid:5455",
                                color = MutedDim,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
            )
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = Muted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterButton(active: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.size(44.dp),
        shape = RoundedCornerShape(10.dp),
        color = Input,
        border = BorderStroke(1.dp, if (active) Accent else BorderStrong),
        onClick = onClick,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Tune, contentDescription = "Filters", tint = if (active) Accent else Muted)
            if (active) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Accent),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LevelChip(level: Char, selected: Boolean, onClick: () -> Unit) {
    val color = levelColor(level)
    Surface(
        modifier = Modifier.size(32.dp),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) color.copy(alpha = 0.16f) else Input,
        border = BorderStroke(1.dp, if (selected) color else BorderStrong),
        onClick = onClick,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                level.toString(),
                color = if (selected) color else MutedDim,
                fontWeight = FontWeight.Black,
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
private fun RecordingBanner(vm: LogcatViewModel, onRecord: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF2A1015))
            .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("●", color = Red, fontSize = 11.sp)
        Spacer(Modifier.width(6.dp))
        Text(
            "REC ${vm.stats.recordLines} lines · ${vm.stats.recordName}",
            color = Color(0xFFFF9AA8),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRecord, contentPadding = PaddingValues(horizontal = 8.dp)) {
            Text("Stop", color = Color(0xFFFF9AA8), fontSize = 11.sp)
        }
    }
}

@Composable
private fun AppOnlyBanner(vm: LogcatViewModel) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF2A2110))
            .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (vm.backendStatus.needsShizukuPermission) {
                "Shizuku is running — grant access to read all logs."
            } else {
                "App-only access: only this app's logs are visible."
            },
            color = Color(0xFFF5C451),
            fontSize = 11.sp,
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = {
                if (vm.backendStatus.needsShizukuPermission) {
                    vm.requestShizukuPermission()
                } else {
                    vm.openSettings()
                }
            },
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
            Text(
                if (vm.backendStatus.needsShizukuPermission) "Grant" else "Set up",
                color = Amber,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LogLineItem(
    row: LogLineRow,
    fontSize: Int,
    highlighted: Boolean,
    onLongClick: () -> Unit,
) {
    val entry = row.entry
    val crash = entry.crashId != null
    val background = when {
        highlighted -> Color(0x443B82F6)
        crash && row.lineIndex == 0 && entry.crashStart -> CrashStartBg
        crash -> CrashBg
        entry.seq % 2L == 0L -> BgAlt
        else -> Bg
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(background)
            .drawBehind {
                if (crash) {
                    drawRect(
                        color = CrashText.copy(alpha = 0.75f),
                        size = Size(3.dp.toPx(), size.height),
                    )
                }
            }
            .combinedClickable(onClick = {}, onLongClick = onLongClick),
    ) {
        if (row.lineIndex == 0) {
            val line = entry.lines.firstOrNull().orEmpty()
            val annotated = remember(entry, fontSize, crash, line) {
                buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            color = Muted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = (fontSize - 1).sp,
                        ),
                    ) { append(entry.timeShort) }
                    append("  ")
                    withStyle(
                        SpanStyle(
                            color = levelColor(entry.level),
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            fontSize = fontSize.sp,
                        ),
                    ) { append(entry.level) }
                    append(" ")
                    withStyle(
                        SpanStyle(
                            color = MutedDim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = (fontSize - 1).sp,
                        ),
                    ) { append(entry.pid.toString()) }
                    append("  ")
                    withStyle(
                        SpanStyle(
                            color = levelColor(entry.level),
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                            fontSize = fontSize.sp,
                        ),
                    ) { append(entry.tag) }
                    withStyle(
                        SpanStyle(
                            color = if (crash) CrashText else MutedDim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = fontSize.sp,
                        ),
                    ) { append(": ") }
                    withStyle(
                        SpanStyle(
                            color = if (crash) CrashText else TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = fontSize.sp,
                        ),
                    ) { append(line) }
                }
            }
            Text(
                text = annotated,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                lineHeight = (fontSize + 4).sp,
                softWrap = true,
            )
        } else {
            Text(
                text = entry.lines[row.lineIndex],
                color = if (crash) Color(0xFFE0A9B4) else Continuation,
                fontFamily = FontFamily.Monospace,
                fontSize = fontSize.sp,
                lineHeight = (fontSize + 4).sp,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp, end = 6.dp, top = 1.dp, bottom = 1.dp),
            )
        }
    }
}

@Composable
private fun EmptyState(vm: LogcatViewModel, live: Boolean, onStart: () -> Unit) {
    val stats = vm.stats
    val (title, text) = when {
        stats.error != null -> "Stream error" to stats.error
        vm.paused -> "View paused" to "Press the pause button again to resume the view."
        stats.total > 0 -> "No matching entries" to
            "Try widening the level, tag, text, app or PID filters."
        stats.state == LogSession.State.STARTING -> "Starting log stream…" to
            "Waiting for the first log lines."
        stats.state == LogSession.State.RECONNECTING -> "Reconnecting…" to
            "The log stream stopped and will be retried automatically."
        vm.backendStatus.kind == com.logcatviewer.mobile.data.BackendKind.APP_ONLY ->
            "App-only mode" to
            "This app can only see its own log records. Enable Shizuku or root in Settings " +
                "to read every application."
        else -> "Ready when you are" to
            "Press Start to stream logcat. Choose an application from the APP filter to " +
                "reduce noise."
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LogoBadge(68)
        Spacer(Modifier.height(18.dp))
        Text(
            title,
            color = TextPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text,
            color = Muted,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            modifier = Modifier.widthIn(max = 340.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (stats.state == LogSession.State.IDLE || stats.error != null) {
            Spacer(Modifier.height(18.dp))
            Button(onClick = onStart) { Text("Start streaming") }
        }
        if (stats.total > 0 && vm.rows.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = vm::resetFilters) { Text("Reset filters") }
        }
        if (stats.state == LogSession.State.STARTING) {
            Spacer(Modifier.height(18.dp))
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
        }
        if (!live && stats.total == 0) {
            Spacer(Modifier.height(16.dp))
            Text(
                "Backend: ${vm.backendStatus.detail}",
                color = MutedDim,
                fontSize = 11.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable
private fun StatusBar(vm: LogcatViewModel, shownLines: Int) {
    val stats = vm.stats
    val percent = if (stats.capacity > 0) stats.total * 100f / stats.capacity else 0f
    val percentText = if (percent >= 10f) "%.0f%%".format(percent) else "%.1f%%".format(percent)
    Column(
        Modifier
            .fillMaxWidth()
            .background(BgAlt)
            .navigationBarsPadding(),
    ) {
        HorizontalDivider(color = Border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 38.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatePill(stats.state)
            Spacer(Modifier.width(8.dp))
            Text(
                buildString {
                    append("${stats.total} lines")
                    if (shownLines != stats.total) append(" · $shownLines shown")
                    append(" · ${stats.rate}/s · buffer $percentText")
                    if (stats.recording) append(" · REC ${stats.recordLines}")
                },
                color = if (stats.recording) Color(0xFFFF9AA8) else Muted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            BackendChip(vm)
        }
    }
}

@Composable
private fun StatePill(state: LogSession.State) {
    val (label, color) = when (state) {
        LogSession.State.IDLE -> "Idle" to Muted
        LogSession.State.STARTING -> "Starting…" to Accent
        LogSession.State.LIVE -> "Live" to Green
        LogSession.State.PAUSED -> "Paused" to Amber
        LogSession.State.RECONNECTING -> "Reconnecting…" to Amber
        LogSession.State.ERROR -> "Error" to Red
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("●", color = color, fontSize = 8.sp)
            Spacer(Modifier.width(4.dp))
            Text(label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackendChip(vm: LogcatViewModel) {
    val status = vm.backendStatus
    val color = when (status.kind) {
        com.logcatviewer.mobile.data.BackendKind.ROOT -> Amber
        com.logcatviewer.mobile.data.BackendKind.SHIZUKU -> Green
        com.logcatviewer.mobile.data.BackendKind.READ_LOGS -> Accent
        com.logcatviewer.mobile.data.BackendKind.APP_ONLY -> MutedDim
    }
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = color.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        onClick = vm::openSettings,
    ) {
        Text(
            if (status.detecting) "DETECTING" else status.kind.shortLabel,
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

// ---------------------------------------------------------------------------
// Crash inspector
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CrashSidePanel(vm: LogcatViewModel) {
    Column(
        Modifier
            .width(340.dp)
            .fillMaxHeight()
            .background(CardAlt),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "CRASH INSPECTOR",
                color = Muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${vm.crashSummaries.size}",
                color = MutedDim,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        HorizontalDivider(color = Border)
        CrashList(vm, Modifier.weight(1f))
    }
}

@Composable
private fun CrashSheet(vm: LogcatViewModel) {
    AppBottomSheet(
        onDismiss = vm::closeCrashPanel,
        heightFraction = 0.86f,
    ) {
        Column(Modifier.fillMaxWidth().weight(1f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Crash inspector",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (vm.crashSummaries.size == 1) "1 crash"
                    else "${vm.crashSummaries.size} crashes",
                    color = Muted,
                    fontSize = 11.sp,
                )
                IconButton(onClick = vm::closeCrashPanel) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }
            HorizontalDivider(color = Border)
            CrashList(vm, Modifier.weight(1f))
        }
    }
}

@Composable
private fun CrashList(vm: LogcatViewModel, modifier: Modifier = Modifier) {
    if (vm.crashSummaries.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Rounded.BugReport,
                    contentDescription = null,
                    tint = MutedDim,
                    modifier = Modifier.size(34.dp),
                )
                Spacer(Modifier.height(8.dp))
                Text("No crashes detected yet", color = Muted, fontSize = 12.sp)
                Text(
                    "Java exceptions, native signals and ANRs appear here.",
                    color = MutedDim,
                    fontSize = 11.sp,
                )
            }
        }
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        items(items = vm.crashSummaries, key = { it.id }) { summary ->
            CrashCard(
                summary = summary,
                onOpen = { vm.openCrashDetail(summary) },
                onCopy = { vm.copyCrashReport(summary.id) },
            )
        }
    }
}

@Composable
private fun CrashCard(
    summary: CrashSummary,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
) {
    val color = crashKindColor(summary.kind)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(10.dp),
        color = Card,
        border = BorderStroke(1.dp, Border),
    ) {
        Row(Modifier.padding(start = 10.dp, end = 4.dp, top = 9.dp, bottom = 9.dp)) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = color.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
            ) {
                Text(
                    summary.kind.uppercase(),
                    color = color,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    summary.summary,
                    color = Color(0xFFDFE6F2),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    buildString {
                        append(summary.timeText())
                        append(" · ${summary.packageName.ifEmpty { "unknown" }}")
                        append(" · ${summary.lineCount} lines")
                    },
                    color = Muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onCopy, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Rounded.ContentCopy,
                    contentDescription = "Copy crash report",
                    tint = MutedDim,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

private fun crashKindColor(kind: String): Color = when (kind) {
    "Java" -> Amber
    "Native" -> Red
    "ANR" -> Purple
    else -> Accent
}

// ---------------------------------------------------------------------------
// Crash detail
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrashDetailOverlay(vm: LogcatViewModel) {
    val summary = vm.crashesSummaryForCurrentDetail()
    Surface(Modifier.fillMaxSize(), color = Bg) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg),
                navigationIcon = {
                    IconButton(onClick = vm::closeCrashDetail) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(
                            summary?.let { "${it.kind} crash" } ?: "Crash report",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            summary?.packageName.orEmpty().ifEmpty { "Crash inspector" },
                            color = Muted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = vm::copyCurrentCrashReport) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy crash report")
                    }
                    IconButton(onClick = {
                        vm.crashDetailId?.let(vm::jumpToCrash)
                    }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Jump to log")
                    }
                },
            )
            HorizontalDivider(color = Border)
            if (vm.crashReport.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                }
            } else {
                SelectionContainer {
                    Text(
                        text = vm.crashReport,
                        color = TextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                    )
                }
            }
        }
    }
}

private fun LogcatViewModel.crashesSummaryForCurrentDetail(): CrashSummary? {
    val id = crashDetailId ?: return null
    return crashSummaries.firstOrNull { it.id == id }
}

// ---------------------------------------------------------------------------
// Entry context menu
// ---------------------------------------------------------------------------

@Composable
private fun EntryContextSheet(vm: LogcatViewModel) {
    val entry = vm.contextEntry ?: return
    AppBottomSheet(
        onDismiss = vm::closeContextMenu,
        wrapContent = true,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 14.dp),
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(
                    "${entry.timeFull}  ·  PID ${entry.pid}  ·  ${entry.level}/${entry.tag}",
                    color = Muted,
                    fontSize = 10.5.sp,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    entry.lines.firstOrNull().orEmpty(),
                    color = TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HorizontalDivider(color = Border, modifier = Modifier.padding(top = 8.dp))
            ContextAction("Copy entry", Icons.Rounded.ContentCopy) {
                vm.copyEntry(entry)
            }
            if (entry.crashId != null) {
                ContextAction("Open crash report", Icons.Rounded.BugReport) {
                    val id = entry.crashId ?: return@ContextAction
                    vm.closeContextMenu()
                    vm.openCrashDetail(id)
                }
                ContextAction("Copy crash report", Icons.Rounded.ContentCopy) {
                    entry.crashId?.let(vm::copyCrashReport)
                }
            }
            ContextAction("Filter by PID ${entry.pid}", Icons.Rounded.FilterAlt) {
                vm.filterByPid(entry.pid)
            }
            val crashPid = entry.crashPid
            if (crashPid != null && crashPid != entry.pid) {
                ContextAction("Filter by crash PID $crashPid", Icons.Rounded.FilterAlt) {
                    vm.filterByPid(crashPid)
                }
            }
            val packageName = vm.packageForEntry(entry)
            if (packageName.isNotEmpty()) {
                ContextAction("Filter by package $packageName", Icons.Rounded.Apps) {
                    vm.filterByPackage(packageName)
                }
            }
            ContextAction("Filter by tag ${entry.tag}", Icons.Rounded.Tune) {
                vm.filterByTag(entry.tag)
            }
            ContextAction("Exclude tag ${entry.tag}", Icons.Rounded.Close) {
                vm.excludeTag(entry.tag)
            }
            if (entry.crashId != null) {
                ContextAction("Jump to crash", Icons.Rounded.Search) {
                    entry.crashId?.let(vm::jumpToCrash)
                    vm.closeContextMenu()
                }
            }
        }
    }
}

@Composable
private fun ContextAction(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = {
            Text(title, fontSize = 13.sp, color = TextPrimary)
        },
        leadingContent = {
            Icon(icon, contentDescription = null, tint = Muted, modifier = Modifier.size(19.dp))
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

// ---------------------------------------------------------------------------
// Filters sheet
// ---------------------------------------------------------------------------

@Composable
private fun FilterSheet(vm: LogcatViewModel) {
    AppBottomSheet(
        onDismiss = vm::closeFilters,
        heightFraction = 0.92f,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Filters",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = vm::resetFilters) { Text("Reset") }
            }
            Text("LEVELS", color = Muted, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (level in LEVEL_ORDER) {
                    LevelChip(
                        level = level,
                        selected = level in vm.levels,
                        onClick = { vm.toggleLevel(level) },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            SectionField(
                label = "TAGS +",
                hint = "Only show these tags (comma separated)",
                value = vm.includeTags,
                onValueChange = vm::onIncludeTagsChanged,
            )
            Spacer(Modifier.height(10.dp))
            SectionField(
                label = "TAGS −",
                hint = "Hide these tags (comma separated)",
                value = vm.excludeTags,
                onValueChange = vm::onExcludeTagsChanged,
            )
            Spacer(Modifier.height(12.dp))
            SwitchRow(
                title = "Crashes only",
                subtitle = "Show only blocks detected as crashes",
                checked = vm.crashOnly,
                onCheckedChange = vm::onCrashOnlyChanged,
            )
            SwitchRow(
                title = "Smart app match",
                subtitle = "Include system lines that mention the selected package or PID",
                checked = vm.settings.smartMatch,
                onCheckedChange = { value ->
                    vm.updateSettings { it.copy(smartMatch = value) }
                },
            )
            HorizontalDivider(color = Border, modifier = Modifier.padding(vertical = 8.dp))
            ListItem(
                headlineContent = { Text("Applications", fontSize = 13.sp) },
                supportingContent = { Text(appChipLabel(vm), color = Muted, fontSize = 11.sp) },
                leadingContent = {
                    Icon(Icons.Rounded.Apps, contentDescription = null, tint = Muted)
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable {
                    vm.closeFilters()
                    vm.openPackagePicker()
                },
            )
            if (vm.pidFilter != null) {
                ListItem(
                    headlineContent = { Text("PID ${vm.pidFilter}", fontSize = 13.sp) },
                    supportingContent = { Text("Tap to clear the PID filter", color = Muted, fontSize = 11.sp) },
                    leadingContent = {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = Muted)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { vm.clearPidFilter() },
                )
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = vm::closeFilters,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text("Done")
            }
        }
    }
}

@Composable
private fun SectionField(
    label: String,
    hint: String,
    value: String,
    onValueChange: (String) -> Unit,
) {
    Text(label, color = Muted, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
    Spacer(Modifier.height(5.dp))
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(hint, color = MutedDim, fontSize = 12.sp) },
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(
            color = TextPrimary,
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace,
        ),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(9.dp),
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 13.sp)
            Text(subtitle, color = MutedDim, fontSize = 10.5.sp, lineHeight = 14.sp)
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
