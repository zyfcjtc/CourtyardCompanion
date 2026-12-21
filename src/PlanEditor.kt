package dev.y700.duallab

import android.os.SystemClock
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
                if (o.hana) Quiet(if (o.close) "花合战未满 100 点时，记录进度后也会关闭游戏。" else "核对花合战 100 点宝箱是否开启。")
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
    val realmEdits = remember(d) { RealmEdits(d) }
    val form = remember(d, version) { Form(d) { version++; error = null } }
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
            if (!d.quick && mask != 0) RealmEditor(h, form, realmEdits, mask, wide)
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
private fun RealmEditor(h: Hub, form: Form, edits: RealmEdits, mask: Int, wide: Boolean) {
    val scope = h.ui.dailyScope(mask)
    if (scope.isEmpty()) return
    val d = form.draft
    val options = d.realm(scope)
    val paired = mask == 3
    val sides = List(if (paired) 2 else 1) { edits.read(scope, it) }
    var active by remember(d, scope) {
        mutableIntStateOf(if (options.side(1).enabled() && !options.side(0).enabled()) 1 else 0)
    }
    var open by remember(d, scope) { mutableStateOf(false) }
    fun change(action: () -> Unit) = form.update {
        if (participants() == mask && h.ui.dailyScope(mask) == scope) action()
    }
    Paper {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Section("结界管理")
            Box(Modifier.weight(1f))
            Text(if (open) "收起" else "展开", color = MaterialTheme.colorScheme.primary)
        }
        if (!open) {
            sides.forEachIndexed { i, side ->
                val jobs = side.summary(i, options.remind(i))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(Battle.SIDES[i], style = MaterialTheme.typography.bodyMedium)
                    Quiet(jobs.joinToString("\n").ifEmpty { "未开启" }, Modifier.weight(1f))
                }
            }
        } else {
            val account = @Composable { i: Int ->
                key(scope, i) {
                    RealmAccount(i, sides[i], paired, options.remind(i),
                        remind = { on -> change { edits.remind(scope, i, on) } },
                        save = { edit -> change { edits.change(scope, i, edit) } })
                }
            }
            when {
                !paired -> account(0)
                wide -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    for (i in 0..1) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(h.a.dashboard.name(i), color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleMedium)
                        account(i)
                    }
                }
                else -> {
                    val labels = sides.mapIndexed { i, side -> side.tabLabel(h.a.dashboard.name(i)) }
                    RealmTabs(labels, active) { active = it }
                    account(active)
                }
            }
            if (options.enabled()) {
                val alerts = remember(h.surface.revision) { RealmReminders.failureEnabled(h.a) }
                val due = !options.remind || remember(h.surface.revision) { RealmReminders.enabled(h.a) }
                val hint = when {
                    !alerts && !due -> "请允许应用通知，开启「结界异常」和「结界到期提醒」。"
                    !alerts -> "请允许「结界异常」通知，了解任务是否继续。"
                    !due -> "请开启「结界到期提醒」。"
                    else -> "结界任务异常时，会通知你日常是否继续。"
                }
                SettingLink("结界通知", hint) {
                    RealmReminders.prepareFailureChannel(h.a)
                    h.changeNotifications()
                }
            }
            if (options.remind) {
                Quiet("首次运行方案并读到倒计时后才会设置提醒。" +
                    if (paired) "点通知登录双号，只检查对应账号，完成后关闭两边游戏。"
                    else "点通知检查本体的结界任务，完成后关闭游戏。")
                if (sides.indices.any { options.remind(it) && sides[it].cardOn })
                    Quiet("续挂只补空位，保留生效中或已手选的结界卡。")
            }
        }
    }
}

private val cardKinds = arrayOf("太鼓优先", "斗鱼优先", "仅太鼓", "仅斗鱼")
private val realmCategories = arrayOf("N", "R", "SR", "SSR", "SP", "UR", "素材")
private val realmPositions = Array(8) { if (it == 0) "自动选未满级" else "第 ${it} 格" }

private val growthActions = arrayOf("补空位", "替换满级式神", "补空位并替换满级式神")

private fun categoryLabel(index: Int) = realmCategories[index] + if (index == RealmOptions.MATERIAL) "" else " 卡"

// Conditions live in the current editor even while a task is off. Only enabledSide() reaches the plan.
private data class RealmFields(
    val cardOn: Boolean, val fosterOn: Boolean, val growOn: Boolean,
    val card: RealmOptions.Rule, val foster: RealmOptions.Rule,
    val target: Int, val category: Int, val position: Int, val cross: Boolean, val scanAll: Boolean,
    val growth: Int, val growCategory: Int
) {
    constructor(s: RealmOptions.Side, paired: Boolean) : this(
        s.card != null, s.foster != null, s.grow(),
        s.card ?: RealmOptions.Rule(RealmOptions.TAIKO, 4, true),
        s.foster ?: RealmOptions.Rule(RealmOptions.TAIKO, 4, true),
        if (paired) s.target else RealmOptions.FRIENDS, s.category, s.position, s.cross, s.scanAll,
        when { s.fill && s.replaceMax -> 2; s.replaceMax -> 1; else -> 0 }, s.growCategory
    )

    fun enabledSide() = RealmOptions.Side(card.takeIf { cardOn }, foster.takeIf { fosterOn },
        target, category, position, cross, scanAll, growCategory, growOn && growth != 1, growOn && growth != 0)

    fun tabLabel(name: String): String {
        val count = listOf(cardOn, fosterOn, growOn).count { it }
        return "$name · " + if (count == 0) "未开启" else "$count 项"
    }
    val timers get() = when {
        cardOn && fosterOn -> "挂卡和寄养"
        cardOn -> "挂卡"
        fosterOn -> "寄养"
        else -> ""
    }
    fun targets(i: Int): Array<String> {
        val peer = Battle.SIDES[1 - i]
        return arrayOf("只寄到$peer", "优先寄到$peer", "自动选择好友")
    }
    val cardLabel get() = cardKinds[card.kind] + " · " +
        if (card.stars == 6) "仅 6 星" else "${card.stars} 星起"
    fun fosterLabel(i: Int) = targets(i)[target] + " · " + categoryLabel(category) + " · " + realmPositions[position]
    val growLabel get() = growthActions[growth] + " · " + categoryLabel(growCategory)
    fun summary(i: Int, reminder: Boolean = false) = buildList {
        if (cardOn) add("挂卡 · $cardLabel")
        if (fosterOn) add(fosterLabel(i))
        if (growOn) add(RealmOptions.GROW_LABEL + " · " + growLabel)
        if (reminder && timers.isNotEmpty()) add(timers + "到期提醒")
    }
}

private class RealmEdits(private val draft: PlanDraft) {
    private val choices = mutableMapOf<Pair<String, Int>, RealmFields>()
    fun read(scope: String, index: Int) = choices[scope to index]
        ?: RealmFields(draft.realm(scope).side(index), draft.participants() == 3)

    fun change(scope: String, index: Int, edit: RealmFields.() -> RealmFields) {
        val next = read(scope, index).edit()
        draft.setRealm(scope, draft.realm(scope).replace(index, next.enabledSide()))
        choices[scope to index] = next
    }

    fun remind(scope: String, index: Int, on: Boolean) {
        val current = draft.realm(scope)
        if (current.side(index).timed()) draft.setRealm(scope, current.withReminder(index, on))
    }
}

private fun RealmOptions.Rule.copy(
    kind: Int = this.kind, stars: Int = this.stars, byYield: Boolean = this.byYield,
    minJade: Int = this.minJade, minStamina: Int = this.minStamina
) = RealmOptions.Rule(kind, stars, byYield, minJade, minStamina)

@Composable
private fun RealmTabs(labels: List<String>, active: Int, select: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surfaceContainerLow)
        .selectableGroup().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        for (i in 0..1) {
            val selected = active == i
            Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                .background(if (selected) colors.primaryContainer else colors.surfaceContainerLow)
                .selectable(selected, role = Role.Tab) { select(i) }.heightIn(min = 48.dp).padding(6.dp),
                contentAlignment = Alignment.Center) {
                Text((if (selected) "✓  " else "") + labels[i], textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun RealmRow(account: String, title: String, summary: String, on: Boolean, toggle: (Boolean) -> Unit,
                     expanded: Boolean = false, edit: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        val heading = Modifier.weight(1f)
        val target = if (edit == null) heading else heading.clickable(
            onClickLabel = if (expanded) "收起条件" else "编辑条件", role = Role.Button, onClick = edit)
        Row(target.heightIn(min = 48.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(summary, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            if (edit != null) Icon(Icons.Default.ArrowDropDown, null, Modifier.rotate(if (expanded) 180f else 0f),
                tint = colors.onSurfaceVariant)
        }
        Switch(checked = on, onCheckedChange = toggle, modifier = Modifier.semantics {
            contentDescription = "$account · $title"
        })
    }
}

@Composable
private fun RealmAccount(index: Int, side: RealmFields, paired: Boolean, reminder: Boolean,
                         remind: (Boolean) -> Unit, save: (RealmFields.() -> RealmFields) -> Unit) {
    var expanded by remember { mutableIntStateOf(0) }
    fun toggle(section: Int) { expanded = if (expanded == section) 0 else section }
    val account = Battle.SIDES[index]
    RealmRow(account, "自动挂卡", if (side.cardOn) side.cardLabel else "未开启", side.cardOn,
        { save { copy(cardOn = it) } }, expanded == 1) { toggle(1) }
    if (expanded == 1) {
        CardRule(side.card, false) { change -> save { copy(card = change(card)) } }
    }
    HorizontalDivider()
    RealmRow(account, "自动寄养", if (side.fosterOn) side.fosterLabel(index) else "未开启", side.fosterOn,
        { save { copy(fosterOn = it) } }, expanded == 2) { toggle(2) }
    if (expanded == 2) {
        val friends = side.target != RealmOptions.PEER
        if (paired) Picker("寄养对象", side.targets(index), side.target) { save { copy(target = it) } }
        if (friends) {
            Picker("好友范围", arrayOf("同区好友", "跨区好友"), if (side.cross) 1 else 0) { save { copy(cross = it == 1) } }
            if (side.target == RealmOptions.PEER_FIRST) Quiet("另一账号没有合适位置时，再查找所选范围内的好友。")
        } else Quiet("只在同区查找另一账号，没有合适位置就跳过。")
        PairFields({
            Picker("寄养式神", realmCategories, side.category) { save { copy(category = it) } }
        }, {
            Picker("选择方式", realmPositions, side.position) { save { copy(position = it) } }
        })
        if (side.position == 0) Quiet("优先选当前页等级最低的可用式神，同级选靠左的。")
        else Quiet("只看首排第 ${side.position} 格。到期续寄时，无法核对上次的式神就跳过。")
        CardRule(side.foster, true, scanAll = friends && side.scanAll,
            scan = if (friends) { on -> save { copy(scanAll = on) } } else null
        ) { change -> save { copy(foster = change(foster)) } }
    }
    HorizontalDivider()
    RealmRow(account, RealmOptions.GROW_LABEL, if (side.growOn) side.growLabel else "未开启", side.growOn,
        { save { copy(growOn = it) } }, expanded == 3) { toggle(3) }
    if (expanded == 3) {
        Picker("育成操作", growthActions, side.growth) { save { copy(growth = it) } }
        Picker("育成式神", realmCategories, side.growCategory) { save { copy(growCategory = it) } }
        Quiet(when (side.growth) {
            0 -> "只用未满级式神补空位，保留已放入的式神。"
            1 -> "已有空位时跳过替换。卸下满级式神后若候选变化，可能留下空位。"
            else -> "先补空位再替换。卸下满级式神后若候选变化，可能留下空位。"
        })
    }
    if (side.timers.isNotEmpty()) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(horizontal = 12.dp, vertical = 4.dp)) {
            RealmRow(account, "到期提醒", "$account · ${side.timers}到期时通知", reminder, remind)
        }
    }
}

@Composable
private fun MinimumIncome(label: String, amount: Int, save: (Int) -> Unit) {
    Input(label, amount.takeIf { it > 0 }?.toString().orEmpty(), { text ->
        if (text.all { it in '0'..'9' }) save(text.toIntOrNull() ?: 0)
    }, limit = 3, numbers = true, hint = "不限")
}

@Composable
private fun CardRule(rule: RealmOptions.Rule, foster: Boolean, scanAll: Boolean = false,
                     scan: ((Boolean) -> Unit)? = null, save: ((RealmOptions.Rule) -> RealmOptions.Rule) -> Unit) {
    PairFields({
        Picker(if (foster) "寄养卡种" else "卡种", cardKinds, rule.kind) { value -> save { it.copy(kind = value) } }
    }, {
        Picker("最低星级", arrayOf("四星", "五星", "六星"), rule.stars - RealmOptions.MIN_STARS) { value ->
            save { it.copy(stars = value + RealmOptions.MIN_STARS) }
        }
    })
    Quiet(when (rule.kind) {
        RealmOptions.TAIKO -> "没有合适的太鼓时改选斗鱼。"
        RealmOptions.FISH -> "没有合适的斗鱼时改选太鼓。"
        else -> "没有合适的卡就跳过。"
    })
    var more by remember { mutableStateOf(false) }
    val custom = !rule.byYield || scanAll || (rule.kind != RealmOptions.FISH_ONLY && rule.minJade > 0) ||
        (rule.kind != RealmOptions.TAIKO_ONLY && rule.minStamina > 0)
    Row(Modifier.fillMaxWidth().clickable { more = !more }.heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(if (custom) "更多条件 · 已设置" else "更多条件", Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
        Icon(Icons.Default.ArrowDropDown, null, Modifier.rotate(if (more) 180f else 0f))
    }
    if (!more) return
    if (scan != null) {
        SettingSwitch("全列表择优", scanAll, toggle = scan)
        if (!scanAll) Quiet("在首个有达标首选卡的好友页内择优。")
    }
    Picker("同卡种排序", arrayOf("收益优先", "星级优先"), if (rule.byYield) 0 else 1) { value ->
        save { it.copy(byYield = value == 0) }
    }
    if (!foster) Quiet("在首个有达标卡的页面内择优。")
    val unit = if (foster) " / 6 小时" else " / 小时"
    Quiet("最低收益，留空不限")
    val jade = @Composable { MinimumIncome("太鼓勾玉$unit", rule.minJade) { value -> save { it.copy(minJade = value) } } }
    val stamina = @Composable { MinimumIncome("斗鱼体力$unit", rule.minStamina) { value -> save { it.copy(minStamina = value) } } }
    when (rule.kind) {
        RealmOptions.TAIKO_ONLY -> jade()
        RealmOptions.FISH_ONLY -> stamina()
        else -> PairFields(jade, stamina)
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
                    Quiet(RunPlan.positionHint() + "，按游戏里已保存的队伍顺序填写。")
                    if (team.legacy) Quiet("旧方案请重新填写编号。")
                    SettingSwitch("套用预设御魂", team.swap, warning = "请先保存该队的御魂预设。换装可能转移其他式神的御魂或契灵。") {
                        form.update { team.swap = it }
                    }
                }
            }
        }
    }
}
