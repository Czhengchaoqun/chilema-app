const { request, toast } = require('../../utils/request')

Page({
  data: {
    loaded: false,
    loadError: '',
    title: '',
    items: [],
    doneCount: 0
  },

  onLoad(options) {
    this.mealId = options.mealId
    // 勾选状态只存在自己手机上，按饭局分开存；买菜是一个人的事，不需要同步给其他人
    this.storageKey = 'shopping_done_' + options.mealId
    this.setData({ title: options.title ? decodeURIComponent(options.title) : '' })
    this.load()
  },

  onPullDownRefresh() {
    this.load().then(() => wx.stopPullDownRefresh())
  },

  load() {
    return request({ url: `/api/meal/${this.mealId}/shopping-list` })
      .then((list) => {
        const done = wx.getStorageSync(this.storageKey) || {}
        const items = list.map((item) => ({ ...item, done: !!done[item.name], open: false }))
        this.setData({ items, loaded: true, loadError: '', doneCount: items.filter((i) => i.done).length })
      })
      .catch((e) => this.setData({ loaded: true, loadError: e.message }))
  },

  toggle(e) {
    const index = e.currentTarget.dataset.index
    const value = !this.data.items[index].done
    this.setData({
      [`items[${index}].done`]: value,
      doneCount: this.data.doneCount + (value ? 1 : -1)
    })
    const done = {}
    this.data.items.forEach((i) => { if (i.done) done[i.name] = true })
    wx.setStorageSync(this.storageKey, done)
  },

  // 展开看这样食材分别用在哪些菜里
  toggleDetail(e) {
    const index = e.currentTarget.dataset.index
    this.setData({ [`items[${index}].open`]: !this.data.items[index].open })
  },

  copy() {
    const lines = this.data.items.map((i) => `${i.done ? '☑' : '☐'} ${i.name}${i.total ? ' ' + i.total : ''}`)
    wx.setClipboardData({ data: (this.data.title ? `【${this.data.title}】买菜清单\n` : '') + lines.join('\n') })
  }
})
