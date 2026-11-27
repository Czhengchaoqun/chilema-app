const { ensureLogin } = require('./utils/request')

App({
  onLaunch() {
    // 启动时静默登录；失败不打断，各页面发请求时会再次尝试
    ensureLogin().catch(() => {})
  }
})
