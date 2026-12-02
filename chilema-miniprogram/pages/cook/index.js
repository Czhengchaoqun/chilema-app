const { request, toast } = require('../../utils/request')

Page({
  data: {
    recipe: null,
    // 第 0 屏是食材，之后每个步骤一屏
    current: 0,
    total: 0
  },

  onLoad(options) {
    request({ url: '/api/recipe/' + options.id })
      .then((recipe) => {
        wx.setNavigationBarTitle({ title: recipe.name })
        this.setData({ recipe, total: recipe.steps.length + 1 })
      })
      .catch((e) => toast(e.message))
  },

  // 做菜时手上可能有水有油，不方便点屏幕，所以保持屏幕常亮；离开页面时恢复
  onShow() {
    wx.setKeepScreenOn({ keepScreenOn: true })
  },

  onHide() {
    wx.setKeepScreenOn({ keepScreenOn: false })
  },

  onUnload() {
    wx.setKeepScreenOn({ keepScreenOn: false })
  },

  onSwiperChange(e) {
    this.setData({ current: e.detail.current })
  },

  prev() {
    if (this.data.current > 0) this.setData({ current: this.data.current - 1 })
  },

  next() {
    if (this.data.current < this.data.total - 1) {
      this.setData({ current: this.data.current + 1 })
    } else {
      wx.navigateBack()
    }
  },

  // 点步骤图看大图，可以左右滑着看这一步的全部图片
  previewStep(e) {
    const { step, index } = e.currentTarget.dataset
    const images = this.data.recipe.steps[step].images
    wx.previewImage({ urls: images, current: images[index] })
  }
})
