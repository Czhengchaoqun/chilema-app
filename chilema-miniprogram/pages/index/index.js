const { request, toast } = require('../../utils/request')
const { decorateRecipe } = require('../../utils/util')

const ALL = '全部'

// 添加菜谱的两种方式。mode 传给录入页，决定进去后先做什么
const ADD_WAYS = [
  { mode: 'manual', icon: '/images/add/write.svg', title: '手动录入', desc: '填个菜名就能保存，食材和做法可以以后再补' },
  { mode: 'import', icon: '/images/add/import.svg', title: '智能导入', desc: '选菜谱截图识别，或粘贴小红书链接、菜谱文字' }
]

Page({
  data: {
    loaded: false,
    loadError: '',
    all: [],
    list: [],
    categories: [ALL],
    activeCategory: ALL,
    mealTypes: ['早餐', '午餐', '晚餐'],
    // 选中的用餐时段，空串表示不限
    activeMealType: '',
    // 自己的菜谱里有没有标了用餐时段的，没有就不显示这一行筛选
    hasMealTypes: false,
    keyword: '',
    // 是否正在搜索框里输入。只有这时页面上才有真正的输入框
    searchFocus: false,
    // 管理模式：勾选多道菜后批量公开、取消公开、发起点菜或删除
    managing: false,
    selectedCount: 0,
    addWays: ADD_WAYS,
    // 是否打开"添加菜谱"的选择面板
    showAdd: false
  },

  onShow() {
    this.load()
  },

  // 切到别的 tab 时退出管理模式，回来时不会停在半截的勾选状态
  onHide() {
    if (this.data.managing) this.exitManage()
    if (this.data.showAdd) this.closeAdd()
    if (this.data.searchFocus) this.blurSearch()
  },

  onPullDownRefresh() {
    this.load().then(() => wx.stopPullDownRefresh())
  },

  load() {
    return request({ url: '/api/recipe/list' })
      .then((recipes) => {
        // 刷新后保留已有的勾选
        const checked = {}
        this.data.all.forEach((r) => { if (r.checked) checked[r.id] = true })
        const all = recipes.map((r) => {
          const recipe = decorateRecipe(r)
          recipe.summary = recipe.summary || '只记了菜名，点进去可以补充做法'
          recipe.checked = !!checked[r.id]
          return recipe
        })
        // 分类标签从已有菜谱里汇总；当前选中的分类如果已经没有菜了，回到"全部"
        const categories = [ALL].concat(Array.from(new Set(all.map((r) => r.category))))
        const activeCategory = categories.indexOf(this.data.activeCategory) >= 0 ? this.data.activeCategory : ALL
        // 用餐时段同理：筛选行不显示了，选中的时段也要清掉，否则列表会被一个看不见的条件筛空
        const hasMealTypes = all.some((r) => r.mealTypes.length > 0)
        const activeMealType = hasMealTypes ? this.data.activeMealType : ''
        this.setData({ all, categories, activeCategory, hasMealTypes, activeMealType, loaded: true, loadError: '' })
        this.applyFilter()
      })
      .catch((e) => {
        // 一条都没加载出来时显示重试；已经有内容时只提示，保留旧内容
        this.setData({ loaded: true, loadError: this.data.all.length ? '' : e.message })
        if (this.data.all.length) toast(e.message)
      })
  },

  applyFilter() {
    const { all, activeCategory, activeMealType, keyword } = this.data
    const kw = keyword.trim()
    // 关键字在菜名或食材名里出现都算匹配
    const list = all.filter((r) =>
      (activeCategory === ALL || r.category === activeCategory)
      && (!activeMealType || r.mealTypes.indexOf(activeMealType) >= 0)
      && (!kw || r.name.indexOf(kw) >= 0 || (r.ingredientNames || '').indexOf(kw) >= 0))
    this.setData({ list, selectedCount: all.filter((r) => r.checked).length })
  },

  onKeyword(e) {
    this.setData({ keyword: e.detail.value })
    this.applyFilter()
  },

  // 点搜索框：换成真正的输入框并弹出键盘
  focusSearch() {
    this.setData({ searchFocus: true })
  },

  // 收起键盘或离开页面：换回一行文字
  blurSearch() {
    this.setData({ searchFocus: false })
  },

  // 点搜索框里的 × ：清空关键字
  clearKeyword() {
    this.setData({ keyword: '' })
    this.applyFilter()
  },

  onCategory(e) {
    this.setData({ activeCategory: e.currentTarget.dataset.name })
    this.applyFilter()
  },

  onMealType(e) {
    const name = e.currentTarget.dataset.name
    this.setData({ activeMealType: name === this.data.activeMealType ? '' : name })
    this.applyFilter()
  },

  // 普通模式下点菜谱进详情；管理模式下点菜谱是勾选
  onItemTap(e) {
    const id = e.currentTarget.dataset.id
    if (!this.data.managing) {
      wx.navigateTo({ url: '/pages/recipe-detail/index?id=' + id })
      return
    }
    this.setChecked((r) => r.id === id ? !r.checked : r.checked)
  },

  // 添加菜谱的统一入口：打开选择面板
  onAdd() {
    this.setData({ showAdd: true })
  },

  closeAdd() {
    this.setData({ showAdd: false })
  },

  onAddWay(e) {
    this.closeAdd()
    wx.navigateTo({ url: '/pages/recipe-edit/index?mode=' + e.currentTarget.dataset.mode })
  },

  goExplore() {
    wx.switchTab({ url: '/pages/explore/index' })
  },

  // ---------- 管理模式 ----------

  toggleManage() {
    if (this.data.managing) {
      this.exitManage()
    } else {
      this.setData({ managing: true })
    }
  },

  exitManage() {
    this.setData({ managing: false })
    this.setChecked(() => false)
  },

  // 按规则重新计算每道菜是否勾选，并同步到当前列表
  setChecked(rule) {
    this.setData({ all: this.data.all.map((r) => ({ ...r, checked: rule(r) })) })
    this.applyFilter()
  },

  // 全选只作用于当前筛选出来的菜；已经全选时再点一次是全不选
  toggleAll() {
    const visible = {}
    this.data.list.forEach((r) => { visible[r.id] = true })
    const allChecked = this.data.list.length > 0 && this.data.list.every((r) => r.checked)
    this.setChecked((r) => visible[r.id] ? !allChecked : r.checked)
  },

  onBatch(e) {
    const action = e.currentTarget.dataset.action
    const ids = this.data.all.filter((r) => r.checked).map((r) => r.id)
    if (!ids.length) {
      toast('先勾选要操作的菜')
      return
    }
    // 发起点菜不走批量接口：带着选中的菜去"发起点菜"页
    if (action === 'meal') {
      this.exitManage()
      wx.navigateTo({ url: '/pages/meal-create/index?ids=' + ids.join(',') })
      return
    }
    if (action === 'delete') {
      wx.showModal({
        title: `删除这 ${ids.length} 道菜？`,
        content: '删除后无法恢复，已发起的饭局菜单里也会去掉它们。',
        confirmText: '删除',
        confirmColor: '#E5484D',
        success: (res) => { if (res.confirm) this.runBatch(action, ids) }
      })
      return
    }
    this.runBatch(action, ids)
  },

  runBatch(action, ids) {
    wx.showLoading({ title: '处理中', mask: true })
    request({ url: '/api/recipe/batch', method: 'POST', data: { action, ids } })
      .then((result) => {
        wx.hideLoading()
        this.exitManage()
        this.load()
        this.showBatchResult(action, result)
      })
      .catch((e) => {
        wx.hideLoading()
        toast(e.message)
      })
  },

  showBatchResult(action, result) {
    const failed = result.failedNames || []
    const imported = result.importedNames || []
    // 全部顺利时一句话提示就够；有待审核或没公开成的，用弹窗说清楚，避免用户以为都公开了
    if (!failed.length && !imported.length && !result.pendingCount) {
      const text = { publish: '已公开', unpublish: '已取消公开', delete: '已删除' }[action]
      wx.showToast({ title: `${text} ${result.successCount} 道菜`, icon: 'none' })
      return
    }
    const lines = []
    if (result.successCount) lines.push(`${result.successCount} 道已公开到广场。`)
    if (result.pendingCount) lines.push(`${result.pendingCount} 道需要审核，通过后会出现在广场。`)
    if (imported.length) lines.push(`${imported.length} 道的成品图是从其他平台导入的，换成自己拍的照片后才能公开：${imported.join('、')}。`)
    if (failed.length) lines.push(`${failed.length} 道内容未通过检测，没有公开：${failed.join('、')}。`)
    wx.showModal({ title: '处理结果', content: lines.join('\n'), showCancel: false, confirmText: '知道了' })
  }
})
