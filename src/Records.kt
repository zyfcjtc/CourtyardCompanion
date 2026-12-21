package dev.y700.duallab

import android.content.res.Configuration
import android.os.SystemClock
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview as DesignPreview
import androidx.compose.ui.unit.dp

@Composable
internal fun HistoryScreen(h: Hub) {
    val revision = h.surface.revision
    val snapshot = remember(h, revision) { RunHistory.read(h.a) }
    val messages = remember(h, revision) { h.events.toList() }
    var expanded by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf<String?>(null) }
    val colors = MaterialTheme.colorScheme

    Paper {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("最近一次任务", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (snapshot != null) {
                DangerButton("清除结果") {
                    if (h.ui.blocked()) h.ui.toast("请先结束当前操作")
                    else clearing = snapshot.report.encode()
                }
            }
        }
        Text(snapshot?.summary() ?: "暂无任务记录", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val insets = PaddingValues(10.dp)
            FilledTonalButton(onClick = { h.results() }, modifier = Modifier.weight(1f), contentPadding = insets) {
                Text("查看任务结果", textAlign = TextAlign.Center)
            }
            OutlinedButton(onClick = { h.preview() }, modifier = Modifier.weight(1f), contentPadding = insets) {
                Text("游戏预览", textAlign = TextAlign.Center)
            }
        }
    }
    clearing?.let { expected ->
        AlertDialog(
            onDismissRequest = { clearing = null },
            title = { Text("清除最近一次任务结果？") },
            text = { Text("将删除这次任务的摘要和账号明细，保留方案和登录设置。") },
            dismissButton = { TextButton(onClick = { clearing = null }) { Text("取消") } },
            confirmButton = {
                DangerButton("清除") {
                    clearing = null
                    if (h.ui.blocked() || RunHistory.read(h.a)?.report?.encode() != expected ||
                        !RunHistory.clear(h.a)) {
                        h.ui.toast("任务或记录已变化，未清除结果")
                    } else h.refresh()
                }
            }
        )
    }

    Paper {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("本次会话 · ${messages.size} 条", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (messages.size > 20) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "只看最近 20 条" else "显示全部")
                }
            }
        }
        Text("任务结果保存在本机，日志仅保留本次会话最近 120 条消息。",
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        if (messages.isEmpty()) Text("暂无运行记录", color = colors.onSurfaceVariant)
        val entries = if (expanded) messages else messages.take(20)
        entries.forEachIndexed { index, event ->
            key(event) { LogLine(event[0], event[1], index == 0) }
        }
    }
}

@Composable
private fun LogLine(time: String, message: String, newest: Boolean) {
    val colors = MaterialTheme.colorScheme
    HorizontalDivider(color = colors.outlineVariant)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(time, Modifier.alignByBaseline(), fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
            color = if (newest) colors.secondary else colors.onSurfaceVariant)
        Text(message, Modifier.weight(1f).alignByBaseline(), style = MaterialTheme.typography.bodyMedium,
            color = if (newest) colors.onSurface else colors.onSurfaceVariant)
    }
}

@Composable
internal fun ResultsScreen(h: Hub) {
    val revision = h.surface.revision
    val sample = h.example
    val state = remember(h, revision, sample) { if (sample) null else RunHistory.read(h.a) }
    ReportContent(state, sample, h.ui.hasPair()) { h.showExample(!sample) }
}

@DesignPreview(name = "手机 · 任务结果", widthDp = 360, heightDp = 800, locale = "zh-rCN")
@DesignPreview(name = "平板 · 任务结果", widthDp = 960, heightDp = 640, locale = "zh-rCN",
    uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ExampleResults() {
    CourtyardTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(Modifier.padding(16.dp)) {
                ReportContent(state = null, sample = true, canPreview = true) {}
            }
        }
    }
}

// Only recorded participants are shown, even if the current device mode has since changed.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReportContent(state: RunHistory.Snapshot?, sample: Boolean, canPreview: Boolean, toggleSample: () -> Unit) {
    val report = if (sample) remember { ResultRows.example() } else state?.report
    val live = state?.live == true
    val colors = MaterialTheme.colorScheme
    val rows = remember(report, live) { if (report != null) ResultRows(report, live).rows else emptyList() }
    key(sample, report?.journal?.started) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            if (report != null) {
                item {
                    Paper {
                        if (sample) {
                            Text("模拟数据 · 未执行游戏", color = colors.tertiary)
                            TextButton(onClick = toggleSample) { Text("返回真实记录") }
                        }
                        ResultSummary(report, state)
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
            if (report == null || !report.detailed()) {
                item {
                    Paper {
                        Text(if (report == null) "暂时没有任务结果" else "这次只保存了任务总计",
                            style = MaterialTheme.typography.titleMedium)
                        Text("执行任务后，这里会按账号显示结果。",
                            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        if (canPreview) {
                            FilledTonalButton(onClick = toggleSample) { Text("查看双号示例") }
                        }
                    }
                }
            } else {
                val sides = (0..1).filter { report.includes(it) }
                stickyHeader {
                    Row(Modifier.fillMaxWidth()
                        .background(colors.surface, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                        .semantics { heading() }.padding(horizontal = 14.dp, vertical = 14.dp)) {
                        Text(if (sample) "模拟数据" else "执行项目", Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (sample) colors.tertiary else colors.onSurfaceVariant)
                        sides.forEach { side ->
                            Text(Battle.SIDES[side], Modifier.weight(1.25f), textAlign = TextAlign.Center,
                                color = colors.secondary, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
                items(rows, key = { it.label }) { row -> ResultLine(row, sides) }
                item {
                    Spacer(Modifier.fillMaxWidth().height(10.dp)
                        .background(colors.surface, RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)))
                    val run = report.journal
                    if (run.status.partial()) {
                        val scope = if (run.dailyMask() == 1) "" else "两个账号都"
                        Text("${scope}确认开启 100 点宝箱后，花合战才算完成。",
                            Modifier.padding(top = 12.dp), color = colors.tertiary)
                    } else if (!live && !run.successful()) {
                        Text("请核对未确认的项目。助手不会自动重试。",
                            Modifier.padding(top = 12.dp), color = colors.tertiary)
                    }
                    if (run.mode != 2 && !run.renewal()) {
                        Text("庭院事务只记录游戏显示的领取结果，无法逐项确认签到、友情等。",
                            Modifier.padding(top = 12.dp), color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultSummary(report: RunReport, state: RunHistory.Snapshot?) {
    val run = report.journal
    val live = state?.live == true
    val colors = MaterialTheme.colorScheme
    Text(report.title(), style = MaterialTheme.typography.titleLarge)
    Text(run.outcome(live), style = MaterialTheme.typography.titleMedium,
        color = if (live || run.successful()) colors.secondary else colors.tertiary)
    report.realmNotice(live)?.let { Text(it, color = colors.tertiary) }
    if (run.total > 0) {
        val scope = if (report.kind == Battle.LOCAL) "全队" else ""
        val reason = when {
            run.wrapped() -> " · 手动收尾"
            run.limited() -> " · 达到时限"
            else -> ""
        }
        Text(scope + report.progress() + reason)
    }
    if (state != null) {
        val duration = when {
            run.elapsedMs < 0 -> ""
            live -> " · 用时 " + RunSteps.time(maxOf(state.elapsed, run.elapsedMs))
            run.status == RunJournal.Status.ACTIVE -> " · 已记录 " + RunSteps.time(run.elapsedMs)
            else -> " · 用时 " + RunSteps.time(run.elapsedMs)
        }
        Text(run.stamp() + " 开始" + duration, style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant)
        if (state.failed) Text("进度写入失败，请核对游戏内结果。", color = colors.error)
    }
    if (!report.detailed() && run.mode != 2) {
        Text(if (run.yard) "庭院事务已核对" else "庭院事务待核对", color = colors.onSurfaceVariant)
    }
}

@Composable
private fun ResultLine(row: ResultRows.Row, sides: List<Int>) {
    val colors = MaterialTheme.colorScheme
    val cells = sides.map { if (it == 0) row.main else row.clone }
    val description = row.label + sides.indices.joinToString("") { "，" + Battle.SIDES[sides[it]] + cells[it].text }
    Column(Modifier.fillMaxWidth().background(colors.surface).padding(horizontal = 14.dp)) {
        HorizontalDivider(color = colors.outlineVariant)
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description }
            .padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(row.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            cells.forEach { cell ->
                val tone = when (cell.tone) {
                    ResultRows.Tone.CHECK -> colors.tertiary
                    ResultRows.Tone.DONE -> colors.secondary
                    else -> colors.onSurfaceVariant
                }
                Text(cell.text, Modifier.weight(1.25f), color = tone, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
internal fun ProgressCard(h: Hub) {
    val revision = h.surface.revision
    val now = remember(revision) { SystemClock.elapsedRealtime() }
    val a = h.a
    val pending = h.ui.waiting()
    val task = a.bot?.takeIf { pending == null && it.running }
    val path = pending ?: task?.steps
    val login = a.auto.busy()
    if (path == null && !login) {
        val state = remember(h, revision) { RunHistory.read(a) } ?: return
        val run = state.report.journal
        val info = if (state.failed || state.report.needsFullSummary()) state.summary() else buildString {
            append(run.stamp()).append(" · ").append(state.report.title()).append('\n')
            append(run.outcome(state.live))
            if (run.limited()) append(" · 达到时限")
            if (run.wrapped()) append(" · 手动收尾")
            if (run.total > 0) append(" · ").append(state.report.progress())
        }
        Paper(onClick = { h.results() }) {
            ProgressHeader("上次任务", "查看结果  ›")
            Text(info, style = MaterialTheme.typography.bodyMedium)
        }
        return
    }

    val elapsed = if (task == null) "登录用时 " + RunSteps.time(a.auto.window.elapsed(now))
        else "任务用时 " + RunSteps.time(now - task.beganAt)
    if (path == null) {
        Paper(onClick = { h.show(Hub.LOG) }) {
            ProgressHeader("自动登录", elapsed)
            Text("沿用当前区服，进入庭院后保留游戏会话", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }

    val current = if (task == null) path.index(RunSteps.Stage.LOGIN)
        else path.progress(Main.taskStage(task), task.round)
    val title = if (current in path.stages.indices) "执行进度  ${current + 1} / ${path.stages.size}" else "执行进度"
    val hanaPending = task?.hanaPending() == true
    val detail = progressDetail(path, task, now)
    val timer = task?.timer
    val offer = task != null && task.canWrap(timer)
    Paper(onClick = { if (a.auto.busy()) h.show(Hub.LOG) else h.results() }) {
        ProgressHeader(title, elapsed)
        if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodyMedium)
        if (offer && timer != null) {
            // A gesture started during a previous battle must not shorten a new run.
            OutlinedButton(onClick = {
                if (a.visible && a.bot === task && task.canWrap(timer)) {
                    task.requestWrap(timer)
                    h.refresh()
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("本轮后收尾") }
        }
        HorizontalDivider()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth >= 540.dp) 2 else 1
            Column {
                for (first in path.stages.indices step columns) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        repeat(columns) { column ->
                            val i = first + column
                            if (i < path.stages.size) {
                                val stage = path.stages[i]
                                StageLine(stage.label, i, current, stage == RunSteps.Stage.HANA && hanaPending,
                                    Modifier.weight(1f))
                            } else Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressHeader(title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(detail, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelLarge)
    }
}

private fun progressDetail(path: RunSteps, task: Tasks?, now: Long): String {
    val note = when {
        task == null -> if (path.hasBattle) "登录完成后继续，首轮挑战才开始计时" else "自动登录完成后继续"
        task.phase == Tasks.REALM -> task.progress()
        task.timer.wrapRequested() -> "不再续战，按原设置收尾"
        task.timer.expired(now) && task.round < path.rounds -> "已到时，不再开新局"
        Main.waiting(task) -> RunSteps.Notice.WAIT.home
        else -> ""
    }
    if (!path.hasBattle) return note
    return buildString {
        append("已结算 ${task?.results ?: 0} / ${path.rounds} 轮")
        if (task != null && task.timer.started()) append(" · 挑战 " + RunSteps.time(task.timer.elapsed(now)))
        if (path.minutes > 0) append(" · 限时 ${path.minutes} 分钟")
        if (note.isNotEmpty()) append('\n').append(note)
    }
}

@Composable
private fun StageLine(label: String, index: Int, current: Int, hanaPending: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val partial = index < current && hanaPending
    val active = index == current
    val done = index < current && !partial
    val tone = when {
        partial -> colors.tertiary
        active -> colors.primary
        done -> colors.secondary
        else -> colors.onSurfaceVariant
    }
    val tag = when {
        partial -> "未完成"
        active -> "进行中"
        done -> "已完成"
        else -> "待执行"
    }
    Row(modifier.heightIn(min = 38.dp).clearAndSetSemantics { contentDescription = "$label，$tag" },
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).background(tone.copy(alpha = .12f), CircleShape),
            contentAlignment = Alignment.Center) {
            Text(if (done) "✓" else if (partial) "!" else (index + 1).toString(),
                style = MaterialTheme.typography.labelMedium, color = tone)
        }
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
        Text(tag, style = MaterialTheme.typography.labelMedium, color = tone)
    }
}
