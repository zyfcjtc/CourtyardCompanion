package dev.y700.duallab

// Only the visible view, clock and inputs are simulated. The submit and launch
// functions, session, plan store, debounce and start gate come from production.
private class Options(val mask: Int) {
    val rounds: String? = null
    val minutes = ""
    val hana = false
    val close = false
    var dark = true
    var expanded = false
    /* Production launch */
}

private fun retry(quick: Boolean) {
    val a = Main()
    val session = a.plans.EditorSession(null, false, quick)
    val h = Hub(a, session)
    val d = PlanDraft(null, false, quick, true)
    val options = Options(d.participants())
    val focus = object { fun clearFocus() {} }
    var error: String? = null
    /* Production submit */

    // A real start rejection after store() succeeded. No login may be queued.
    SystemClock.now = 1000
    a.panelRun.fullScreen = false
    submit(true)
    check(h.tab == Hub.EDITOR && h.lastStart == 1000L) {
        "T13 rejected start: tab=" + h.tab + " lastStart=" + h.lastStart
    }
    check(!error.isNullOrBlank() && a.auto.calls == 0)
    val saves = a.hub.saves
    check(saves == if (quick) 0 else 1)
    val id = a.hub.last
    options.dark = false
    SystemClock.now += 649
    submit(true)
    check(h.tab == Hub.EDITOR && a.auto.calls == 0 && a.hub.saves == saves)
    SystemClock.now++
    submit(true)
    check(h.tab == Hub.HOME && a.auto.calls == 1 && h.lastStart == 1650L)
    check(a.hub.last == id && a.hub.saves == saves * 2)
}

/* Production form */

/* Production realm editor */

private fun realmEditor() {
    val draft = PlanDraft(null, false, false, true)
    draft.fight(false)
    val pair = RunPlan.dailyScope(0, 900, "甲", "乙", 3)
    val solo = RunPlan.dailyScope(0, 900, "甲", "乙", 1)
    val edits = RealmEdits(draft)
    val plain = draft.build(pair).encode()
    check((0..1).all { !edits.read(pair, it).growOn && !draft.realm(pair).side(it).grow() })
    check(edits.read(pair, 0).summary(0).isEmpty())
    check(edits.read(pair, 1).targets(1)[0] == "只寄到本体")
    check(edits.read(pair, 0).targets(0)[1] == "优先寄到分身")
    val card = RealmOptions.Rule(RealmOptions.FISH_ONLY, 6, false, 0, 18)
    val away = RealmOptions.Rule(RealmOptions.TAIKO_ONLY, 5, true, 50, 0)
    edits.change(pair, 0) { copy(card = card, foster = away, category = RealmOptions.UR,
        target = RealmOptions.PEER_FIRST, cross = true, scanAll = true, position = 7,
        growth = 1, growCategory = RealmOptions.MATERIAL) }
    check(draft.build(pair).encode() == plain) { "Editing disabled tasks cannot enable them" }
    check(edits.read(pair, 0).summary(0).isEmpty())
    edits.change(pair, 1) { copy(fosterOn = true, growOn = true) }
    val clone = draft.realm(pair).side(1)
    check(clone.target == RealmOptions.PEER && clone.category == RealmOptions.N && clone.fill && !clone.replaceMax)
    check(edits.read(pair, 1).summary(1).contains("只寄到本体 · N 卡 · 自动选未满级"))
    check(edits.read(pair, 1).summary(1).contains("自家育成（实验） · 补空位 · N 卡"))
    check(!edits.read(pair, 0).growOn)
    edits.change(pair, 0) { copy(cardOn = true, fosterOn = true, growOn = true) }
    val summary = edits.read(pair, 0).summary(0)
    check(summary.size == 3 && summary[0].contains("仅斗鱼 · 仅 6 星") &&
        summary[1] == "优先寄到分身 · UR 卡 · 第 7 格" && summary[2] == "自家育成（实验） · 替换满级式神 · 素材")
    check(edits.read(pair, 0).tabLabel("本体") == "本体 · 3 项")
    check(edits.read(pair, 1).tabLabel("分身") == "分身 · 2 项")
    edits.remind(pair, 0, true)
    edits.remind(pair, 1, true)
    check(edits.read(pair, 0).summary(0, true).last() == "挂卡和寄养到期提醒")
    val saved = draft.build(pair)
    val copy = PlanDraft(RunPlan.decode(saved.encode()), false, false, true)
    val reload = RealmEdits(copy)
    check(reload.read(pair, 0).summary(0) == summary)
    reload.change(pair, 0) { copy(cardOn = false) }
    check(copy.realm(pair).remind(0))
    reload.change(pair, 0) { copy(fosterOn = false, growOn = false) }
    reload.remind(pair, 0, true) // A late tap after both timed actions were switched off.
    check(reload.read(pair, 0).tabLabel("本体") == "本体 · 未开启")
    check(!copy.realm(pair).side(0).enabled() && !copy.realm(pair).remind(0) && copy.realm(pair).remind(1))
    check(reload.read(pair, 0).summary(0).isEmpty())
    copy.dailyMask = 1
    check(reload.read(solo, 0).target == RealmOptions.FRIENDS && !copy.realm(solo).enabled())
    reload.change(solo, 0) { copy(fosterOn = true, growth = 2, growOn = true) }
    check(copy.build(solo).realm.side(0).let { it.fill && it.replaceMax && it.target == RealmOptions.FRIENDS })
    copy.dailyMask = 3
    val renamed = RunPlan.dailyScope(0, 900, "甲", "丙", 3)
    check(reload.read(renamed, 0).category == RealmOptions.N && !copy.realm(renamed).enabled())
    reload.change(pair, 0) { copy(cardOn = true, fosterOn = true, growOn = true) }
    check(!copy.realm(pair).remind(0) && copy.realm(pair).remind(1))
    check(copy.build(pair).withRealm(copy.realm(pair).withReminder(0, true)).encode() == saved.encode()) {
        "Restoring all choices and explicitly enabling the reminder must preserve the plan byte for byte"
    }
    reload.change(pair, 0) { copy(target = RealmOptions.PEER) }
    check(!copy.realm(pair).side(0).cross && !copy.realm(pair).side(0).scanAll)
    reload.change(pair, 0) { copy(target = RealmOptions.FRIENDS) }
    check(copy.realm(pair).side(0).cross && copy.realm(pair).side(0).scanAll)
    check(RealmEdits(PlanDraft(null, false, false, true).apply { fight(false) }).read(pair, 0).category == RealmOptions.N)
    println("Realm editor: inactive edits, directions, independent sides, reminders and saved choices passed")
}

private fun dailyCallbacks() {
    val d = PlanDraft(null, false, false, true)
    val form = Form(d) {}
    val t = d.target()
    fun solo(it: Int) = /* 单刷账号 */
    fun mode(it: Int) = /* 模式 */
    fun toggle(it: Boolean) = /* 庭院一键完成 */
    toggle(true)
    mode(Battle.SOLO)
    check(d.participants() == 1) { "daily lost after switching to owner" }
    solo(1)
    check(d.participants() == 0)
    solo(0)
    check(d.participants() == 1)
    mode(Battle.LOCAL)
    check(d.participants() == 3)
}

private fun taskDetail(route: RunSteps?): String {
    val h = object { fun detail() = "待机" }
    /* Production detail */
    return detail
}

private fun home() {
    val checkOnly = RunSteps("本体结界检查", null, 0, 0, true, true, false, true, true, true, true)
    check(taskDetail(checkOnly) == "仅执行该账号已开启的结界任务") { taskDetail(checkOnly) }
    val daily = RunSteps("双号日常", null, 0, 0, true, true, false, true, true, true, false)
    check(taskDetail(daily) == "庭院事务一键完成")
    check(taskDetail(null) == "待机")
    val a = Main()
    a.active = false
    val h = Hub(a, null)
    fun buttons(mode: Hub.Controls, paired: Boolean): String {
        val shown = h.current
        val selected = h.selected
        /* Production label */
        /* Production action */
        return "$label / $action"
    }
    val idle = Hub.Controls.IDLE
    val pairLogin = buttons(idle, true)
    val soloLogin = buttons(idle, false)
    check(buttons(Hub.Controls.RUNNING, true) == "停止任务 / 转入后台")
    check(h.state() == "准备就绪")
    h.selected = Hub.DAILY
    check(buttons(idle, true) == "双号后台登录 / 开始 · 双号日常")
    val plan = RunPlan.dailyOnly("", "双人计划", 3, a.plans.dailyScope(3))
    h.selected = plan.id
    h.current = Hub.Label(plan, a.plans.invalid(plan))
    check(buttons(idle, true) == "双号后台登录 / 开始 · 双人计划")
    a.dashboard.current = a.dashboard.current.withClones(false)
    h.current = Hub.Label(plan, a.plans.invalid(plan))
    val unavailable = h.state()
    check(buttons(idle, false) == "后台登录 / 选择其他任务")
    a.active = true
    check(h.state() == "session")
    a.active = false
    a.slots[0].user = -1
    check(h.state() == "未检测到游戏")
    a.dashboard.current = null
    check(h.state() == "正在检测实例")
    a.dashboard.failed = true
    check(h.state() == "检测失败，请重试")
    a.bridge = null
    check(h.state() == "等待 Shizuku")
    check(unavailable == "方案不可用" && pairLogin == "后台登录 / 前台登录" && soloLogin == pairLogin) {
        "Home: unavailable=$unavailable, pair=$pairLogin, solo=$soloLogin"
    }
}

private fun preparationGuide() {
    val a = Main()
    val h = Hub(a, null)
    for (action in listOf(RealmReminders.CHECK, Keep.CONSOLE, "external")) {
        h.openInitial(action)
        check(h.tab == Hub.HOME && h.prefs.values.isEmpty())
    }
    a.uiPreview = true
    h.openInitial(Intent.ACTION_MAIN)
    check(h.tab == Hub.HOME)
    a.uiPreview = false
    h.plans.values["existing"] = true
    h.openInitial(Intent.ACTION_MAIN)
    check(h.tab == Hub.HOME)
    h.plans.values.clear()
    h.prefs.values[Hub.KEY] = true
    h.openInitial(null)
    check(h.tab == Hub.HOME)
    h.prefs.values.clear()
    h.openInitial(Intent.ACTION_MAIN)
    check(h.tab == Hub.GUIDE && h.guideReturn == Hub.HOME && h.prefs.values.isEmpty())
    h.finishGuide()
    check(h.tab == Hub.HOME && h.prefs.values.size == 1)
    h.openInitial(Intent.ACTION_MAIN)
    check(h.tab == Hub.HOME)
    h.show(Hub.OPTIONS)
    h.openGuide()
    check(h.tab == Hub.GUIDE && h.guideReturn == Hub.OPTIONS)
    h.finishGuide()
    check(h.tab == Hub.OPTIONS)
    h.show(Hub.TASK)
    h.finishGuide()
    check(h.tab == Hub.TASK && a.auto.calls == 0 && h.plans.values.isEmpty())

    check(h.guideGame() == "本体和分身")
    a.dashboard.current = a.dashboard.current.withClones(false)
    check(h.guideGame() == "仅本体" && a.dashboard.current.clones.isNotEmpty())
    a.dashboard.current = Instances("0,1")
    check(h.guideGame() == "仅本体")
    a.dashboard.current = Instances("0,0")
    check(h.guideGame() == "未找到本体")
    a.dashboard.current = null
    check(h.guideGame() == "正在检测")
    a.dashboard.failed = true
    check(h.guideGame() == "检测失败")
    a.bridge.alive = false
    check(!h.guideConnected() && h.guideGame() == "连接后检测")
    a.bridge = null
    check(!h.guideConnected())
    println("Preparation: first launch, existing plans, notifications, dismiss, settings and live detection passed")
}

fun main() {
    preparationGuide()
    home()
    dailyCallbacks()
    realmEditor()
    retry(true)
    retry(false)
    println("Home status / login labels, editor daily callbacks and T13 submit / rejected launch / debounce / retry passed")
}
