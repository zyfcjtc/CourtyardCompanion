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

private fun home() {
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

fun main() {
    home()
    dailyCallbacks()
    retry(true)
    retry(false)
    println("Home status / login labels, editor daily callbacks and T13 submit / rejected launch / debounce / retry passed")
}
