const { request, toast } = require('../../utils/request')
const { decorateRecipe } = require('../../utils/util')

Page({
  data: {
    loaded: false,
    loadError: '',
    list: []
  },

  // 放在 onShow：从详情页取消收藏后返回，列表要跟着更新
  onShow() {
    this.load()
  },

  onPullDownRefresh() {
    this.load().then(() => wx.stopPullDownRefresh())
  },

  load() {
    return request({ url: '/api/recipe/favorites' })
      .then((recipes) => this.setData({ list: recipes.map(decorateRecipe), loaded: true, loadError: '' }))
      .catch((e) => {
        this.setData({ loaded: true, loadError: this.data.list.length ? '' : e.message })
        if (this.data.list.length) toast(e.message)
      })
  },

  openDetail(e) {
    wx.navigateTo({ url: '/pages/recipe-detail/index?id=' + e.currentTarget.dataset.id })
  },

  goExplore() {
    wx.switchTab({ url: '/pages/explore/index' })
  }
})
