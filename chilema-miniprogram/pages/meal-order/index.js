const { request, toast } = require('../../utils/request')
const { coverStyle, thumbUrl } = require('../../utils/util')
const { mealOrderTemplateId } = require('../../utils/config')

// 多人点菜靠定时拉取实现同步，间隔越短越"实时"，也越费流量
const POLL_INTERVAL = 3000
// 点菜结束后内容基本不再变化，放慢到 20 秒一次，省电省流量；主人重新开放后大家仍能在 20 秒内感知到
const POLL_INTERVAL_CLOSED = 20000
const MAX_QUANTITY = 99

Page({
  data: {
    detail: null,
    // 按分类分组后的菜单：[{ name, myCount, dishes: [] }]
    groups: [],
    // 被点过的菜，用于"按菜品"汇总
    orderedDishes: [],
    myCount: 0,
    activeCategory: 0,
    scrollTo: '',
    showSummary: false,
    summaryTab: 'dish',
    remarkDraft: '',
    showShareTip: false,
    // 配了订阅消息模板才显示"有人点菜时提醒我"
    canSubscribe: !!mealOrderTemplateId,
    defaultNickname: ''
  },

  onLoad(options) {
    this.code = options.code
    // 尚未得到服务端确认的点菜请求数；大于 0 时忽略轮询结果，避免把刚点的数量"弹回去"
    this.pending = 0
    // 点菜请求串行发送，保证连续快速点击时服务端按点击顺序处理
    this.chain = Promise.resolve()
    this.setData({ showShareTip: options.created === '1' })
  },

  onShow() {
    this.visible = true
    this.refresh(false)
    this.schedule(POLL_INTERVAL)
  },

  onHide() {
    this.visible = false
    clearInterval(this.timer)
  },

  onUnload() {
    this.visible = false
    clearInterval(this.timer)
  },

  // 按指定间隔定时同步；间隔没变时不重建定时器
  schedule(interval) {
    if (!this.visible || (this.timer && this.interval === interval)) return
    clearInterval(this.timer)
    this.interval = interval
    this.timer = setInterval(() => this.refresh(true), interval)
  },

  refresh(silent) {
    if (this.pending > 0) return
    request({ url: '/api/meal/enter/' + this.code })
      .then((detail) => {
        if (this.pending > 0) return
        this.apply(detail)
      })
      .catch((e) => {
        // 轮询失败静默处理，下一轮会自动重试；只有首次进入时提示
        if (!silent) toast(e.message)
      })
  },

  // 把服务端的饭局全貌整理成页面要用的结构
  apply(detail) {
    const me = wx.getStorageSync('user') || {}
    const groups = []
    const groupMap = {}
    let myCount = 0
    detail.menu.forEach((d) => {
      const dish = {
        ...d,
        initial: d.name.slice(0, 1),
        coverStyle: coverStyle(d.name),
        coverThumb: thumbUrl(d.coverUrl),
        who: d.orderedBy.map((o) => `${o.userId === me.id ? '我' : o.nickname}×${o.quantity}`).join('  ')
      }
      if (!groupMap[d.category]) {
        groupMap[d.category] = { name: d.category, myCount: 0, dishes: [] }
        groups.push(groupMap[d.category])
      }
      groupMap[d.category].dishes.push(dish)
      groupMap[d.category].myCount += d.myQuantity
      myCount += d.myQuantity
    })
    const orderedDishes = []
    groups.forEach((g) => g.dishes.forEach((d) => {
      if (d.totalQuantity > 0) orderedDishes.push(d)
    }))
    detail.members.forEach((m) => {
      m.initial = m.nickname.slice(0, 1)
      m.isMe = m.userId === me.id
      m.dishText = m.dishes.map((d) => `${d.name}×${d.quantity}`).join('、')
    })

    const data = { detail, groups, orderedDishes, myCount }
    // 备注输入框只在首次加载时回填，之后轮询不覆盖，避免打字时内容被冲掉
    if (!this.remarkLoaded) {
      this.remarkLoaded = true
      data.remarkDraft = detail.myRemark || ''
      wx.setNavigationBarTitle({ title: detail.title })
    }
    // 还在用系统默认昵称的好友，提示去改个名字，方便主人认出来
    const mine = detail.members.filter((m) => m.isMe)[0]
    data.defaultNickname = mine && /^食客\d{4}$/.test(mine.nickname) ? mine.nickname : ''
    this.setData(data)
    // 点菜中 3 秒同步一次，结束后放慢
    this.schedule(detail.status === 'OPEN' ? POLL_INTERVAL : POLL_INTERVAL_CLOSED)
  },

  // ---------- 点菜 ----------

  changeQuantity(e) {
    const { id, delta } = e.currentTarget.dataset
    const detail = this.data.detail
    if (detail.status !== 'OPEN') {
      toast('点菜已结束')
      return
    }
    const dish = detail.menu.filter((d) => d.recipeId === id)[0]
    const quantity = Math.max(0, Math.min(MAX_QUANTITY, dish.myQuantity + Number(delta)))
    if (quantity === dish.myQuantity) return

    // 1. 先在本地改数量，界面立即响应
    const diff = quantity - dish.myQuantity
    const me = wx.getStorageSync('user') || {}
    const others = dish.orderedBy.filter((o) => o.userId !== me.id)
    const optimistic = {
      ...detail,
      totalCount: detail.totalCount + diff,
      menu: detail.menu.map((d) => d.recipeId !== id ? d : {
        ...d,
        myQuantity: quantity,
        totalQuantity: d.totalQuantity + diff,
        orderedBy: quantity > 0 ? others.concat({ userId: me.id, nickname: me.nickname, quantity }) : others
      })
    }
    this.apply(optimistic)

    // 2. 再提交到服务端。传的是最终份数，并且排队串行发送
    this.pending++
    this.chain = this.chain
      .then(() => request({ url: `/api/meal/${detail.id}/item`, method: 'POST', data: { recipeId: id, quantity } }))
      .then((latest) => {
        this.pending--
        // 3. 所有请求都确认后，用服务端结果校准（其中也包含了其他人的最新点菜）
        if (this.pending === 0) this.apply(latest)
      })
      .catch((err) => {
        this.pending--
        toast(err.message)
        if (this.pending === 0) this.refresh(true)
      })
  },

  openRecipe(e) {
    wx.navigateTo({ url: '/pages/recipe-detail/index?id=' + e.currentTarget.dataset.id })
  },

  onCategory(e) {
    const index = e.currentTarget.dataset.index
    this.setData({ activeCategory: index, scrollTo: 'group-' + index })
  },

  // ---------- 汇总面板 ----------

  toggleSummary() {
    this.setData({ showSummary: !this.data.showSummary })
  },

  onSummaryTab(e) {
    this.setData({ summaryTab: e.currentTarget.dataset.tab })
  },

  onRemarkInput(e) {
    this.setData({ remarkDraft: e.detail.value })
  },

  saveRemark() {
    const remark = this.data.remarkDraft.trim()
    if (remark === (this.data.detail.myRemark || '')) return
    request({ url: `/api/meal/${this.data.detail.id}/remark`, method: 'PUT', data: { remark } })
      .then(() => this.refresh(true))
      .catch((e) => toast(e.message))
  },

  copySummary() {
    const { detail, orderedDishes } = this.data
    const lines = [`【${detail.title}】${detail.mealTime || ''}`]
    orderedDishes.forEach((d) => lines.push(`${d.name} ×${d.totalQuantity}（${d.who.replace(/ {2}/g, '、')}）`))
    detail.members.filter((m) => m.remark).forEach((m) => lines.push(`${m.nickname}备注：${m.remark}`))
    lines.push(`共 ${detail.totalCount} 份，${detail.members.length} 人参与`)
    wx.setClipboardData({ data: lines.join('\n') })
  },

  // 主人开启"有人点菜时提醒我"。微信的订阅消息同意一次只能发一条，所以提醒过一次后需要再点一次
  onSubscribe() {
    wx.requestSubscribeMessage({
      tmplIds: [mealOrderTemplateId],
      success: (res) => {
        if (res[mealOrderTemplateId] !== 'accept') {
          toast('没有开启提醒')
          return
        }
        request({ url: `/api/meal/${this.data.detail.id}/subscribe`, method: 'POST' })
          .then(() => {
            wx.showToast({ title: '下一位好友点菜时会提醒你', icon: 'none' })
            this.refresh(true)
          })
          .catch((e) => toast(e.message))
      },
      fail: () => toast('没有开启提醒')
    })
  },

  openShopping() {
    wx.navigateTo({ url: `/pages/shopping-list/index?mealId=${this.data.detail.id}&title=${encodeURIComponent(this.data.detail.title)}` })
  },

  changeStatus() {
    const detail = this.data.detail
    const closing = detail.status === 'OPEN'
    wx.showModal({
      title: closing ? '结束点菜？' : '重新开放点菜？',
      content: closing ? '结束后好友不能再修改，你可以随时重新开放。' : '开放后好友可以继续加菜、减菜。',
      success: (res) => {
        if (!res.confirm) return
        request({ url: `/api/meal/${detail.id}/${closing ? 'close' : 'reopen'}`, method: 'POST' })
          .then(() => this.refresh(false))
          .catch((e) => toast(e.message))
      }
    })
  },

  // ---------- 其他 ----------

  closeShareTip() {
    this.setData({ showShareTip: false })
  },

  goSetNickname() {
    wx.switchTab({ url: '/pages/mine/index' })
  },

  // 分享给好友：好友点开卡片直接进入这个饭局
  onShareAppMessage() {
    const detail = this.data.detail || {}
    this.setData({ showShareTip: false })
    // 分享卡片用菜单里第一道有封面的菜做配图，比默认的页面截图更吸引人点开；都没有封面时用默认截图
    const withCover = (detail.menu || []).filter((d) => d.coverUrl)[0]
    return {
      title: `${detail.ownerName || '好友'}邀请你点菜：${detail.title || '来吃饭'}`,
      path: '/pages/meal-order/index?code=' + this.code,
      imageUrl: withCover ? withCover.coverUrl : undefined
    }
  }
})
