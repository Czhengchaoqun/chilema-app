const { request, toast } = require('../../utils/request')
const { decorateRecipe, currentMealType, thumbUrl } = require('../../utils/util')

const ALL = '全部'
// 与后端广场接口的每页条数保持一致，用来判断是否还有下一页
const PAGE_SIZE = 20
// 搜索框里停止输入这么久之后自动搜索，不用再点键盘上的"搜索"
const SEARCH_DELAY = 500
// 搜索框可以搜菜，也可以搜人。hint 是搜索框里没输入时的提示
const SEARCH_TYPES = [
  { type: 'recipe', title: '搜菜', hint: '搜菜名或食材，例如：鸡蛋' },
  { type: 'user', title: '搜人', hint: '输入昵称，看 TA 的全部菜谱' }
]

Page({
  data: {
    list: [],
    categories: [ALL, '荤菜', '素菜', '汤羹', '主食', '凉菜', '甜品', '饮品', '其他'],
    activeCategory: ALL,
    mealTypes: ['早餐', '午餐', '晚餐'],
    // 选中的用餐时段，空串表示不限
    activeMealType: '',
    keyword: '',
    searchTypes: SEARCH_TYPES,
    // recipe-搜菜  user-搜人
    searchType: 'recipe',
    searchHint: SEARCH_TYPES[0].hint,
    // 是否正在搜索框里输入。只有这时页面上才有真正的输入框
    searchFocus: false,
    // 搜人的结果，以及这份结果是用哪个昵称搜出来的（空串表示还没搜）
    users: [],
    userKeyword: '',
    usersLoaded: false,
    // 列表是不是筛选或搜索的结果。结果为空时据此决定提示"没找到"还是"还没有菜谱"
    filtered: false,
    // new-最新  hot-最多人收录
    sort: 'new',
    loaded: false,
    // 首屏加载失败时的提示文字；有值时页面显示重试按钮
    loadError: '',
    hasMore: true,
    // "今天吃啥"抽到的菜，null 表示弹层没打开
    pick: null,
    // 现在该吃哪一餐，"今天吃啥"优先抽适合这一餐的菜
    pickMeal: currentMealType(),
    // 这次是不是只在适合这一餐的菜里抽
    pickByMeal: false,
    // 有没有适合这一餐的菜可抽；有才显示"只抽这一餐 / 不限"的切换
    pickCanByMeal: false
  },

  onShow() {
    // 每次进入都刷新：别人可能刚发布了新菜谱，自己也可能刚复制过某道菜
    this.pickPool = null
    this.setData({ pickMeal: currentMealType() })
    this.reload()
  },

  onHide() {
    clearTimeout(this.searchTimer)
    if (this.data.searchFocus) this.blurSearch()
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
    if (this.data.searchType === 'user') return this.loadUsers(page)
    const { activeCategory, activeMealType, keyword, sort } = this.data
    const params = ['page=' + page, 'sort=' + sort]
    if (activeCategory !== ALL) params.push('category=' + encodeURIComponent(activeCategory))
    if (activeMealType) params.push('mealType=' + encodeURIComponent(activeMealType))
    if (keyword.trim()) params.push('keyword=' + encodeURIComponent(keyword.trim()))
    // 除了页码和排序还带了别的条件，说明是在筛选或搜索
    const filtered = params.length > 2
    this.loading = true
    // 边输入边搜索时请求会一个接一个地发出去，先发的可能后回来。给每次请求编号，只采用最后一次的结果
    const seq = this.loadSeq = (this.loadSeq || 0) + 1
    return request({ url: '/api/recipe/public?' + params.join('&') })
      .then((recipes) => {
        if (seq !== this.loadSeq) return
        const items = recipes.map(decorateRecipe)
        this.page = page
        this.setData({
          list: page === 1 ? items : this.data.list.concat(items),
          hasMore: recipes.length === PAGE_SIZE,
          filtered,
          loaded: true,
          loadError: ''
        })
      })
      .catch((e) => {
        if (seq !== this.loadSeq) return
        // 首屏失败显示重试；翻页失败只提示，已经加载出来的内容保留
        this.setData({ loaded: true, loadError: page === 1 ? e.message : '' })
        if (page > 1) toast(e.message)
      })
      .then(() => { if (seq === this.loadSeq) this.loading = false })
  },

  // 搜人：按昵称找在广场上公开过菜谱的用户。没输入昵称时不查，页面显示引导文字
  loadUsers(page) {
    const keyword = this.data.keyword.trim()
    const seq = this.loadSeq = (this.loadSeq || 0) + 1
    if (!keyword) {
      this.loading = false
      this.setData({ users: [], userKeyword: '', usersLoaded: false, hasMore: false, loadError: '' })
      return Promise.resolve()
    }
    this.loading = true
    return request({ url: `/api/user/search?keyword=${encodeURIComponent(keyword)}&page=${page}` })
      .then((users) => {
        if (seq !== this.loadSeq) return
        const items = users.map((u) => ({ ...u, initial: u.nickname.slice(0, 1), avatarThumb: thumbUrl(u.avatarUrl) }))
        this.page = page
        this.setData({
          users: page === 1 ? items : this.data.users.concat(items),
          userKeyword: keyword,
          usersLoaded: true,
          hasMore: users.length === PAGE_SIZE,
          loadError: ''
        })
      })
      .catch((e) => {
        if (seq !== this.loadSeq) return
        this.setData({ userKeyword: keyword, usersLoaded: true, loadError: page === 1 ? e.message : '' })
        if (page > 1) toast(e.message)
      })
      .then(() => { if (seq === this.loadSeq) this.loading = false })
  },

  // 在搜菜和搜人之间切换，已经输入的关键字留着，直接按新的方式再搜一次
  onSearchType(e) {
    const type = e.currentTarget.dataset.type
    if (type === this.data.searchType) return
    clearTimeout(this.searchTimer)
    this.setData({
      searchType: type,
      searchHint: SEARCH_TYPES.filter((t) => t.type === type)[0].hint,
      loadError: ''
    })
    this.reload()
  },

  // 点搜索框：换成真正的输入框并弹出键盘
  focusSearch() {
    this.setData({ searchFocus: true })
  },

  // 收起键盘或离开页面：换回一行文字
  blurSearch() {
    this.setData({ searchFocus: false })
  },

  openAuthor(e) {
    const { id, name } = e.currentTarget.dataset
    wx.navigateTo({ url: `/pages/author/index?id=${id}&name=${encodeURIComponent(name)}` })
  },

  // 边输入边搜：每敲一个字重新计时，停下来半秒后才真正去搜，不会每个字都发一次请求
  onKeyword(e) {
    this.setData({ keyword: e.detail.value })
    clearTimeout(this.searchTimer)
    this.searchTimer = setTimeout(() => this.reload(), SEARCH_DELAY)
  },

  // 点键盘上的"搜索"：不等了，马上搜
  onSearch() {
    clearTimeout(this.searchTimer)
    this.reload()
  },

  // 点搜索框里的 × ：清空关键字并回到没搜索时的列表
  clearKeyword() {
    clearTimeout(this.searchTimer)
    this.setData({ keyword: '' })
    this.reload()
  },

  onCategory(e) {
    this.setData({ activeCategory: e.currentTarget.dataset.name })
    this.reload()
  },

  onMealType(e) {
    const name = e.currentTarget.dataset.name
    this.setData({ activeMealType: name === this.data.activeMealType ? '' : name })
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
    wx.navigateTo({ url: '/pages/recipe-edit/index?mode=manual' })
  },

  onCreateMeal() {
    wx.navigateTo({ url: '/pages/meal-create/index' })
  },

  // ---------- 今天吃啥：从自己的菜谱里随机抽一道，自己还没有菜谱时从广场当前列表里抽。
  // 优先抽适合当前这一餐的（早上抽早餐、晚上抽晚餐）；没有标过这一餐的菜时就从全部里抽 ----------
  onPick() {
    const draw = (pool) => {
      if (!pool.length) {
        toast('还没有可以抽的菜，先去记几道或逛逛广场')
        return
      }
      const meal = this.data.pickMeal
      this.pickPool = pool
      this.pickPoolByMeal = pool.filter((r) => r.mealTypes.indexOf(meal) >= 0)
      const byMeal = this.pickPoolByMeal.length > 0
      this.setData({ pickByMeal: byMeal, pickCanByMeal: byMeal })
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
    let pool = this.data.pickByMeal ? this.pickPoolByMeal : this.pickPool
    if (pool.length === 1 && this.data.pick && this.data.pick.id === pool[0].id) {
      // 适合这一餐的只有这一道，但全部菜里还有别的：自动改成从全部菜里抽，不让"换一个"卡住
      if (this.data.pickByMeal && this.pickPool.length > 1) {
        toast(`适合${this.data.pickMeal}的只有这一道，已改为从全部菜里抽`)
        this.setData({ pickByMeal: false })
        pool = this.pickPool
      } else {
        // 真的只有一道菜时没得换，说明一下，免得以为按钮坏了
        toast('只有这一道可以抽')
        return
      }
    }
    // 多于一道时保证"换一个"不会抽到同一道
    let next = pool[Math.floor(Math.random() * pool.length)]
    while (pool.length > 1 && this.data.pick && next.id === this.data.pick.id) {
      next = pool[Math.floor(Math.random() * pool.length)]
    }
    this.setData({ pick: next })
  },

  // 在"只抽适合这一餐的"和"从全部里抽"之间切换，切换后马上重抽一次
  togglePickByMeal() {
    this.setData({ pickByMeal: !this.data.pickByMeal })
    this.drawPick()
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
