package dev.y700.duallab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

private val Day = lightColorScheme(
    background = Color(0xFFF6F0E5), surface = Color(0xFFFFFBF3),
    surfaceContainer = Color(0xFFF3EBDD), surfaceContainerHigh = Color(0xFFF0E7D8),
    surfaceContainerHighest = Color(0xFFEEE4D5), surfaceContainerLow = Color(0xFFF6F0E5),
    onSurface = Color(0xFF203149), onBackground = Color(0xFF203149),
    onSurfaceVariant = Color(0xFF655F57), surfaceVariant = Color(0xFFF1E8DB),
    error = Color(0xFF8C1D40), onError = Color(0xFFFFFFFF),
    primary = Color(0xFFA3342B), onPrimary = Color(0xFFFFF9EE),
    primaryContainer = Color(0xFFF5DED4), onPrimaryContainer = Color(0xFF81271F),
    secondary = Color(0xFF286553), secondaryContainer = Color(0xFFDDEDE4),
    onSecondaryContainer = Color(0xFF1B5343), tertiary = Color(0xFF7B5218),
    outline = Color(0xFF908371), outlineVariant = Color(0xFFDDD2BF)
)
private val Night = darkColorScheme(
    background = Color(0xFF111B29), surface = Color(0xFF1C293A),
    surfaceContainer = Color(0xFF243345), surfaceContainerHigh = Color(0xFF28394D),
    surfaceContainerHighest = Color(0xFF314156), surfaceContainerLow = Color(0xFF182638),
    onSurface = Color(0xFFF3E9D7), onBackground = Color(0xFFF3E9D7),
    onSurfaceVariant = Color(0xFFC3B9AC), surfaceVariant = Color(0xFF263447),
    error = Color(0xFFFFB2D0), onError = Color(0xFF550D30),
    primary = Color(0xFFFFAB96), onPrimary = Color(0xFF531610),
    primaryContainer = Color(0xFF512D2D), onPrimaryContainer = Color(0xFFFFD8CB),
    secondary = Color(0xFF87D2B4), secondaryContainer = Color(0xFF193E39),
    onSecondaryContainer = Color(0xFFB0EED6), tertiary = Color(0xFFDDB873),
    outline = Color(0xFF8C96A5), outlineVariant = Color(0xFF3A4757)
)

@Composable
internal fun CourtyardTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val type = Typography()
    MaterialTheme(
        colorScheme = if (dark) Night else Day,
        typography = type.copy(
            headlineSmall = type.headlineSmall.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
            titleMedium = type.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            bodySmall = type.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp)
        ), content = content
    )
}

@Composable
internal fun Paper(
    modifier: Modifier = Modifier, onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(colors.surface)
        .border(1.dp, colors.outlineVariant, shape)
        .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
        .padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
internal fun Quiet(value: String, modifier: Modifier = Modifier) {
    Text(value, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun Glyph(symbol: Int, color: Color = MaterialTheme.colorScheme.primary) {
    AndroidView({ HubArt(it, symbol, color.toArgb()) }, Modifier.size(23.dp), update = {
        it.color = color.toArgb()
        it.invalidate()
    })
}

@Composable
internal fun Section(label: String, modifier: Modifier = Modifier) {
    Text(label, modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
internal fun SettingSwitch(label: String, checked: Boolean, enabled: Boolean = true,
                           warning: String? = null, toggle: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = enabled,
        role = Role.Switch) { toggle(!checked) }.semantics(mergeDescendants = true) {
        stateDescription = if (checked) "已开启" else "已关闭"
    }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            if (warning != null) Text(warning, color = MaterialTheme.colorScheme.tertiary,
                style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** Owned by one Activity. The state channel carries UI changes only, never preview frames. */
internal class CourtyardSurface(private val hub: Hub) {
    var revision by mutableIntStateOf(0)
        private set
    private var draft: LaunchOptions? = null
    fun resetOptions() { draft = null }
    fun revokePanel() { draft?.dark = false }
    fun options(): LaunchOptions? {
        if (hub.tab != Hub.HOME || !hub.ui.hasOwner()) return null
        val plan = hub.current?.plan
        if (hub.current?.issue != null || plan == null && hub.selected != Hub.DAILY) return null
        val key = plan?.encode() ?: Hub.DAILY + hub.ui.taskMask()
        return draft?.takeIf { it.key == key } ?: LaunchOptions(key, plan, hub.ui.taskMask()).also { draft = it }
    }
    fun changed() { revision++ }
    @JvmField val view = ComposeView(hub.a).apply {
        setContent {
            val demo = if (hub.a.uiPreview) hub.a.intent.getStringExtra("layout") else null
            val phone = demo == "phone"
            CourtyardTheme(dark = demo == null && isSystemInDarkTheme()) {
                if (phone) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(360.dp, 800.dp)) { Shell(hub, revision) }
                    }
                } else Shell(hub, revision)
            }
        }
    }
}

@Composable
private fun Shell(h: Hub, revision: Int) {
    val tab = h.tab
    if (tab == Hub.PREVIEW) return
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = colors.background, contentColor = colors.onSurface) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val rail = maxWidth >= 600.dp && maxHeight >= 328.dp
            val isEditor = tab == Hub.EDITOR
            val showNavigation = !isEditor && tab != Hub.RESULTS && tab != Hub.GUIDE
            val navTab = if (tab == Hub.RESULTS) Hub.LOG else tab
            val gutter = if (maxWidth < 600.dp) 16.dp else 24.dp
            val short = maxHeight < 490.dp
            Row(Modifier.fillMaxSize()) {
                if (rail && showNavigation) {
                    NavigationRail(containerColor = colors.surface, windowInsets = WindowInsets(0)) {
                        Spacer(Modifier.weight(1f))
                        h.titles.forEachIndexed { i, label ->
                            NavigationRailItem(i == navTab, { h.show(i) },
                                icon = { Glyph(i, LocalContentColor.current) }, label = { Text(label) },
                                colors = NavigationRailItemDefaults.colors(
                                    indicatorColor = colors.primaryContainer, selectedIconColor = colors.primary,
                                    selectedTextColor = colors.primary))
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    BoxWithConstraints(Modifier.weight(1f).widthIn(max = 1160.dp).fillMaxWidth().padding(horizontal = gutter)) {
                        val wide = maxWidth >= 760.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
                        key(tab, h.editor, h.example) {
                            if (tab == Hub.GUIDE) {
                                PreparationScreen(h, wide, short, revision)
                            } else if (isEditor) {
                                h.editor?.let { PlanEditor(h, it, wide) }
                            } else {
                                Column(Modifier.fillMaxSize()) {
                                    Header(h, tab, short, revision)
                                    if (tab == Hub.RESULTS) ResultsScreen(h)
                                    else {
                                        val options = remember(revision) { h.surface.options() }
                                        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                                            .padding(top = 4.dp, bottom = 16.dp),
                                            verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                            when (tab) {
                                                Hub.HOME -> HomeScreen(h, wide, short, options, revision)
                                                Hub.TASK -> TaskScreen(h, wide, revision)
                                                Hub.LOG -> HistoryScreen(h)
                                                Hub.OPTIONS -> SettingsScreen(h, wide, revision)
                                            }
                                        }
                                        if (tab == Hub.HOME) {
                                            if (h.a.loadingResources) {
                                                Button(enabled = false, onClick = {}, modifier = Modifier.fillMaxWidth()
                                                    .padding(vertical = 10.dp).heightIn(min = 50.dp)) {
                                                    Text("正在准备识图素材…")
                                                }
                                            } else HomeActions(h, options, revision)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (!rail && showNavigation) {
                        NavigationBar(containerColor = colors.surface, windowInsets = WindowInsets(0),
                            modifier = Modifier.height(if (short) 56.dp else 72.dp)) {
                            h.titles.forEachIndexed { i, label ->
                                NavigationBarItem(i == navTab, { h.show(i) },
                                    icon = { Glyph(i, LocalContentColor.current) }, label = { Text(label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        indicatorColor = colors.primaryContainer, selectedIconColor = colors.primary,
                                        selectedTextColor = colors.primary))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DangerButton(label: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Default.Delete,
                          onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.error
    OutlinedButton(onClick, modifier, border = BorderStroke(1.dp, color),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color), contentPadding = PaddingValues(8.dp)) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(label)
    }
}

@Composable
internal fun Back(onClick: () -> Unit) {
    IconButton(onClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
}

@Composable
private fun Header(h: Hub, tab: Int, short: Boolean, revision: Int) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = if (short) 52.dp else 68.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (tab == Hub.HOME) Image(painterResource(R.drawable.courtyard_bunny), null,
            Modifier.size(if (short) 32.dp else 40.dp).clip(CircleShape))
        if (tab == Hub.RESULTS) Back { h.backFromResults() }
        val title = when (tab) {
            Hub.HOME -> "庭院小助手"
            Hub.RESULTS -> if (h.example) "任务结果示例" else "任务结果"
            else -> h.titles[tab]
        }
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall,
            fontSize = if (short) 20.sp else 24.sp)
        if (tab == Hub.HOME) {
            val linked = remember(revision) { h.a.bridge != null }
            val tint = if (linked) colors.secondary else colors.primary
            TextButton(onClick = {
                if (h.a.bridge == null) h.a.connect(true) else h.show(Hub.OPTIONS)
            }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Box(Modifier.size(7.dp).background(tint, CircleShape))
                Spacer(Modifier.width(6.dp))
                Text(if (h.a.uiPreview) "界面预览" else if (linked) "Shizuku 已连接" else "连接 Shizuku", color = tint)
            }
        }
    }
}

@Composable
internal fun Split(wide: Boolean, left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit) {
    val spaces = Arrangement.spacedBy(12.dp)
    if (wide) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1.2f), verticalArrangement = spaces, content = left)
            Column(Modifier.weight(1f), verticalArrangement = spaces, content = right)
        }
    } else {
        Column(Modifier.fillMaxWidth(), verticalArrangement = spaces) { left(); right() }
    }
}

@Composable
private fun PreparationScreen(h: Hub, wide: Boolean, short: Boolean, revision: Int) {
    val a = h.a
    val first = h.guideReturn == Hub.HOME
    val connected = remember(revision) { h.guideConnected() }
    val list = remember(revision) { a.dashboard.current }
    val detected = connected && list?.installed == true
    val detecting = connected && list == null && !a.dashboard.failed
    val idle = !a.active && !h.ui.blocked()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().heightIn(min = if (short) 52.dp else 68.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (first) Image(painterResource(R.drawable.courtyard_bunny), null,
                Modifier.size(if (short) 32.dp else 40.dp).clip(CircleShape))
            else Back { h.finishGuide() }
            Text("开始前准备", Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.headlineSmall, fontSize = if (short) 20.sp else 24.sp)
            if (first) {
                if (detected) Button(onClick = { h.finishGuide() },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) { Text("进入首页") }
                else TextButton(onClick = { h.finishGuide() }) { Text("跳过") }
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(top = 4.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val revisit = "以后可在「设置 → 开始前准备」重新查看。"
            Split(wide, left = {
                Paper {
                    Section("设备检测")
                    DetectionRow("Shizuku", if (!connected) "未连接" else if (a.uiPreview) "模拟连接" else "已连接", connected)
                    Quiet("助手通过 Shizuku 检测游戏、创建虚拟屏并操作游戏画面。")
                    HorizontalDivider()
                    DetectionRow("阴阳师", h.guideGame(), detected)
                    Quiet(when {
                        !connected -> "先启动 Shizuku，再连接并授权。"
                        detecting -> "正在查找本体和系统分身…"
                        a.dashboard.failed -> "请检查 Shizuku 是否正在运行，然后重新检测。"
                        !detected -> "请在安装助手的系统用户下安装阴阳师。"
                        list.clones.isEmpty() -> "可以单人运行。需要双开时，先在系统设置里创建游戏分身，再回来检测。"
                        !list.useClones -> "已检测到分身。需要双开时，在设置中开启「使用分身」。"
                        else -> "单开时可在设置中关闭「使用分身」。"
                    })
                    if (!detecting && idle) {
                        val rescan = {
                            if (h.tab == Hub.GUIDE && !a.active && !h.ui.blocked()) {
                                if (a.uiPreview) h.ui.toast("界面预览不连接 Shizuku")
                                else a.dashboard.refresh(false)
                            }
                        }
                        if (detected) TextButton(onClick = rescan) { Text("重新检测") }
                        else Button(onClick = rescan, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(if (connected) "重新检测" else "连接 Shizuku")
                        }
                    }
                }
                if (first && wide) Quiet(revisit)
            }, right = {
                Paper {
                    Section("在游戏里确认")
                    Text("先登录并完成验证，确认能进入庭院。双开时请分别登录。")
                    Quiet("助手沿用当前区服和默认角色。")
                    HorizontalDivider()
                    Text("打开「庭院事务」，在「日常」里勾选要一键完成的项目。")
                }
                Paper {
                    Section("识别不稳时")
                    Quiet("换用默认庭院皮肤和简约战斗主题。\n关闭自动进入闲庭模式和个性结算。")
                }
            })
            if (first && !wide) Quiet(revisit)
        }
    }
}

@Composable
private fun DetectionRow(title: String, state: String, ready: Boolean) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(state, Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End,
            color = if (ready) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
            style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SettingsScreen(h: Hub, wide: Boolean, revision: Int) {
    val a = h.a
    val list = remember(revision) { a.dashboard.current }
    val canSwitch = remember(revision) { a.dashboard.canSwitch(list) }
    val paired = h.ui.hasPair()
    val instance = h.instanceLabel()
    val connected = a.bridge != null
    val tested = remember(revision) { a.panelRun.tested() }
    val notified = remember(revision) { h.notifications() }
    Split(wide, left = {
        Paper {
            Section("游戏与账号")
            SettingLink("开始前准备", "检查设备连接、登录和游戏设置") { h.openGuide() }
            HorizontalDivider()
            if (list != null && list.clones.isNotEmpty()) {
                SettingSwitch("使用分身", list.useClones, canSwitch) {
                    if (h.tab != Hub.OPTIONS || !a.dashboard.switchClones(list, it)) {
                        h.ui.toast("请在预览和任务结束后切换")
                        h.refresh()
                    }
                }
                Quiet(if (!canSwitch) "结束预览和任务后可切换" else if (paired) "本体和分身分别运行" else "仅使用本体")
                HorizontalDivider()
            }
            SettingLink("实例与登录", instance + " · 检测游戏和设置角色备注") { a.dashboard.refresh(true) }
            SettingLink("游戏预览", "查看画面、调整帧率或手动触控") { h.preview() }
        }
        Paper {
            Section("连接与权限")
            SettingLink("Shizuku", if (a.uiPreview) "模拟连接" else if (connected) "已连接 · 重新检测游戏实例" else "连接服务") {
                if (a.active) h.ui.toast("请先结束所有画面再检测") else a.dashboard.refresh(false)
            }
            SettingLink("后台状态通知", if (notified) "已开启 · 点击管理通知" else "未开启 · 点击允许通知") { h.changeNotifications() }
        }
    }, right = {
        Paper {
            Section("后台运行")
            if (paired) SettingLink("关屏运行 · 实验", if (tested) "本机自检通过" else "双画面自检 · 仅关闭显示，设备仍解锁") { a.panelRun.explain() }
            Quiet("登录沿用当前区服和默认角色。锁屏、设备休眠或结束助手会中止自动操作。")
        }
        Paper {
            Section("更新")
            SettingLink("检查应用更新", "当前 v" + remember { h.version() } +
                if (a.uiPreview) " · 界面预览不联网" else " · 每天自动检查") { a.updates.check() }
            if (a.templates || a.uiPreview) {
                HorizontalDivider()
                ResourceSettings(a.hot, a.uiPreview, revision)
            }
        }
    })
}

@Composable
private fun ResourceSettings(hot: HotUpdates, preview: Boolean, revision: Int) {
    val summary = remember(revision) { hot.summary() }
    val enabled = hot.enabled()
    if (!enabled && !preview) {
        Section("识图素材与日常规则")
        Quiet(summary)
        return
    }
    val automatic = hot.automatic()
    val busy = hot.changing()
    SettingSwitch("自动更新资源", automatic, enabled = enabled && !busy) { hot.automatic(it) }
    Quiet(when {
        automatic -> "每天检查识图素材和日常规则，任务和游戏预览结束后启用。"
        hot.pausedByRollback() -> "已因回退暂停自动更新，仍可手动检查识图素材和日常规则。"
        else -> "仅在手动检查时更新识图素材和日常规则。"
    })
    SettingLink("检查资源更新", summary, enabled = enabled && !busy, loading = busy, announce = true) { hot.check() }
    if (hot.canUndo()) {
        val current = hot.revision()
        val target = hot.rollbackLabel()
        var confirm by remember(current, target) { mutableStateOf(false) }
        SettingLink(target, "保留方案和任务记录") { confirm = true }
        if (confirm) AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("$target？") },
            text = { Text("仅切换识图素材和日常规则，并暂停自动更新。之后只会安装更高编号的修正版。方案和任务记录保留。") },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消") } },
            confirmButton = {
                TextButton(onClick = { confirm = false; hot.undo(current) }) {
                    Text(if (hot.toBuiltin()) "恢复内置版" else "确认回退")
                }
            }
        )
    }
}

@Composable
internal fun SettingLink(title: String, hint: String, enabled: Boolean = true, loading: Boolean = false,
                         announce: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick)
        .heightIn(min = 56.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Quiet(hint, if (announce) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier)
        }
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        else if (enabled) Text("›", Modifier.padding(start = 8.dp), color = MaterialTheme.colorScheme.primary, fontSize = 24.sp)
    }
}
