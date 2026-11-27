const { request, toast } = require('../../utils/request')
const { decorateRecipe } = require('../../utils/util')

// 与后端广场接口的每页条数保持一致，用来判断是否还有下一页
const PAGE_SIZE = 20

Page({
  data: {
    loaded: false,
    loadError: '',
    list: [],
    hasMore: true
  },

  onLoad(options) {
    this.authorId = options.id
    if (options.name) wx.setNavigationBarTitle({ title: decodeURIComponent(options.name) + ' 的菜谱' })
    this.loadPage(1)
  },

  onPullDownRefresh() {
    this.loadPage(1).then(() => wx.stopPullDownRefresh())
  },

  onReachBottom() {
    if (this.data.hasMore && !this.loading) this.loadPage(this.page + 1)
  },

  reload() {
    this.loadPage(1)
  },

  loadPage(page) {
    this.loading = true
    return request({ url: `/api/recipe/public?authorId=${this.authorId}&page=${page}` })
      .then((recipes) => {
        this.page = page
        this.setData({
          list: page === 1 ? recipes.map(decorateRecipe) : this.data.list.concat(recipes.map(decorateRecipe)),
          hasMore: recipes.length === PAGE_SIZE,
          loaded: true,
          loadError: ''
        })
      })
      .catch((e) => {
        this.setData({ loaded: true, loadError: page === 1 ? e.message : '' })
        if (page > 1) toast(e.message)
      })
      .then(() => { this.loading = false })
  },

  openDetail(e) {
    wx.navigateTo({ url: '/pages/recipe-detail/index?id=' + e.currentTarget.dataset.id })
  }
})
