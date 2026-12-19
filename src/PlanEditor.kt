package dev.y700.duallab

import android.os.SystemClock
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp

/** Overrides live for the selected plan only. They are never written to PlanStore. */
internal class LaunchOptions(
    val key: String, plan: RunPlan?, val mask: Int, val panel: Boolean,
    claim: Boolean = mask != 0
) {
    constructor(key: String, plan: RunPlan?, taskMask: Int) : this(
        key, plan, plan?.dailyMask() ?: taskMask,
        plan?.battle?.autoTeam() ?: ((plan?.dailyMask() ?: taskMask) == 3), plan?.yard == true
    )
    val each = plan?.battle?.kind == Battle.BOTH
    var rounds by mutableStateOf(plan?.takeUnless { it.dailyOnly() }?.rounds?.toString())
    var minutes by mutableStateOf(plan?.minutes?.takeIf { it > 0 }?.toString().orEmpty())
    var expanded by mutableStateOf(false)
    var hana by mutableStateOf(claim && mask != 0)
    var close by mutableStateOf(false)
    var dark by mutableStateOf(false)

    fun launch(h: Hub, saved: RunPlan?, quick: Boolean): Boolean {
        return try {
            val count = rounds?.let { PlanDraft.count(it) } ?: saved?.rounds ?: 1
            val limit = if (rounds == null) saved?.minutes ?: 0 else RunPlan.parseMinutes(minutes)
            h.ui.start(saved, count, limit, hana, close, dark, quick, mask)
        } catch (bad: IllegalArgumentException) {
            expanded = true
            h.ui.toast(bad.message)
            false
        }
    }
}

@Composable
internal fun LaunchSettings(h: Hub, options: LaunchOptions, editor: Boolean) {
    val o = options
    if (o.rounds == null && o.mask == 0 && !o.panel) return
    val tested = h.a.panelRun.tested()
    Paper {
        Row(Modifier.fillMaxWidth().clickable { o.expanded = !o.expanded }.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Section("运行设置")
            val summary = buildList {
                if (o.rounds != null) {
                    add((if (o.each) "每号 " else "") + o.rounds.orEmpty().ifBlank { "未填" } + " 轮")
                    if (o.minutes.isNotBlank() && o.minutes != "0") add(o.minutes + " 分钟")
                }
                if (o.hana) add("红包和花合战")
                if (o.close) add("关闭游戏")
                if (o.dark) add("关屏")
            }
            Quiet(if (o.expanded) "" else summary.joinToString(" · ").ifBlank { "未启用" }, Modifier.weight(1f))
            Text(if (o.expanded) "收起" else "展开", color = MaterialTheme.colorScheme.primary)
        }
        if (o.expanded) {
            if (editor) Quiet("以下选项仅用于这次启动，不随方案保存。")
            if (o.rounds != null) Limits(o.each, o.rounds.orEmpty(), o.minutes, { o.rounds = it }, { o.minutes = it })
            if (o.mask != 0) {
                SettingSwitch("领取每日红包和花合战奖励", o.hana) { o.hana = it }
                if (o.hana) Quiet("核对花合战 100 点宝箱是否开启。")
                SettingSwitch(if (o.mask == 1) "完成后关闭本体" else "完成后关闭本体和分身", o.close) { o.close = it }
            }
            if (o.panel) {
                SettingSwitch("进入庭院后关屏 · 实验", o.dark, tested) { o.dark = it }
                Quiet(if (tested) PanelRun.HELP + " 最长 30 分钟，超时仅恢复显示。" else "先到设置中的「关屏运行」完成本机自检。")
            }
        }
    }
}

@Composable
private fun Input(label: String, value: String, onValue: (String) -> Unit, modifier: Modifier = Modifier,
                  limit: Int = 10, numbers: Boolean = false, hint: String = "") {
    OutlinedTextField(value, { if (it.length <= limit) onValue(it) },
        modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        placeholder = { if (hint.isNotEmpty()) Text(hint) },
        keyboardOptions = KeyboardOptions(keyboardType = if (numbers) KeyboardType.Number else KeyboardType.Text,
            imeAction = ImeAction.Done, autoCorrectEnabled = false),
        shape = RoundedCornerShape(12.dp))
}

@Composable
private fun PairFields(first: @Composable () -> Unit, second: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 260.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { first(); second() }
        } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { first() }
            Box(Modifier.weight(1f)) { second() }
        }
    }
}

@Composable
private fun Limits(each: Boolean, rounds: String, minutes: String, onRuns: (String) -> Unit, onMinutes: (String) -> Unit) {
    PairFields({
        Input(if (each) "每号最多轮数" else "最多轮数", rounds, onRuns, numbers = true)
    }, {
        Input(if (each) "共用限时（分钟）" else "限时（分钟）", minutes, onMinutes, numbers = true, hint = "不限")
    })
}

@Composable
private fun Picker(label: String?, items: Array<String>, selected: Int,
                   shortLabel: String? = null, select: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (label != null) Text(label, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Box {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surfaceVariant)
                .heightIn(min = 50.dp).clickable { open = true }.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(shortLabel ?: items[selected], Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Icon(Icons.Default.ArrowDropDown, null)
            }
            DropdownMenu(open, { open = false }) {
                items.forEachIndexed { i, name ->
                    DropdownMenuItem({ Text(name, color = if (i == selected) colors.primary else colors.onSurface) },
                        onClick = { open = false; select(i) })
                }
            }
        }
    }
}

// Keep Android-independent draft validation testable on the JVM. Each mutation publishes
// a new form revision, so changing a dropdown and immediately saving sees the same data.
private class Form(val draft: PlanDraft, private val changed: () -> Unit) {
    fun update(action: PlanDraft.() -> Unit) { draft.action(); changed() }
}

@Composable
internal fun PlanEditor(h: Hub, session: PlanManager.EditorSession, wide: Boolean) {
    val d = remember(session) { PlanDraft(session.original, session.duplicate, session.quick, session.paired) }
    var version by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    val form = remember(version) { Form(d) { version++; error = null } }
    val mask = d.participants()
    val panel = d.panel()
    val options = remember(mask, panel) { LaunchOptions("", null, mask, panel) }
    val focus = LocalFocusManager.current
    val scroll = rememberScrollState()
    val title = when {
        session.quick -> "刷绘卷"
        session.duplicate -> "复制方案"
        session.original != null -> "编辑方案"
        else -> "新建方案"
    }
    fun submit(start: Boolean) {
        if (h.tab != Hub.EDITOR || h.editor !== session || h.justStarted()) return
        if (start) h.lastStart = SystemClock.elapsedRealtime()
        focus.clearFocus()
        if (start && h.a.uiPreview) {
            error = "界面预览不会启动游戏。"
            return
        }
        try {
            session.check()
            val scope = if (d.fight) h.ui.scope(d.selection(false)) else h.ui.dailyScope(d.dailyMask)
            val saved = d.build(scope)
            session.store(saved)
            if (!start) {
                h.cancelEditor()
                h.ui.toast("已保存「" + saved.name + "」")
            } else if (options.launch(h, saved, session.quick)) {
                h.started()
                h.show(Hub.HOME)
            } else {
                val status = if (session.quick) "已保留本次配置" else "方案已保存"
                error = "$status，未启动。" + if (options.dark && !h.a.panelRun.fullScreen())
                    "关屏运行需要保持全屏。" else "请检查服务连接和运行设置后重试。"
            }
        } catch (bad: IllegalArgumentException) { error = bad.message }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically) {
            Back { h.cancelEditor() }
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            if (scroll.canScrollForward) {
                Text("上滑查看更多", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!d.quick) {
                Paper {
                    Input("方案名称", d.name, { form.update { name = it } }, limit = RunPlan.MAX_NAME)
                    if (!d.fight) {
                        Section("庭院一键完成")
                        if (d.paired) Picker("日常账号", arrayOf("本体", "本体和分身"), if (d.dailyMask == 3) 1 else 0) {
                            form.update { dailyMask = if (it == 0) 1 else 3 }
                        } else Quiet("仅本体")
                    } else {
                        SettingSwitch("庭院一键完成", d.daily(), d.selection(true).supportsDaily()) { form.update { d.setDaily(it) } }
                    }
                }
            }
            Paper {
                if (!d.quick) SettingSwitch("刷副本", d.fight) { form.update { fight(it) } }
                if (d.fight) {
                    if (!d.quick) HorizontalDivider()
                    Split(wide, left = { Dungeon(h, form) }, right = { Teams(h, form) })
                }
            }
            LaunchSettings(h, options, editor = true)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        error?.let { Text(it, Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium) }
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!d.quick) OutlinedButton({ submit(false) }, Modifier.weight(1f).heightIn(min = 50.dp)) { Text("保存") }
            Button({ submit(true) }, Modifier.weight(1.4f).heightIn(min = 50.dp)) {
                Text(if (d.quick) "开始刷绘卷" else "保存并开始")
            }
        }
    }
}

@Composable
private fun Dungeon(h: Hub, form: Form) {
    val d = form.draft
    val t = d.target()
    val spec = Battle.spec(d.section)
    val b = d.selection(true)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PairFields({
            Picker("副本", Battle.DUNGEONS, d.section) { form.update { section = it } }
        }, {
            BoxWithConstraints {
                val short = if (spec.id == Battle.OROCHI && maxWidth < 188.dp * LocalDensity.current.fontScale)
                    spec.choices(false)[t.target] else null
                Picker(spec.targetLabel, spec.choices(), t.target, short) { form.update { t.target = it } }
            }
        })
        if (spec.floorCount > 0) Picker("层数", spec.floors(), t.floor - 1) { form.update { t.floor = it + 1 } }
        if (d.paired) {
            val account = @Composable {
                if (t.mode == Battle.SOLO) {
                    Picker("单刷账号", arrayOf("本体", "分身", "两个号各自单刷"), t.solo) {
                        form.update { t.solo = it }
                    }
                } else Picker("队长", Battle.SIDES, t.leader) { form.update { t.leader = it } }
            }
            if (spec.supportsTeam) PairFields({
                Picker("模式", arrayOf("组队 · 双号", "组队 · 好友", "单刷"), t.mode) {
                    form.update { t.mode = it }
                }
            }, account) else account()
            if (!d.quick && !b.supportsDaily()) Quiet("庭院一键完成仅支持本体单刷或双号组队。")
            if (!d.quick && b.kind == Battle.LOCAL && d.dailyAccounts == 1)
                Quiet("此前仅为本体开启了庭院一键完成。若要两个号都执行，请在上方重新开启。")
            if (b.kind == Battle.FRIEND) Input("好友昵称", t.friend, { form.update { t.friend = it } }, limit = 64, hint = "供手动核对")
        }
        Quiet(h.ui.modeHint(b))
        Limits(b.kind == Battle.BOTH, d.rounds, d.minutes, { form.update { rounds = it } }, { form.update { minutes = it } })
        Quiet("首轮开始计时，达到任一上限后不再开新局。")
    }
}

@Composable
private fun Teams(h: Hub, form: Form) {
    val d = form.draft
    val b = d.selection(true)
    val scope = h.ui.scope(b)
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Section("阵容与御魂")
        for (i in 0..1) if (b.uses(i)) {
            val team = d.team(b, i, scope)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, colors.outlineVariant,
                RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                PairFields({
                    Column(Modifier.heightIn(min = 50.dp), verticalArrangement = Arrangement.Center) {
                        Text(h.a.dashboard.name(i))
                        Text(h.ui.role(b, i), color = colors.tertiary, style = MaterialTheme.typography.labelLarge)
                    }
                }, {
                    Picker(null, arrayOf("沿用当前阵容和御魂", "按编号选择阵容"), if (team.numbered) 1 else 0,
                        if (team.numbered) "编号选队" else "沿用当前") {
                        form.update { team.numbered = it == 1 }
                    }
                })
                if (team.numbered) {
                    Input(Battle.SIDES[i] + "分组与队伍（例 2,2）", team.position,
                        { form.update { team.position = it } }, limit = 32)
                    Quiet(RunPlan.positionHint() + "，按游戏内顺序")
                    if (team.legacy) Quiet("旧方案请重新填写编号。")
                    SettingSwitch("套用预设御魂", team.swap, warning = "可能转移其他式神的御魂或契灵。") {
                        form.update { team.swap = it }
                    }
                }
            }
        }
    }
}
