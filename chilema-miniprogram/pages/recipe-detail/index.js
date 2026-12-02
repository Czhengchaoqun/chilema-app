const { request, toast } = require('../../utils/request')

Page({
  data: {
    recipe: null,
    // 加载失败（例如菜谱已被删除）时显示提示，而不是一直停在骨架屏
    loadFailed: false,
    forking: false,
    // 多张成品图时当前滑到第几张，从 0 开始
    heroIndex: 0,
    // 是否展开导入时的原文
    showSource: false
  },

  onLoad(options) {
    this.id = options.id
  },

  // 放在 onShow：从编辑页返回后能看到最新内容
  onShow() {
    this.load()
  },

  load() {
    this.setData({ loadFailed: false })
    request({ url: '/api/recipe/' + this.id })
      .then((recipe) => {
        wx.setNavigationBarTitle({ title: recipe.name })
        this.setData({
          recipe: { ...recipe, authorInitial: (recipe.authorName || '').slice(0, 1) },
          loadFailed: false,
          // 从编辑页删掉几张图再回来时，原来的位置可能已经超出范围，退回到最后一张
          heroIndex: Math.max(0, Math.min(this.data.heroIndex, (recipe.images || []).length - 1))
        })
      })
      .catch((e) => {
        this.setData({ loadFailed: !this.data.recipe })
        toast(e.message)
      })
  },

  // 看这位作者公开的其他菜谱
  openAuthor() {
    const recipe = this.data.recipe
    wx.navigateTo({ url: `/pages/author/index?id=${recipe.authorId}&name=${encodeURIComponent(recipe.authorName)}` })
  },

  toggleSource() {
    this.setData({ showSource: !this.data.showSource })
  },

  onCook() {
    wx.navigateTo({ url: '/pages/cook/index?id=' + this.id })
  },

  onHeroChange(e) {
    this.setData({ heroIndex: e.detail.current })
  },

  // 点成品图时可以左右滑着看全部成品图；点步骤图只看这一张
  preview(e) {
    const url = e.currentTarget.dataset.url
    const images = this.data.recipe.images || []
    wx.previewImage({ urls: images.indexOf(url) >= 0 ? images : [url], current: url })
  },

  // 点步骤图看大图，可以左右滑着看这一步的全部图片
  previewStep(e) {
    const { step, index } = e.currentTarget.dataset
    const images = this.data.recipe.steps[step].images
    wx.previewImage({ urls: images, current: images[index] })
  },

  // 把别人的菜谱复制一份到自己名下，然后直接进入副本的详情，可以继续编辑
  onFork() {
    if (this.data.forking) return
    this.setData({ forking: true })
    request({ url: `/api/recipe/${this.id}/fork`, method: 'POST' })
      .then((copy) => {
        wx.showToast({ title: '已加到我的菜谱', icon: 'none' })
        wx.redirectTo({ url: '/pages/recipe-detail/index?id=' + copy.id })
      })
      .catch((e) => {
        this.setData({ forking: false })
        toast(e.message)
      })
  },

  // 收藏 / 取消收藏。先改界面再发请求，失败了再改回来
  onFavorite() {
    const recipe = this.data.recipe
    const favorited = !recipe.favorited
    const apply = (value) => this.setData({
      'recipe.favorited': value,
      'recipe.favoriteCount': Math.max(0, this.data.recipe.favoriteCount + (value ? 1 : -1))
    })
    apply(favorited)
    request({ url: `/api/recipe/${this.id}/favorite`, method: favorited ? 'POST' : 'DELETE' })
      .then(() => wx.showToast({ title: favorited ? '已收藏，可在"我的"里找到' : '已取消收藏', icon: 'none' }))
      .catch((e) => {
        apply(!favorited)
        toast(e.message)
      })
  },

  onReport() {
    const reasons = ['广告或营销内容', '色情、暴力等违规内容', '盗用他人的菜谱或图片', '内容与菜谱无关']
    wx.showActionSheet({
      itemList: reasons,
      success: (res) => {
        request({ url: `/api/recipe/${this.id}/report`, method: 'POST', data: { reason: reasons[res.tapIndex] } })
          .then(() => wx.showToast({ title: '已收到举报，我们会尽快处理', icon: 'none' }))
          .catch((e) => toast(e.message))
      }
    })
  },

  // 转发：公开的菜谱好友点开就能看；没公开的菜谱别人看不了，转发时改为带到广场
  onShareAppMessage() {
    const recipe = this.data.recipe
    if (recipe && recipe.publicFlag && recipe.auditStatus === 0) {
      return { title: `${recipe.name} 的做法`, path: '/pages/recipe-detail/index?id=' + recipe.id, imageUrl: recipe.coverUrl || undefined }
    }
    return { title: '今儿吃了嘛：记下拿手菜，发给朋友点菜', path: '/pages/explore/index' }
  },

  onEdit() {
    wx.navigateTo({ url: '/pages/recipe-edit/index?id=' + this.id })
  },

  onDelete() {
    wx.showModal({
      title: '删除这道菜？',
      content: '删除后无法恢复，已发起的饭局菜单里也会去掉它。',
      confirmText: '删除',
      confirmColor: '#E5484D',
      success: (res) => {
        if (!res.confirm) return
        request({ url: '/api/recipe/' + this.id, method: 'DELETE' })
          .then(() => wx.navigateBack())
          .catch((e) => toast(e.message))
      }
    })
  }
})
