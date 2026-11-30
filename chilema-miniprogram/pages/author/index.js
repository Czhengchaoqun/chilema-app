const { request, toast } = require('../../utils/request')
const { decorateRecipe } = require('../../utils/util')

// 与后端广场接口的每页条数保持一致，用来判断是否还有下一页
const PAGE_SIZE = 20

Page({
  data: {
    loaded: false,
    loadError: '',
    list: [],
    hasMore: true,
    // 是不是在看自己的主页，自己的菜谱不需要收录
    isMe: false,
    forking: false
  },

  onLoad(options) {
    this.authorId = options.id
    this.authorName = options.name ? decodeURIComponent(options.name) : '这位作者'
    this.setData({ isMe: String((wx.getStorageSync('user') || {}).id) === String(options.id) })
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

  // 一键收录这位作者公开的全部菜谱。已经收录过的会自动跳过，所以重复点也不会多出重复的菜
  onForkAll() {
    wx.showModal({
      title: `收录${this.authorName}的全部菜谱？`,
      content: '会把 TA 公开的菜谱各复制一份到你的菜谱里，之后可以随意修改，也能直接拿来发起点菜。已经收录过的不会重复。',
      confirmText: '全部收录',
      success: (res) => {
        if (!res.confirm) return
        this.setData({ forking: true })
        wx.showLoading({ title: '收录中', mask: true })
        request({ url: '/api/recipe/fork-all?authorId=' + this.authorId, method: 'POST' })
          .then((result) => {
            wx.hideLoading()
            this.setData({ forking: false })
            const lines = [result.copiedCount ? `新收录了 ${result.copiedCount} 道菜。` : '这些菜你之前都收录过了，没有新增。']
            if (result.copiedCount && result.existedCount) lines.push(`另有 ${result.existedCount} 道之前已经收录过，没有重复添加。`)
            if (result.remainingCount) lines.push(`还有 ${result.remainingCount} 道没收录完，再点一次可以继续。`)
            wx.showModal({
              title: '收录完成',
              content: lines.join('\n'),
              confirmText: '去看看',
              cancelText: '留在这里',
              success: (r) => { if (r.confirm) wx.switchTab({ url: '/pages/index/index' }) }
            })
            // 刷新列表，让每道菜的"收录"次数跟着变
            if (result.copiedCount) this.loadPage(1)
          })
          .catch((e) => {
            wx.hideLoading()
            this.setData({ forking: false })
            toast(e.message)
          })
      }
    })
  },

  openDetail(e) {
    wx.navigateTo({ url: '/pages/recipe-detail/index?id=' + e.currentTarget.dataset.id })
  }
})
