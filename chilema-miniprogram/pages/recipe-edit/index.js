const { request, upload, chooseImages, toast, TIMEOUT_SLOW } = require('../../utils/request')

// 新菜谱写到一半退出时自动存到本地，下次进来可以接着写
const DRAFT_KEY = 'recipe_draft'

const PRESET_CATEGORIES = ['荤菜', '素菜', '汤羹', '主食', '凉菜', '甜品', '饮品', '其他']

// 适合哪一餐，可多选
const MEAL_TYPES = ['早餐', '午餐', '晚餐']
// 成品图最多几张，与后端的限制保持一致
const MAX_IMAGES = 9
// 一步最多配几张图，与后端的限制保持一致
const MAX_STEP_IMAGES = 6
// 视频：最长拍/选多少秒、文件最大多少、上传最多等多久。大小上限和后端、网关的限制一致
const MAX_VIDEO_SECONDS = 60
const MAX_VIDEO_BYTES = 50 * 1024 * 1024
const VIDEO_UPLOAD_TIMEOUT = 300000
// 粘贴的内容里带有小红书的分享链接时，走"链接导入"；否则当作一段菜谱文字来识别
const SHARE_LINK = /https?:\/\/[^\s]*(xhslink\.|xiaohongshu\.com)/
// 截图识别一次最多选几张、每张转成文字后最长多少，与后端的限制保持一致
const MAX_SHOTS = 10
const MAX_SHOT_CHARS = 6000000
// 智能导入的三种方式。截图哪个平台都能用，放在最前面；链接目前只支持小红书
const IMPORT_WAYS = [
  { way: 'shot', icon: '/images/add/camera.svg', title: '截图识别', desc: `拍照或选菜谱截图，支持长截图，一次最多 ${MAX_SHOTS} 张` },
  { way: 'xhs', icon: '/images/add/link.svg', title: '小红书链接导入', desc: '粘贴笔记的分享链接，图片一起带过来' },
  { way: 'text', icon: '/images/add/text.svg', title: '粘贴文字', desc: '粘贴一段菜谱文字，自动拆成食材和步骤' }
]
// 一次请求里所有图片合计最长多少，网关只收 12MB 以内的请求
const MAX_TOTAL_CHARS = 9000000

// 把一步整理成表单里的样子。早期一步只有一张图（imageUrl），统一成图片列表
function toFormStep(step) {
  return { text: step.text || '', images: step.images || (step.imageUrl ? [step.imageUrl] : []) }
}

function emptyForm() {
  return { id: null, name: '', images: [], videoUrl: '', category: '', mealTypes: [], ingredients: [], steps: [], remark: '', publicFlag: false, importSource: '', sourceText: '' }
}

// 页面模板里没法判断"数组里有没有某一项"，所以把选中的用餐时段转成带选中状态的列表给页面用
function mealChips(selected) {
  return MEAL_TYPES.map((name) => ({ name, active: selected.indexOf(name) >= 0 }))
}

Page({
  data: {
    form: emptyForm(),
    categories: PRESET_CATEGORIES,
    mealChips: mealChips([]),
    maxImages: MAX_IMAGES,
    maxStepImages: MAX_STEP_IMAGES,
    maxVideoSeconds: MAX_VIDEO_SECONDS,
    // 正在拖动的图现在排在第几张，-1 表示没有在拖
    dragIndex: -1,
    // 正在拖的是哪一步的步骤图；-1 表示拖的是成品图
    dragStep: -1,
    // 是否展开食材、步骤、备注。手动录入时默认收起，只需要菜名
    showMore: false,
    showPaste: false,
    pasteText: '',
    importWays: IMPORT_WAYS,
    // 导入面板现在停在哪：空串是选方式，xhs 是小红书链接，text 是粘贴文字
    importWay: '',
    saving: false,
    // 导入、识别时的进度面板：一共哪几步、现在到第几步
    showProgress: false,
    progressSteps: [],
    progressIndex: 0
  },

  onLoad(options) {
    if (options.id) {
      wx.setNavigationBarTitle({ title: '编辑菜谱' })
      request({ url: '/api/recipe/' + options.id })
        .then((r) => this.setData({
          form: {
            id: r.id,
            name: r.name,
            images: r.images || [],
            videoUrl: r.videoUrl || '',
            category: r.category,
            mealTypes: r.mealTypes || [],
            ingredients: r.ingredients,
            steps: r.steps.map(toFormStep),
            remark: r.remark || '',
            publicFlag: r.publicFlag,
            importSource: r.importSource || '',
            sourceText: r.sourceText || ''
          },
          mealChips: mealChips(r.mealTypes || []),
          showMore: true
        }))
        .catch((e) => toast(e.message))
      return
    }
    // 新增时如果有上次没写完的草稿，先问要不要接着写；选了"接着写"就不再走各种录入方式的初始动作
    this.isNew = true
    const draft = wx.getStorageSync(DRAFT_KEY)
    if (draft && draft.name) {
      wx.showModal({
        title: '接着上次的写？',
        content: `上次有一道"${draft.name}"没写完。`,
        confirmText: '接着写',
        cancelText: '不要了',
        success: (res) => {
          if (res.confirm) {
            const form = { ...emptyForm(), ...draft, id: null }
            // 支持多张成品图之前存下的草稿只有一张封面，转成图片列表
            if (!form.images.length && draft.coverUrl) form.images = [draft.coverUrl]
            delete form.coverUrl
            form.steps = (form.steps || []).map(toFormStep)
            this.setData({ form, mealChips: mealChips(form.mealTypes), showMore: true })
          } else {
            wx.removeStorageSync(DRAFT_KEY)
            this.startMode(options.mode)
          }
        }
      })
      return
    }
    this.startMode(options.mode)
  },

  // 页面被关掉或切到后台时存草稿。只存新增的、填了菜名且还没保存成功的内容
  onUnload() {
    this.saveDraft()
    clearTimeout(this.progressTimer)
  },

  onHide() {
    this.saveDraft()
  },

  saveDraft() {
    if (!this.isNew || this.saved) return
    const form = this.data.form
    if (form.name.trim()) {
      wx.setStorageSync(DRAFT_KEY, form)
    }
  },

  // 按入口选择的添加方式做初始动作。手动录入不需要额外动作，直接填表单
  startMode(mode) {
    if (mode === 'import') this.openPaste()
  },

  // ---------- 基本信息 ----------

  onField(e) {
    this.setData({ ['form.' + e.currentTarget.dataset.field]: e.detail.value })
  },

  onCategory(e) {
    const name = e.currentTarget.dataset.name
    this.setData({ 'form.category': this.data.form.category === name ? '' : name })
  },

  onMealType(e) {
    const name = e.currentTarget.dataset.name
    const selected = this.data.form.mealTypes
    const mealTypes = selected.indexOf(name) >= 0 ? selected.filter((m) => m !== name) : selected.concat(name)
    this.setData({ 'form.mealTypes': mealTypes, mealChips: mealChips(mealTypes) })
  },

  // ---------- 视频 ----------

  // 从相册选或现拍一段视频，传好后填到表单里。一道菜只放一个视频
  addVideo() {
    wx.chooseMedia({
      count: 1,
      mediaType: ['video'],
      maxDuration: MAX_VIDEO_SECONDS,
      sizeType: ['compressed'],
      success: (res) => {
        const file = res.tempFiles[0]
        // 1. 从相册选的视频不受上面时长的限制，这里自己再检查一遍
        if (file.duration > MAX_VIDEO_SECONDS + 1) {
          toast(`视频最长 ${MAX_VIDEO_SECONDS} 秒，这段有 ${Math.round(file.duration)} 秒`)
          return
        }
        if (file.size > MAX_VIDEO_BYTES) {
          toast('视频太大了，请换一段短一点的')
          return
        }
        // 2. 上传。视频比图片大得多，等的时间给长一些
        wx.showLoading({ title: '视频上传中', mask: true })
        upload(file.tempFilePath, '/api/file/upload/video', false, VIDEO_UPLOAD_TIMEOUT)
          .then((url) => {
            wx.hideLoading()
            this.setData({ 'form.videoUrl': url })
          })
          // 先关掉"上传中"再提示，否则提示会被一起关掉
          .catch((e) => {
            wx.hideLoading()
            toast(e.message)
          })
      }
    })
  },

  removeVideo() {
    wx.showModal({
      title: '去掉这段视频？',
      confirmText: '去掉',
      success: (res) => {
        if (res.confirm) this.setData({ 'form.videoUrl': '' })
      }
    })
  },

  // ---------- 成品图 ----------

  addImages() {
    // 1. 还能加几张就让用户最多选几张
    chooseImages(MAX_IMAGES - this.data.form.images.length).then((paths) => {
      if (!paths.length) return
      // 2. 一张一张传，传好一张显示一张
      let chain = Promise.resolve()
      paths.forEach((path, i) => {
        chain = chain
          .then(() => {
            wx.showLoading({ title: `上传中 ${i + 1}/${paths.length}`, mask: true })
            return upload(path)
          })
          .then((url) => this.setData({ 'form.images': this.data.form.images.concat(url) }))
      })
      // 3. 中途某一张失败就停下来，已经传好的保留。先关掉"上传中"再提示，否则提示会被一起关掉
      chain.then(() => wx.hideLoading(), (e) => {
        wx.hideLoading()
        toast(e.message)
      })
    })
  },

  removeImage(e) {
    const images = this.data.form.images.slice()
    images.splice(e.currentTarget.dataset.index, 1)
    this.setData({ 'form.images': images })
  },

  // ---------- 拖动排序：长按一张图开始，手指移到哪个格子，这张图就挪到哪个位置。成品图和每一步的步骤图共用 ----------

  // 正在拖的那一组图在表单里的位置和内容。step 为 -1 是成品图，否则是第 step 步的步骤图
  dragPath(step) {
    return step < 0 ? 'form.images' : `form.steps[${step}].images`
  },

  dragImages(step) {
    return step < 0 ? this.data.form.images : this.data.form.steps[step].images
  },

  onDragStart(e) {
    const index = e.currentTarget.dataset.index
    // 步骤图的格子上带着它是第几步，成品图的格子没有
    const step = e.currentTarget.dataset.step === undefined ? -1 : e.currentTarget.dataset.step
    if (this.dragImages(step).length < 2) return
    this.dragWanted = true
    // 1. 量出每个格子的中心点。用整页坐标（加上页面已经滚动的距离），这样即使拖动中页面动了也不会算错
    wx.createSelectorQuery()
      .selectAll(step < 0 ? '.photo-item' : '.step-photo-' + step).boundingClientRect()
      .selectViewport().scrollOffset()
      .exec((res) => {
        // 2. 量的过程是异步的，手指这时可能已经抬起来了，那就不进入拖动
        if (!this.dragWanted || !res[0] || !res[0].length) return
        const scrollTop = res[1].scrollTop
        this.dragSlots = res[0].map((r) => ({ x: r.left + r.width / 2, y: r.top + scrollTop + r.height / 2 }))
        this.setData({ dragIndex: index, dragStep: step })
        wx.vibrateShort({ type: 'light' })
      })
  },

  onDragMove(e) {
    const from = this.data.dragIndex
    if (from < 0) return
    // 1. 找出离手指最近的格子
    const { pageX, pageY } = e.touches[0]
    let to = from
    let nearest = Infinity
    this.dragSlots.forEach((slot, i) => {
      const distance = (slot.x - pageX) * (slot.x - pageX) + (slot.y - pageY) * (slot.y - pageY)
      if (distance < nearest) {
        nearest = distance
        to = i
      }
    })
    if (to === from) return
    // 2. 把拖着的这张挪到那个位置，中间的图依次让位
    const images = this.dragImages(this.data.dragStep).slice()
    images.splice(to, 0, images.splice(from, 1)[0])
    this.setData({ [this.dragPath(this.data.dragStep)]: images, dragIndex: to })
  },

  onDragEnd() {
    this.dragWanted = false
    if (this.data.dragIndex >= 0) this.setData({ dragIndex: -1, dragStep: -1 })
  },

  // 点第一张（封面）直接看大图；点其他的可以选择设为封面
  onImageTap(e) {
    const index = e.currentTarget.dataset.index
    const images = this.data.form.images
    const preview = () => wx.previewImage({ urls: images, current: images[index] })
    if (index === 0) {
      preview()
      return
    }
    wx.showActionSheet({
      itemList: ['设为封面', '查看大图'],
      success: (res) => {
        if (res.tapIndex === 1) {
          preview()
          return
        }
        // 封面就是第一张，把选中的这张挪到最前面
        const list = images.slice()
        list.unshift(list.splice(index, 1)[0])
        this.setData({ 'form.images': list })
      }
    })
  },

  onPublic(e) {
    this.setData({ 'form.publicFlag': e.detail.value })
  },

  toggleMore() {
    this.setData({ showMore: !this.data.showMore })
  },

  // ---------- 食材 ----------

  addIngredient() {
    this.setData({ 'form.ingredients': this.data.form.ingredients.concat({ name: '', amount: '' }) })
  },

  removeIngredient(e) {
    const list = this.data.form.ingredients.slice()
    list.splice(e.currentTarget.dataset.index, 1)
    this.setData({ 'form.ingredients': list })
  },

  onIngredient(e) {
    const { index, field } = e.currentTarget.dataset
    this.setData({ [`form.ingredients[${index}].${field}`]: e.detail.value })
  },

  // ---------- 步骤 ----------

  addStep() {
    this.setData({ 'form.steps': this.data.form.steps.concat({ text: '', images: [] }) })
  },

  removeStep(e) {
    const list = this.data.form.steps.slice()
    list.splice(e.currentTarget.dataset.index, 1)
    this.setData({ 'form.steps': list })
  },

  onStep(e) {
    this.setData({ [`form.steps[${e.currentTarget.dataset.index}].text`]: e.detail.value })
  },

  // 给一步添加步骤图，可以一次选多张
  chooseStepImage(e) {
    const step = e.currentTarget.dataset.step
    chooseImages(MAX_STEP_IMAGES - this.data.form.steps[step].images.length).then((paths) => {
      if (!paths.length) return
      // 一张一张传，传好一张显示一张；中途某一张失败就停下来，已经传好的保留
      let chain = Promise.resolve()
      paths.forEach((path, i) => {
        chain = chain
          .then(() => {
            wx.showLoading({ title: `上传中 ${i + 1}/${paths.length}`, mask: true })
            return upload(path)
          })
          .then((url) => this.setData({ [`form.steps[${step}].images`]: this.data.form.steps[step].images.concat(url) }))
      })
      // 微信里"加载中"和提示共用一个位置，关掉加载中会把刚弹出的提示一起关掉，所以一律先关加载中、再弹提示
      chain.then(() => wx.hideLoading(), (err) => {
        wx.hideLoading()
        toast(err.message)
      })
    })
  },

  removeStepImage(e) {
    const { step, index } = e.currentTarget.dataset
    const images = this.data.form.steps[step].images.slice()
    images.splice(index, 1)
    this.setData({ [`form.steps[${step}].images`]: images })
  },

  // 点步骤图看大图，可以左右滑着看这一步的全部图片
  previewStepImage(e) {
    const { step, index } = e.currentTarget.dataset
    const images = this.data.form.steps[step].images
    wx.previewImage({ urls: images, current: images[index] })
  },

  // ---------- 智能识别 ----------

  // 打开进度面板。steps 是各步的说明；waits[i] 是第 i 步停留多少毫秒后自动进到下一步，
  // 不填的那一步要等调用 nextProgress 才往下走。
  // 后端一次请求做完所有事，中途不回报进度，所以请求发出后的几步是按通常耗时估的，最后一步会一直停到真正结束
  startProgress(steps, waits) {
    this.progressWaits = waits
    this.setData({ showProgress: true, progressSteps: steps, progressIndex: 0 })
    this.scheduleProgress()
  },

  scheduleProgress() {
    clearTimeout(this.progressTimer)
    const wait = this.progressWaits[this.data.progressIndex]
    if (wait) this.progressTimer = setTimeout(() => this.nextProgress(), wait)
  },

  nextProgress() {
    if (!this.data.showProgress || this.data.progressIndex >= this.data.progressSteps.length - 1) return
    this.setData({ progressIndex: this.data.progressIndex + 1 })
    this.scheduleProgress()
  },

  // 进度面板打开时拦住下面页面的滑动
  noop() {},

  stopProgress() {
    clearTimeout(this.progressTimer)
    this.setData({ showProgress: false })
  },

  // 打开导入面板，先让用户选方式。不主动读剪贴板，链接和文字都由用户自己粘贴
  openPaste() {
    this.setData({ showPaste: true, importWay: '' })
  },

  closePaste() {
    this.setData({ showPaste: false })
  },

  // 选了导入方式：截图直接去选图，另外两种进到各自的输入页
  onImportWay(e) {
    const way = e.currentTarget.dataset.way
    if (way === 'shot') {
      this.recognizeImage()
      return
    }
    this.setData({ importWay: way, pasteText: '' })
  },

  backImportWay() {
    this.setData({ importWay: '' })
  },

  onPasteInput(e) {
    this.setData({ pasteText: e.detail.value })
  },

  recognizeText() {
    const text = this.data.pasteText.trim()
    // 在"粘贴文字"里贴了小红书链接也按链接导入，不让用户白跑一趟
    const isLink = SHARE_LINK.test(text)
    if (this.data.importWay === 'xhs' && !isLink) {
      toast(text ? '没有找到小红书的分享链接，请确认复制的是笔记的链接' : '先粘贴小红书的分享链接')
      return
    }
    if (!text) {
      toast('先粘贴一段菜谱文字')
      return
    }
    // 链接导入要打开对方页面、转存图片、读图上的字，比识别文字慢，步骤也多
    if (isLink) {
      this.startProgress(['正在打开笔记', '正在转存图片', '正在读图片上的用量', '正在整理食材和步骤'], [2000, 3000, 7000])
    } else {
      this.startProgress(['正在阅读文字', '正在整理食材和步骤'], [2000])
    }
    request({ url: isLink ? '/api/recipe/import/link' : '/api/recipe/recognize/text', method: 'POST', data: { text }, timeout: TIMEOUT_SLOW })
      .then((draft) => {
        this.stopProgress()
        // 粘贴的是文字时，这段文字本身就是原文
        this.applyDraft(draft, isLink ? '' : text)
        this.setData({ showPaste: false, pasteText: '' })
      })
      .catch((e) => {
        this.stopProgress()
        toast(e.message)
      })
  },

  // 选一张或几张截图，合在一起识别成一道菜。视频里的配料和步骤常分在几个画面里，所以允许多选；
  // 长截图由后端切成几段再识别
  recognizeImage() {
    chooseImages(MAX_SHOTS).then((paths) => {
      if (!paths.length) return
      // 第一步（读取图片）在手机上做，做完才往下走；后面几步在后端，按通常耗时推进
      this.startProgress(['正在读取图片', '正在上传图片', '正在识别图片上的文字', '正在整理食材和步骤'], [0, 3000, 9000])
      // 1. 把每张图读成一段文字，和识别请求一起发给后端
      const fs = wx.getFileSystemManager()
      let images
      try {
        images = paths.map((path) => {
          const ext = (path.split('.').pop() || '').toLowerCase()
          const type = ['png', 'gif', 'webp'].indexOf(ext) >= 0 ? ext : 'jpeg'
          return `data:image/${type};base64,` + fs.readFileSync(path, 'base64')
        })
      } catch (e) {
        this.stopProgress()
        toast('图片读取失败，请重试')
        return
      }
      const total = images.reduce((sum, image) => sum + image.length, 0)
      if (total > MAX_TOTAL_CHARS || images.some((image) => image.length > MAX_SHOT_CHARS)) {
        this.stopProgress()
        toast('图片太大了，请少选几张或换小一点的图')
        return
      }
      // 2. 识别
      this.nextProgress()
      request({ url: '/api/recipe/recognize/images', method: 'POST', data: { images }, timeout: TIMEOUT_SLOW })
        .then((draft) => {
          this.stopProgress()
          this.applyDraft(draft)
          this.setData({ showPaste: false })
        })
        .catch((e) => {
          this.stopProgress()
          toast(e.message)
        })
    })
  },

  // 把识别或导入的结果回填到表单，由用户检查修改后再保存。带了图片就用带来的，没带就保留已经选好的。
  // sourceText：结果里没带原文时用它当原文
  applyDraft(draft, sourceText) {
    const category = this.data.categories.indexOf(draft.category) >= 0 ? draft.category : ''
    const images = draft.images && draft.images.length ? draft.images : this.data.form.images
    this.setData({
      'form.images': images,
      // 导入的是视频笔记时把视频一起带进来；没带视频就保留已经选好的
      'form.videoUrl': draft.videoUrl || this.data.form.videoUrl,
      'form.name': draft.name || '',
      'form.category': category,
      'form.ingredients': (draft.ingredients || []).map((i) => ({ name: i.name || '', amount: i.amount || '' })),
      // 截图识别会把截图里每一步的照片取出来，和步骤一一对应
      'form.steps': (draft.steps || []).map((text, i) => ({ text, images: (draft.stepImages || [])[i] ? [draft.stepImages[i]] : [] })),
      'form.remark': draft.remark || '',
      'form.importSource': draft.importSource || '',
      // 智能导入的菜默认公开到广场，不想公开的保存前自己关掉
      'form.publicFlag': true,
      'form.sourceText': draft.sourceText || sourceText || '',
      showMore: true
    })
    wx.showToast({ title: '已填好，请检查后保存', icon: 'none' })
  },

  // ---------- 保存 ----------

  save(e) {
    const again = e.currentTarget.dataset.again === '1'
    const form = this.data.form
    if (!form.name.trim()) {
      toast('请填写菜名')
      return
    }
    if (this.data.saving) return
    this.setData({ saving: true })
    request({ url: '/api/recipe', method: 'POST', data: form })
      .then((saved) => {
        // 公开的菜谱如果需要人工审核，告诉用户为什么广场上暂时看不到
        const pending = saved.publicFlag && saved.auditStatus === 1
        // 保存成功，草稿作废
        wx.removeStorageSync(DRAFT_KEY)
        if (again) {
          // 连续添加：清空表单留在当前页，方便一口气录入多道菜
          this.setData({ form: emptyForm(), mealChips: mealChips([]), saving: false })
          wx.showToast({ title: pending ? '已保存，审核通过后会出现在广场' : '已保存，继续添加下一道', icon: 'none' })
        } else {
          // 标记已保存，离开页面时就不会再把这份内容存成草稿
          this.saved = true
          wx.navigateBack()
          if (pending) wx.showToast({ title: '已保存，审核通过后会出现在广场', icon: 'none', duration: 3000 })
        }
      })
      .catch((err) => {
        this.setData({ saving: false })
        toast(err.message)
      })
  }
})
