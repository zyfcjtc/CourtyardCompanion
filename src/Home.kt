package dev.y700.duallab

import android.os.SystemClock
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView

@Composable
private fun CourtyardBanner(status: String, participants: String, short: Boolean, wide: Boolean) {
    val gold = Color(0xFFF1CF99)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
        .background(Brush.horizontalGradient(listOf(Color(0xFF1D2B40), Color(0xFF40516D))))) {
        AndroidView({ HubArt(it, HubArt.LANDSCAPE, 0) }, Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth(if (wide) .7f else .63f)
            .heightIn(min = if (short) 76.dp else if (wide) 138.dp else 110.dp)
            .padding(horizontal = if (wide) 28.dp else 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Box(Modifier.size(7.dp).graphicsLayer { rotationZ = 45f }.background(gold))
                Text(participants, color = gold, style = MaterialTheme.typography.labelLarge, letterSpacing = 1.sp)
            }
            Text(status, color = Color(0xFFFFF8E7), style = MaterialTheme.typography.headlineSmall,
                fontSize = if (wide && !short) 30.sp else 23.sp)
        }
    }
}

@Preview(widthDp = 360)
@Preview(widthDp = 800)
@Composable
private fun LandscapePreview() {
    CourtyardTheme { BoxWithConstraints { CourtyardBanner("准备就绪", "本体和分身", false, maxWidth >= 760.dp) } }
}

@Composable
internal fun HomeScreen(h: Hub, wide: Boolean, short: Boolean, options: LaunchOptions?, revision: Int) {
    val a = h.a
    val route = remember(revision) { h.ui.waiting() ?: a.bot?.takeIf { it.running }?.steps }
    val active = a.active
    val name = route?.name ?: h.taskName()
    val detail = when {
        route == null -> h.detail()
        route.index(RunSteps.Stage.REALM) >= 0 && route.index(RunSteps.Stage.DAILY) < 0 ->
            "仅执行该账号已开启的结界任务"
        !route.hasBattle -> "庭院事务一键完成"
        else -> "本次最多 " + route.rounds + " 轮" + if (route.minutes > 0) " · 限时 " + route.minutes + " 分钟" else ""
    }
    val preview = if (active && !a.testing) (0..1).filter { a.slots[it].id > 0 }
        .joinToString("   /   ") { Instances.previewLabel(it, a.names.label(it)) } else ""
    val colors = MaterialTheme.colorScheme
    val available = h.controls().canStart()
    val recent = h.latest
    CourtyardBanner(h.state(), if (a.uiPreview) "模拟 · " + h.instanceLabel() else h.instanceLabel(), short, wide)
    Split(wide, left = {
        Paper(onClick = { h.show(Hub.TASK) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Glyph(1)
                Section("当前任务", Modifier.weight(1f))
                Text("切换  ›", color = colors.primary, style = MaterialTheme.typography.labelLarge)
            }
            Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Quiet(detail)
        }
        if (options != null && available) LaunchSettings(h, options, editor = false)
        if (!wide) ProgressCard(h)
    }, right = {
        if (wide) ProgressCard(h)
        Paper(onClick = { h.preview() }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Glyph(HubArt.SCREENS, colors.tertiary)
                Section("游戏预览", Modifier.weight(1f))
                Text(if (active) "运行中  ›" else "待机  ›", color = colors.tertiary, style = MaterialTheme.typography.labelLarge)
            }
            if (preview.isNotBlank()) Quiet(preview)
        }
        Paper(onClick = { h.show(Hub.LOG) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Glyph(2, colors.onSurfaceVariant)
                Text(recent, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium)
                Text("日志  ›", color = colors.primary, style = MaterialTheme.typography.labelLarge)
            }
        }
    })
}

@Composable
internal fun HomeActions(h: Hub, options: LaunchOptions?, revision: Int) {
    val a = h.a
    val mode = remember(revision) { h.controls() }
    val shown = h.current
    val selected = h.selected
    val generation = h.selectionRevision
    val linked = a.bridge != null
    val paired = h.ui.hasPair()
    val blocked = mode == Hub.Controls.CLOSING
    fun current(): Boolean = a.visible && !a.disposed && a.hasWindowFocus() && h.tab == Hub.HOME &&
        !h.justStarted() && mode == h.controls() && generation == h.selectionRevision &&
        shown === h.current && selected == h.selected
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (mode == Hub.Controls.IDLE && !h.ui.hasOwner()) {
            val scanning = linked && a.dashboard.current == null && !a.dashboard.failed
            Button(enabled = !scanning, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), onClick = {
                if (current()) {
                    h.lastStart = SystemClock.elapsedRealtime()
                    a.dashboard.refresh(false)
                }
            }) { Text(if (!linked) "连接 Shizuku" else if (scanning) "正在检测游戏…" else "重新检测游戏") }
            return@Row
        }
        val loginOnly = shown == null && selected == Hub.ENTRY
        val label = when {
            mode == Hub.Controls.IDLE && paired && !loginOnly -> "双号后台登录"
            !paired && (mode == Hub.Controls.ACTIVE || mode == Hub.Controls.OPENING) -> "结束预览"
            else -> mode.label
        }
        val control = Modifier.weight(1f).heightIn(min = 50.dp)
        if (mode == Hub.Controls.RUNNING || mode == Hub.Controls.ACTIVE || mode == Hub.Controls.OPENING) {
            DangerButton(label, control, Icons.Default.Close) {
                if (current()) {
                    if (mode == Hub.Controls.RUNNING) a.controlCurrent() else a.requestEnd()
                }
            }
        } else {
            OutlinedButton(enabled = !blocked, modifier = control, contentPadding = PaddingValues(8.dp), onClick = {
                if (!current()) return@OutlinedButton
                when (mode) {
                    Hub.Controls.MANUAL -> { h.preview(); a.controlCurrent() }
                    Hub.Controls.IDLE -> if (a.uiPreview) h.ui.toast("界面预览不会登录游戏") else h.login(true)
                    else -> Unit
                }
            }) { Text(label) }
        }
        if (!blocked) {
            val action = when {
                !mode.canStart() -> "转入后台"
                shown?.issue != null -> "选择其他任务"
                mode == Hub.Controls.IDLE && loginOnly -> "前台登录"
                else -> "开始 · " + h.taskName()
            }
            val weight = if (mode == Hub.Controls.IDLE && loginOnly) 1f else 1.45f
            Button(modifier = Modifier.weight(weight).heightIn(min = 50.dp), contentPadding = PaddingValues(10.dp),
                onClick = {
                    if (!current()) return@Button
                    when {
                        !mode.canStart() -> a.moveTaskToBack(true)
                        shown?.issue != null -> h.show(Hub.TASK)
                        a.uiPreview -> h.ui.toast("界面预览不会启动任务")
                        loginOnly -> h.login(false)
                        options != null && options === h.surface.options() && h.ready() -> {
                            if (options.launch(h, shown?.plan, false)) { h.started(); h.refresh() }
                        }
                    }
                }) { Text(action, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
internal fun TaskScreen(h: Hub, wide: Boolean, revision: Int) {
    val labels = remember(revision) { h.labels?.toList().orEmpty() }
    val selected = h.selected
    val paired = h.ui.hasPair()
    val damaged = remember(labels, revision) { h.ui.db.damaged() }
    val colors = MaterialTheme.colorScheme
    Split(wide, left = {
        Section("快捷任务", Modifier.heightIn(min = 48.dp).wrapContentHeight())
        Choice("自动登录", if (paired) "本体和分身进入庭院后停止操作" else "本体进入庭院后停止操作",
            selected == Hub.ENTRY, { h.pick(Hub.ENTRY) })
        Choice(if (paired) "双号日常" else "本体日常", "庭院一键完成，可选领取每日红包和花合战奖励",
            selected == Hub.DAILY, { h.pick(Hub.DAILY) })
        Choice("刷绘卷", "八岐大蛇 · 御灵 · 觉醒材料", false, { h.edit(null, false, true) }) {
            Text("›", fontSize = 24.sp, color = colors.primary)
        }
    }, right = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Section("我的方案 · " + labels.size, Modifier.weight(1f))
            FilledTonalButton(onClick = { h.edit(null, false, false) }, enabled = !damaged,
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer)) {
                Icon(Icons.Default.Add, null)
                Text("新建方案")
            }
        }
        if (damaged) Text("部分方案无法读取，已暂停保存和删除。仍可使用刷绘卷。", color = colors.error)
        else if (labels.isEmpty()) Paper { Quiet("还没有方案。可以只做庭院事务，也可以添加副本和阵容。") }
        labels.forEach { label ->
            key(label.id) {
                Choice(label.name, label.summary, label.id == selected, {
                    if (!h.ui.current(label.plan)) h.ui.toast("方案已变化，请重新选择")
                    else if (!h.ui.available(label.plan)) h.ui.toast(h.ui.invalid(label.plan))
                    else h.pick(label.id)
                }, label.issue) { More(h, label.plan, !damaged && h.ui.available(label.plan), !damaged) }
            }
        }
    })
}

@Composable
private fun Choice(name: String, hint: String, active: Boolean, select: () -> Unit,
                   issue: String? = null, extra: @Composable () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(if (active) colors.primaryContainer else colors.surface)
        .border(1.dp, if (active) colors.primary else colors.outlineVariant, shape)
        .semantics { selected = active }.clickable(onClick = select).padding(15.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (active) Icon(Icons.Default.Check, "当前任务", Modifier.padding(end = 8.dp).size(19.dp), tint = colors.primary)
                Text(name, style = MaterialTheme.typography.titleMedium, color = if (active) colors.onPrimaryContainer else colors.onSurface)
            }
            Quiet(hint)
            if (!issue.isNullOrEmpty()) Text(issue, style = MaterialTheme.typography.bodyMedium, color = colors.tertiary)
        }
        extra()
    }
}

@Composable
private fun More(h: Hub, plan: RunPlan, editable: Boolean, removable: Boolean) {
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<RunPlan?>(null) }
    Box {
        IconButton({ if (h.ui.blocked()) h.ui.toast("请先结束当前操作") else menu = true }) {
            Icon(Icons.Default.MoreVert, plan.name + "，更多操作")
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text("编辑") }, { menu = false; h.edit(plan, false, false) }, enabled = editable)
            DropdownMenuItem({ Text("复制") }, { menu = false; h.edit(plan, true, false) }, enabled = editable)
            val danger = MaterialTheme.colorScheme.error
            DropdownMenuItem({ Text("删除") }, { menu = false; deleting = plan }, enabled = removable,
                leadingIcon = { Icon(Icons.Default.Delete, null) },
                colors = MenuDefaults.itemColors(textColor = danger, leadingIconColor = danger))
        }
    }
    deleting?.let { shown ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("删除「" + shown.name + "」？") },
            text = { Text("只删除这份方案，游戏内的队伍和御魂会保留。") },
            dismissButton = { TextButton({ deleting = null }) { Text("取消") } },
            confirmButton = {
                DangerButton("删除") {
                    deleting = null
                    if (h.ui.blocked() || !h.ui.current(shown) || !h.ui.db.remove(shown.id)) h.ui.toast("方案已变化，未删除")
                    else h.planRemoved(shown.id)
                }
            })
    }
}
