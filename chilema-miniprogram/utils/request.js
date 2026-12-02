const { baseUrl, mockUser } = require('./config')

const CODE_OK = 0
// 普通请求最多等 15 秒。微信默认要等 60 秒才判定失败，网络不通时页面会一直停在加载状态
const TIMEOUT = 15000
// 上传图片、智能识别本身就慢，单独给更长的时间
const TIMEOUT_SLOW = 70000

// 把微信给的失败原因转成用户能看懂的话，并把原始信息打到控制台方便排查
function failMessage(err) {
  console.error('请求失败', err)
  const msg = (err && err.errMsg) || ''
  let text = '连接不上服务器，请检查网络'
  if (msg.indexOf('timeout') >= 0) text = '服务器没有响应，请检查网络后重试'
  if (msg.indexOf('domain') >= 0) text = '这个地址不在小程序的合法域名里。真机调试请打开右上角「···」里的开发调试'
  return text + debugInfo(msg || '无')
}

// 开发阶段（后端地址还不是 https 域名）把实际请求的地址和原始原因也显示出来，
// 这样在手机上截个图就能看出问题在哪。正式上线换成 https 域名后，用户只会看到前面那句提示
function debugInfo(detail) {
  return baseUrl.indexOf('https://') === 0 ? '' : `（调试信息：${baseUrl}，${detail}）`
}

// 请求发出去了、也收到了回应，但回应不是后端正常返回的内容。
// 典型情况是后端服务没启动，前面的网关回了一个 502 错误页；这时 res.data 是一段网页而不是接口数据
function checkResponse(res) {
  if (res.statusCode === 413) throw new Error('文件太大了，请换一个小一点的')
  if (res.statusCode >= 500) throw new Error('服务器暂时不可用，请稍后再试' + debugInfo('HTTP ' + res.statusCode))
}

const CODE_UNAUTHORIZED = 401
// 登录失败后，这段时间内不再发起新的登录，直接沿用上次的失败原因。
// 后端出问题时，页面上的多个请求和用户的连续重试都会触发登录，不加限制会在几秒内发出十几次，给已经有问题的后端雪上加霜
const LOGIN_COOLDOWN = 5000

let loginPromise = null
let lastLoginFailure = null

// 登录：wx.login 拿 code 换后端 token。并发调用共用同一个 Promise，避免重复登录
function login() {
  // 1. 已经有一次登录在进行中，共用它的结果
  if (loginPromise) return loginPromise
  // 2. 刚刚才失败过，冷却期内不再重试
  if (lastLoginFailure && Date.now() - lastLoginFailure.time < LOGIN_COOLDOWN) {
    return Promise.reject(lastLoginFailure.error)
  }
  // 3. 发起登录
  loginPromise = new Promise((resolve, reject) => {
    const doLogin = (code) => {
      wx.request({
        url: baseUrl + '/api/auth/login',
        method: 'POST',
        timeout: TIMEOUT,
        data: { code, mockUser },
        success: (res) => {
          try {
            checkResponse(res)
          } catch (e) {
            reject(e)
            return
          }
          const body = res.data || {}
          if (body.code === CODE_OK) {
            wx.setStorageSync('token', body.data.token)
            wx.setStorageSync('user', body.data.user)
            resolve(body.data)
          } else {
            reject(new Error(body.message || '登录失败'))
          }
        },
        fail: (err) => reject(new Error(failMessage(err)))
      })
    }
    wx.login({
      // 微信自己的登录也可能因为网络卡住，同样限时
      timeout: 10000,
      success: (r) => doLogin(r.code),
      // 个别开发环境 wx.login 不可用，mock 登录模式下不需要 code，仍然继续
      fail: () => doLogin('')
    })
  })
  // 4. 结束后清掉进行中的标记；失败的话记下时间和原因，供冷却期内直接返回
  loginPromise.then(() => {
    loginPromise = null
    lastLoginFailure = null
  }, (error) => {
    loginPromise = null
    lastLoginFailure = { time: Date.now(), error }
  })
  return loginPromise
}

function ensureLogin() {
  return wx.getStorageSync('token') ? Promise.resolve() : login()
}

// 统一处理返回体：成功返回 data；401 时重新登录并重试一次；其余抛出带 message 的错误。
// 错误上带着后端的 code，页面需要区分"内容已不存在"（404）这类情况时可以用
function handleBody(body, retry, retried) {
  if (body && body.code === CODE_OK) return body.data
  if (body && body.code === CODE_UNAUTHORIZED && !retried) {
    wx.removeStorageSync('token')
    return login().then(() => retry())
  }
  const error = new Error((body && body.message) || '请求失败')
  error.code = body && body.code
  throw error
}

function request(options, retried) {
  return ensureLogin().then(() => new Promise((resolve, reject) => {
    wx.request({
      url: baseUrl + options.url,
      method: options.method || 'GET',
      data: options.data,
      timeout: options.timeout || TIMEOUT,
      header: { Authorization: wx.getStorageSync('token') },
      success: (res) => {
        try {
          checkResponse(res)
          resolve(handleBody(res.data, () => request(options, true), retried))
        } catch (e) {
          reject(e)
        }
      },
      fail: (err) => reject(new Error(failMessage(err)))
    })
  }))
}

// 上传本地图片，默认走通用图片上传接口，返回值为接口的 data。timeout 不传按图片的时长等，视频文件大，调用方自己传更长的
function upload(filePath, url, retried, timeout) {
  const target = url || '/api/file/upload'
  return ensureLogin().then(() => new Promise((resolve, reject) => {
    wx.uploadFile({
      url: baseUrl + target,
      filePath,
      name: 'file',
      timeout: timeout || TIMEOUT_SLOW,
      header: { Authorization: wx.getStorageSync('token') },
      success: (res) => {
        try {
          checkResponse(res)
          // uploadFile 返回的 data 是字符串，需要自己解析
          resolve(handleBody(JSON.parse(res.data), () => upload(filePath, url, true, timeout), retried))
        } catch (e) {
          reject(e instanceof SyntaxError ? new Error('上传失败，请重试') : e)
        }
      },
      fail: (err) => reject(new Error(failMessage(err)))
    })
  }))
}

// 让用户从相册或相机选最多 count 张压缩图，返回本地临时路径的数组；用户取消时返回空数组
function chooseImages(count) {
  return new Promise((resolve) => {
    wx.chooseMedia({
      count,
      mediaType: ['image'],
      sizeType: ['compressed'],
      success: (res) => resolve(res.tempFiles.map((f) => f.tempFilePath)),
      fail: () => resolve([])
    })
  })
}

// 只选一张图，返回本地临时路径；用户取消时返回 null
function chooseImage() {
  return chooseImages(1).then((paths) => paths[0] || null)
}

function toast(message) {
  wx.showToast({ title: message || '操作失败', icon: 'none', duration: 2500 })
}

module.exports = { request, upload, login, ensureLogin, chooseImage, chooseImages, toast, TIMEOUT_SLOW }
