const { request, toast } = require('../../utils/request')
const { mealOrderTemplateId } = require('../../utils/config')
const { coverStyle, thumbUrl } = require('../../utils/util')

Page({
  data: {
    title: '来我家吃饭',
    mealTime: '',
    remark: '',
    recipes: [],
    selectedCount: 0,
    loaded: false,
    submitting: false
  },

  onLoad(options) {
    // 从"我的菜谱"批量选菜过来时，只勾选带过来的那些；直接进入时默认全选（把整本菜谱发给好友挑）
    const preset = options.ids ? options.ids.split(',').map(Number) : null
    request({ url: '/api/recipe/list' })
      .then((list) => {
        const recipes = list.map((r) => ({
          id: r.id, name: r.name, category: r.category, coverUrl: thumbUrl(r.coverUrl),
          initial: r.name.slice(0, 1), coverStyle: coverStyle(r.name),
          checked: preset ? preset.indexOf(r.id) >= 0 : true
        }))
        // 勾选的排在前面，方便确认带过来的是哪些
        if (preset) recipes.sort((a, b) => Number(b.checked) - Number(a.checked))
        this.setData({ recipes, selectedCount: recipes.filter((r) => r.checked).length, loaded: true })
      })
      .catch((e) => {
        this.setData({ loaded: true })
        toast(e.message)
      })
  },

  onField(e) {
    this.setData({ [e.currentTarget.dataset.field]: e.detail.value })
  },

  toggle(e) {
    const index = e.currentTarget.dataset.index
    const checked = !this.data.recipes[index].checked
    this.setData({
      [`recipes[${index}].checked`]: checked,
      selectedCount: this.data.selectedCount + (checked ? 1 : -1)
    })
  },

  toggleAll() {
    const checked = this.data.selectedCount < this.data.recipes.length
    this.setData({
      recipes: this.data.recipes.map((r) => ({ ...r, checked })),
      selectedCount: checked ? this.data.recipes.length : 0
    })
  },

  askSubscribe() {
    return new Promise((resolve) => {
      if (!mealOrderTemplateId) {
        resolve(false)
        return
      }
      wx.requestSubscribeMessage({
        tmplIds: [mealOrderTemplateId],
        success: (res) => resolve(res[mealOrderTemplateId] === 'accept'),
        fail: () => resolve(false)
      })
    })
  },

  submit() {
    const { title, mealTime, remark, recipes, submitting } = this.data
    if (!title.trim()) {
      toast('给这次饭局起个名字')
      return
    }
    const recipeIds = recipes.filter((r) => r.checked).map((r) => r.id)
    if (!recipeIds.length) {
      toast('至少选一道菜')
      return
    }
    if (submitting) return
    this.setData({ submitting: true })
    // 微信规定订阅消息的授权弹窗必须由用户点击触发，所以放在点"生成菜单"的这一刻问。
    // 没配模板、用户拒绝或弹窗失败都不影响发起饭局，只是收不到提醒
    this.askSubscribe()
      .then((subscribed) => request({ url: '/api/meal', method: 'POST', data: { title, mealTime, remark, recipeIds, subscribed } }))
      // 用 redirectTo：从点菜页返回时直接回到列表，而不是回到这个已提交的表单
      .then((meal) => wx.redirectTo({ url: '/pages/meal-order/index?code=' + meal.shareCode + '&created=1' }))
      .catch((e) => {
        this.setData({ submitting: false })
        toast(e.message)
      })
  }
})
