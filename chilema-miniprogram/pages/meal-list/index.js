const { request, toast } = require('../../utils/request')

Page({
  data: {
    loaded: false,
    loadError: '',
    list: [],
    // 列表里有没有自己发起、还没解散的饭局，有才显示"长按可以解散"的提示
    canDissolve: false
  },

  onShow() {
    this.load()
  },

  onPullDownRefresh() {
    this.load().then(() => wx.stopPullDownRefresh())
  },

  load() {
    return request({ url: '/api/meal/mine' })
      // 自己的常用菜单在页面顶部有固定入口，列表里不再重复；别人的常用菜单照常列出来
      .then((meals) => meals.filter((m) => !(m.standing && m.owner)))
      .then((list) => this.setData({
        list,
        canDissolve: list.some((m) => m.owner && !m.standing && m.status !== 'DISSOLVED'),
        loaded: true,
        loadError: ''
      }))
      .catch((e) => {
        this.setData({ loaded: true, loadError: this.data.list.length ? '' : e.message })
        if (this.data.list.length) toast(e.message)
      })
  },

  open(e) {
    wx.navigateTo({ url: '/pages/meal-order/index?code=' + e.currentTarget.dataset.code })
  },

  // 长按自己发起的饭局可以解散；别人发起的、已经解散的没有可做的操作，长按没有反应
  onLongPress(e) {
    const meal = this.data.list.filter((m) => m.id === e.currentTarget.dataset.id)[0]
    if (!meal || !meal.owner || meal.standing || meal.status === 'DISSOLVED') return
    wx.showModal({
      title: `解散"${meal.title}"？`,
      content: meal.totalCount > 0
        ? `大家已经点了 ${meal.totalCount} 份菜。解散后谁都不能再点菜，也不能重新开放；饭局会留在列表里并标为"已解散"。`
        : '解散后好友不能再加入和点菜，也不能重新开放；饭局会留在列表里并标为"已解散"。',
      confirmText: '解散',
      confirmColor: '#E5484D',
      success: (res) => {
        if (!res.confirm) return
        request({ url: '/api/meal/' + meal.id, method: 'DELETE' })
          .then(() => {
            wx.showToast({ title: '已解散', icon: 'none' })
            this.load()
          })
          .catch((err) => toast(err.message))
      }
    })
  },

  // 打开我的常用菜单。第一次点时后端会自动建好，之后一直是同一个
  openStanding() {
    if (this.openingStanding) return
    this.openingStanding = true
    request({ url: '/api/meal/standing', method: 'POST' })
      .then((meal) => wx.navigateTo({ url: '/pages/meal-order/index?code=' + meal.shareCode }))
      .catch((e) => toast(e.message))
      .then(() => { this.openingStanding = false })
  },

  onCreate() {
    wx.navigateTo({ url: '/pages/meal-create/index' })
  }
})
