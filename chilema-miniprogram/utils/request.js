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
  if (msg.indexOf('timeout') >= 0) return '服务器没有响应，请检查网络后重试'
  if (msg.indexOf('domain') >= 0) return '这个地址不在小程序的合法域名里。真机调试请打开右上角「···」里的开发调试'
  return '连接不上服务器，请检查网络'
}
const CODE_UNAUTHORIZED = 401

let loginPromise = null

// 登录：wx.login 拿 code 换后端 token。并发调用共用同一个 Promise，避免重复登录
function login() {
  if (loginPromise) return loginPromise
  loginPromise = new Promise((resolve, reject) => {
    const doLogin = (code) => {
      wx.request({
        url: baseUrl + '/api/auth/login',
        method: 'POST',
        timeout: TIMEOUT,
        data: { code, mockUser },
        success: (res) => {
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
  const clear = () => { loginPromise = null }
  loginPromise.then(clear, clear)
  return loginPromise
}

function ensureLogin() {
  return wx.getStorageSync('token') ? Promise.resolve() : login()
}

// 统一处理返回体：成功返回 data；401 时重新登录并重试一次；其余抛出带 message 的错误
function handleBody(body, retry, retried) {
  if (body && body.code === CODE_OK) return body.data
  if (body && body.code === CODE_UNAUTHORIZED && !retried) {
    wx.removeStorageSync('token')
    return login().then(() => retry())
  }
  throw new Error((body && body.message) || '请求失败')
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
          resolve(handleBody(res.data, () => request(options, true), retried))
        } catch (e) {
          reject(e)
        }
      },
      fail: (err) => reject(new Error(failMessage(err)))
    })
  }))
}

// 上传本地图片，默认走通用图片上传接口，返回值为接口的 data
function upload(filePath, url, retried) {
  const target = url || '/api/file/upload'
  return ensureLogin().then(() => new Promise((resolve, reject) => {
    wx.uploadFile({
      url: baseUrl + target,
      filePath,
      name: 'file',
      timeout: TIMEOUT_SLOW,
      header: { Authorization: wx.getStorageSync('token') },
      success: (res) => {
        try {
          // uploadFile 返回的 data 是字符串，需要自己解析
          resolve(handleBody(JSON.parse(res.data), () => upload(filePath, url, true), retried))
        } catch (e) {
          reject(e instanceof SyntaxError ? new Error('上传失败，请重试') : e)
        }
      },
      fail: (err) => reject(new Error(failMessage(err)))
    })
  }))
}

// 让用户从相册或相机选一张压缩图，返回本地临时路径；用户取消时返回 null
function chooseImage() {
  return new Promise((resolve) => {
    wx.chooseMedia({
      count: 1,
      mediaType: ['image'],
      sizeType: ['compressed'],
      success: (res) => resolve(res.tempFiles[0].tempFilePath),
      fail: () => resolve(null)
    })
  })
}

function toast(message) {
  wx.showToast({ title: message || '操作失败', icon: 'none', duration: 2500 })
}

module.exports = { request, upload, login, ensureLogin, chooseImage, toast, TIMEOUT_SLOW }
