const { request, upload, toast } = require('../../utils/request')

Page({
  data: {
    user: null,
    nickname: '',
    // 是否正在改昵称。只有这时页面上才有真正的输入框
    editingName: false,
    stats: { recipes: 0, publicRecipes: 0, favorites: 0, meals: 0 }
  },

  onShow() {
    request({ url: '/api/user/me' })
      .then((user) => this.applyUser(user))
      .catch((e) => toast(e.message))
    // 三个数字从已有的列表接口算出来，失败了不影响页面其他部分
    Promise.all([request({ url: '/api/recipe/list' }), request({ url: '/api/meal/mine' }), request({ url: '/api/recipe/favorites' })])
      .then(([recipes, meals, favorites]) => this.setData({
        stats: {
          recipes: recipes.length,
          publicRecipes: recipes.filter((r) => r.publicFlag && r.auditStatus === 0).length,
          favorites: favorites.length,
          // 自己的常用菜单不算：饭局页把它放在顶部的固定入口里，不在列表中，算上的话数字会比列表多一条
          meals: meals.filter((m) => !(m.standing && m.owner)).length
        }
      }))
      .catch(() => {})
  },

  onHide() {
    if (this.data.editingName) this.setData({ editingName: false })
  },

  applyUser(user) {
    // 同步到本地缓存：点菜页用它判断"哪一份是我点的"
    wx.setStorageSync('user', user)
    this.setData({ user: { ...user, initial: user.nickname.slice(0, 1) }, nickname: user.nickname })
  },

  // 微信"头像昵称填写"能力：用户点头像后选择微信头像或相册图片，回调里拿到临时路径
  onChooseAvatar(e) {
    wx.showLoading({ title: '上传中' })
    upload(e.detail.avatarUrl)
      .then((url) => request({ url: '/api/user/me', method: 'PUT', data: { avatarUrl: url } }))
      .then((user) => {
        wx.hideLoading()
        this.applyUser(user)
      })
      // 先关掉"上传中"再提示，否则提示会被一起关掉
      .catch((err) => {
        wx.hideLoading()
        toast(err.message)
      })
  },

  // 点昵称：换成真正的输入框并弹出键盘
  editName() {
    this.setData({ editingName: true })
  },

  onNicknameInput(e) {
    this.setData({ nickname: e.detail.value })
  },

  saveNickname(e) {
    // 选择微信昵称时值来自 blur 事件，手动输入时来自 input 事件，两边取到的都用上
    const nickname = ((e.detail && e.detail.value) || this.data.nickname || '').trim()
    // 输入结束，换回一行文字。没填或没改时显示回原来的昵称
    this.setData({ editingName: false, nickname: nickname || this.data.user.nickname })
    if (!nickname || nickname === this.data.user.nickname) return
    request({ url: '/api/user/me', method: 'PUT', data: { nickname } })
      .then((user) => {
        this.applyUser(user)
        wx.showToast({ title: '昵称已更新', icon: 'none' })
      })
      .catch((err) => {
        // 没改成功（比如昵称没通过审核），显示回原来的昵称
        this.setData({ nickname: this.data.user.nickname })
        toast(err.message)
      })
  },

  onShareAppMessage() {
    return { title: '今儿吃了嘛：记下拿手菜，发给朋友点菜', path: '/pages/explore/index' }
  },

  goRecipes() {
    wx.switchTab({ url: '/pages/index/index' })
  },

  goFavorites() {
    wx.navigateTo({ url: '/pages/favorites/index' })
  },

  goMeals() {
    wx.switchTab({ url: '/pages/meal-list/index' })
  },

  goWrite() {
    wx.navigateTo({ url: '/pages/recipe-edit/index?mode=manual' })
  },

  goCreateMeal() {
    wx.navigateTo({ url: '/pages/meal-create/index' })
  },

  goFeedback() {
    wx.navigateTo({ url: '/pages/feedback/index' })
  }
})
