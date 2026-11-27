// 小程序的配置。这个文件会提交到代码仓库，所以这里只放默认值，不要写真实的服务器地址。
// 真实地址写在同目录的 config.local.js 里，那个文件不会被提交。做法见 config.local.example.js

const defaults = {
  // 后端地址。默认连本机启动的后端
  baseUrl: 'http://localhost:8080',

  // 仅在后端 app.wx.mock-login=true 时生效：模拟的用户身份。
  // 想在开发者工具里扮演"好友"，把它改成 friend1 / friend2 后重新编译即可
  mockUser: 'host',

  // "好友点菜提醒"用的订阅消息模板 ID，在微信公众平台「订阅消息」里申请后填写。
  // 留空则不显示提醒开关。要和后端的 WX_SUBSCRIBE_TEMPLATE_ID 填同一个
  mealOrderTemplateId: ''
}

// 本地覆盖：有 config.local.js 就用它里面的值覆盖默认值，没有这个文件时直接用默认值
let local = {}
try {
  local = require('./config.local.js')
} catch (e) {
  // 没有本地配置文件是正常情况（比如刚克隆下来的仓库），不需要处理
}

module.exports = Object.assign({}, defaults, local)
