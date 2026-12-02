const { request, upload, chooseImages, toast } = require('../../utils/request')

// 与后端提交接口的限制保持一致
const MAX_CONTENT = 500
const MAX_IMAGES = 3

Page({
  data: {
    content: '',
    contact: '',
    // 已经传到服务器的截图地址
    images: [],
    maxContent: MAX_CONTENT,
    maxImages: MAX_IMAGES,
    submitting: false
  },

  onContent(e) {
    this.setData({ content: e.detail.value })
  },

  onContact(e) {
    this.setData({ contact: e.detail.value })
  },

  // 选截图并一张一张传上去。有一张失败就停下并提示，已经传好的留着
  addImages() {
    chooseImages(MAX_IMAGES - this.data.images.length).then((paths) => {
      if (!paths.length) return
      wx.showLoading({ title: '上传中', mask: true })
      const images = this.data.images.slice()
      paths.reduce((done, path) => done.then(() => upload(path)).then((url) => { images.push(url) }), Promise.resolve())
        .then(() => {
          wx.hideLoading()
          this.setData({ images })
        })
        // 先关掉"上传中"再提示，否则提示会被一起关掉
        .catch((e) => {
          wx.hideLoading()
          this.setData({ images })
          toast(e.message)
        })
    })
  },

  removeImage(e) {
    const images = this.data.images.slice()
    images.splice(e.currentTarget.dataset.index, 1)
    this.setData({ images })
  },

  previewImage(e) {
    wx.previewImage({ urls: this.data.images, current: this.data.images[e.currentTarget.dataset.index] })
  },

  submit() {
    const content = this.data.content.trim()
    if (!content) {
      toast('先写一点内容再提交')
      return
    }
    this.setData({ submitting: true })
    request({ url: '/api/feedback', method: 'POST', data: { content, contact: this.data.contact.trim(), images: this.data.images } })
      .then(() => {
        // 提示留在上一个页面显示，返回之后用户还能看到
        wx.navigateBack({
          complete: () => wx.showToast({ title: '已收到，谢谢你的反馈', icon: 'none', duration: 2500 })
        })
      })
      .catch((e) => {
        this.setData({ submitting: false })
        toast(e.message)
      })
  }
})
