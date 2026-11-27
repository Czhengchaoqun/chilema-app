const { request, toast } = require('../../utils/request')

Page({
  data: {
    loaded: false,
    loadError: '',
    list: []
  },

  onShow() {
    this.load()
  },

  onPullDownRefresh() {
    this.load().then(() => wx.stopPullDownRefresh())
  },

  load() {
    return request({ url: '/api/meal/mine' })
      .then((list) => this.setData({ list, loaded: true, loadError: '' }))
      .catch((e) => {
        this.setData({ loaded: true, loadError: this.data.list.length ? '' : e.message })
        if (this.data.list.length) toast(e.message)
      })
  },

  open(e) {
    wx.navigateTo({ url: '/pages/meal-order/index?code=' + e.currentTarget.dataset.code })
  },

  onCreate() {
    wx.navigateTo({ url: '/pages/meal-create/index' })
  }
})
