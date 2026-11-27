const { request, toast } = require('../../utils/request')
const { decorateRecipe } = require('../../utils/util')

const ALL = '全部'
// 与后端广场接口的每页条数保持一致，用来判断是否还有下一页
const PAGE_SIZE = 20

Page({
  data: {
    list: [],
    categories: [ALL, '荤菜', '素菜', '汤羹', '主食', '凉菜', '甜品', '饮品', '其他'],
    activeCategory: ALL,
    keyword: '',
    // new-最新  hot-最多人收录
    sort: 'new',
    loaded: false,
    // 首屏加载失败时的提示文字；有值时页面显示重试按钮
    loadError: '',
    hasMore: true,
    // "今天吃啥"抽到的菜，null 表示弹层没打开
    pick: null
  },

  onShow() {
    // 每次进入都刷新：别人可能刚发布了新菜谱，自己也可能刚复制过某道菜
    this.pickPool = null
    this.reload()
  },

  onPullDownRefresh() {
    this.reload().then(() => wx.stopPullDownRefresh())
  },

  onReachBottom() {
    if (this.data.hasMore && !this.loading) this.loadPage(this.page + 1)
  },

  reload() {
    return this.loadPage(1)
  },

  loadPage(page) {
    const { activeCategory, keyword, sort } = this.data
    const params = ['page=' + page, 'sort=' + sort]
    if (activeCategory !== ALL) params.push('category=' + encodeURIComponent(activeCategory))
    if (keyword.trim()) params.push('keyword=' + encodeURIComponent(keyword.trim()))
    this.loading = true
    return request({ url: '/api/recipe/public?' + params.join('&') })
      .then((recipes) => {
        const items = recipes.map(decorateRecipe)
        this.page = page
        this.setData({
          list: page === 1 ? items : this.data.list.concat(items),
          hasMore: recipes.length === PAGE_SIZE,
          loaded: true,
          loadError: ''
        })
      })
      .catch((e) => {
        // 首屏失败显示重试；翻页失败只提示，已经加载出来的内容保留
        this.setData({ loaded: true, loadError: page === 1 ? e.message : '' })
        if (page > 1) toast(e.message)
      })
      .then(() => { this.loading = false })
  },

  onKeyword(e) {
    this.setData({ keyword: e.detail.value })
  },

  onSearch() {
    this.reload()
  },

  onCategory(e) {
    this.setData({ activeCategory: e.currentTarget.dataset.name })
    this.reload()
  },

  onSort(e) {
    const sort = e.currentTarget.dataset.sort
    if (sort === this.data.sort) return
    this.setData({ sort })
    this.reload()
  },

  openDetail(e) {
    wx.navigateTo({ url: '/pages/recipe-detail/index?id=' + e.currentTarget.dataset.id })
  },

  // 首页的两个快捷入口：新用户不用先找到对应的 tab 就能开始用
  onWrite() {
    wx.navigateTo({ url: '/pages/recipe-edit/index?mode=quick' })
  },

  onCreateMeal() {
    wx.navigateTo({ url: '/pages/meal-create/index' })
  },

  // ---------- 今天吃啥：从自己的菜谱里随机抽一道，自己还没有菜谱时从广场当前列表里抽 ----------
  onPick() {
    const draw = (pool) => {
      if (!pool.length) {
        toast('还没有可以抽的菜，先去记几道或逛逛广场')
        return
      }
      this.pickPool = pool
      this.drawPick()
    }
    if (this.pickPool && this.pickPool.length) {
      this.drawPick()
      return
    }
    request({ url: '/api/recipe/list' })
      .then((mine) => draw(mine.length ? mine.map(decorateRecipe) : this.data.list))
      .catch(() => draw(this.data.list))
  },

  drawPick() {
    const pool = this.pickPool
    // 只有一道菜时没得换；多于一道时保证"换一个"不会抽到同一道
    let next = pool[Math.floor(Math.random() * pool.length)]
    while (pool.length > 1 && this.data.pick && next.id === this.data.pick.id) {
      next = pool[Math.floor(Math.random() * pool.length)]
    }
    this.setData({ pick: next })
  },

  closePick() {
    this.setData({ pick: null })
  },

  openPick() {
    const id = this.data.pick.id
    this.setData({ pick: null })
    wx.navigateTo({ url: '/pages/recipe-detail/index?id=' + id })
  },

  // 弹层内容区的点击不向外冒泡，否则会触发遮罩的关闭
  noop() {},

  onShareAppMessage() {
    return { title: '今儿吃了嘛：记下拿手菜，发给朋友点菜', path: '/pages/explore/index' }
  }
})
