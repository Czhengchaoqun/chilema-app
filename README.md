# 今儿吃了嘛

自己的菜谱本 + 好友拼单点菜。

```
chilema-app/
├── chilema-backend/           后端，Maven 多模块工程
│   ├── pom.xml
│   ├── chilema-common/        公共模块：两个后端服务共用的表结构、实体和基础类
│   ├── chilema-server/        小程序后端，端口 8080
│   └── chilema-admin/         管理后台，端口 8081，和小程序后端是两个独立的服务，共用同一个数据库
├── chilema-miniprogram/       微信小程序，原生框架
├── brand/                     头像等素材
└── start.sh                   一键构建并启动两个后端服务
```

后端是 Spring Boot 2.7 + MyBatis-Plus，JDK 8。

## 本地运行

### 1. 启动后端

最简单的方式是在项目根目录执行 `./start.sh`，它会构建并在后台启动两个服务，`./start.sh stop` 停止。

也可以手动启动。第一次运行，或者改了 `chilema-common/` 里的代码之后，先在 `chilema-backend` 目录构建一次：

```bash
cd chilema-backend
mvn -DskipTests install
```

然后分别启动两个服务（各开一个终端）：

```bash
cd chilema-backend/chilema-server && mvn spring-boot:run    # 小程序后端，http://localhost:8080
cd chilema-backend/chilema-admin && mvn spring-boot:run     # 管理后台，http://localhost:8081
```

开发环境用 H2 文件库，数据在 `chilema-backend/chilema-server/data/`，图片在 `chilema-backend/chilema-server/uploads/`，不需要装 MySQL。
表结构在启动时由 `chilema-backend/chilema-common/src/main/resources/schema.sql` 自动创建。

管理后台直接读写 `chilema-server/data/` 下的同一个库文件，所以**必须在 `chilema-admin` 目录下启动**，否则找不到数据。

### 2. 打开小程序

用微信开发者工具导入 `chilema-miniprogram/` 目录即可运行（`project.config.json` 里是游客 AppID，换成自己的 AppID 才能预览到手机和分享）。

后端地址默认是 `http://localhost:8080`。要连别的地址（真机调试、线上服务器）时，把 `chilema-miniprogram/utils/config.local.example.js` 复制为 `config.local.js`，在里面填 `baseUrl`。这个文件不会被提交，真实的服务器地址不会进入代码仓库。

### 3. 在开发者工具里模拟"好友"

后端默认是 mock 登录（`app.wx.mock-login=true`），不调用微信接口，身份由 `chilema-miniprogram/utils/config.js` 里的 `mockUser` 决定：

1. `mockUser = 'host'`：添加菜谱，发起点菜，在点菜页复制页面路径里的 `code`
2. 改成 `mockUser = 'friend1'`，清除缓存后重新编译，用编译模式打开 `pages/meal-order/index?code=xxx`，就是好友视角

### 4. 在手机上调试

1. 在 `project.config.json` 对应的项目里使用你自己的 AppID（测试号也可以），游客身份不能预览到手机。
2. 用 `./start.sh lan` 启动后端。脚本会打印电脑的局域网地址，并让图片地址也使用这个地址。
3. 把 `chilema-miniprogram/utils/config.local.js` 里的 `baseUrl` 改成脚本打印的地址（没有这个文件就按上面的方法创建）。
4. 手机和电脑连同一个 Wi-Fi，在开发者工具里点「预览」，用微信扫码。
5. 手机上打开小程序后，点右上角「···」→「开发调试」→ 打开调试，否则请求局域网地址会被拦截。

调试完把 `config.local.js` 里的 `baseUrl` 改回去或删掉这一项，并用 `./start.sh` 重新启动。

注意：局域网调试期间上传的图片，地址里带的是局域网 IP，换了网络后这些图片会显示不出来。

## 配置项

小程序后端的配置在 `chilema-backend/chilema-server/src/main/resources/application.yml`，可以用环境变量覆盖。管理后台只有一项 `UPLOAD_DIR`，要和小程序后端指向同一个目录。

| 环境变量 | 作用 |
| --- | --- |
| `WX_APP_ID` / `WX_APP_SECRET` | 小程序 AppID 和密钥，关闭 mock 登录后必填 |
| `WX_MOCK_LOGIN` | `false` 时走真实微信登录 |
| `UPLOAD_DIR` | 图片存储目录 |
| `UPLOAD_BASE_URL` | 图片对外访问前缀，要填小程序能访问到的后端地址 |
| `WX_CALLBACK_TOKEN` | 微信消息推送的 Token，用来校验图片检测回调。不填则拒绝所有回调 |
| `WX_SUBSCRIBE_TEMPLATE_ID` | 「好友点菜提醒」订阅消息的模板 ID，不填则不发提醒 |
| `WX_SUBSCRIBE_TITLE_KEY` / `WX_SUBSCRIBE_USER_KEY` / `WX_SUBSCRIBE_TIME_KEY` | 模板里三个字段的键名，默认 `thing1` / `thing2` / `time3` |
| `ANTHROPIC_API_KEY` | Claude API Key。不填时"粘贴识别 / 拍照识别"不可用，其他功能正常 |
| `ANTHROPIC_BASE_URL` | 可选，自定义 Claude 网关地址 |

## 管理后台

访问 `http://localhost:8081`，初始账号 `admin`，初始密码 `123456`。

初始账号和内置角色在管理后台首次启动时写入数据库，密码以加盐哈希保存。登录后页面顶部会一直提示修改初始密码，上线前务必改掉。

| 菜单 | 功能 |
| --- | --- |
| 仪表盘 | 待办数量、总量、最近 7 天新增 |
| 公开菜谱 | 查看内容，下架（要填原因）、通过、恢复上架 |
| 举报处理 | 下架被举报的菜谱，或忽略 |
| 图片审核 | 复核机器拿不准的图片，通过或删除 |
| 饭局 | 只读查看 |
| 小程序用户 | 限制某个用户公开内容，或解除限制 |
| 管理员 | 新增、编辑、分配角色、停用、重置密码、删除 |
| 角色权限 | 新增角色，勾选它能使用哪些菜单 |
| 操作日志 | 谁在什么时候做了什么 |

权限按菜单控制：一个角色能看到哪些菜单，就能调用对应的接口。改角色后立即生效，不用重新登录。

- 内置两个角色：超级管理员（全部功能）、内容审核员（内容管理的四个菜单）。
- 内置账号 `admin` 不能被停用、删除或改角色，避免所有人都进不了系统管理。
- 新建的管理员初始密码也是 `123456`。
- 登录态存在内存里，重启管理后台需要重新登录。同一 IP 10 分钟内输错 5 次密码会被暂时锁定。
- 上线时管理后台建议只在内网开放，或在 Nginx 里加 IP 白名单。

## 内容安全检测

用户提交的文字和图片会送微信内容安全接口检测。**mock 登录模式下检测自动关闭**，只有配置了真实 AppID、AppSecret 并关闭 mock 登录后才生效。

| 内容 | 处理方式 |
| --- | --- |
| 菜谱文字 | 保存时同步检测。违规的不让保存；机器拿不准的可以保存，但公开的菜谱要管理员通过后才进广场 |
| 昵称、饭局名称、备注 | 提交时同步检测，违规的不让提交 |
| 图片 | 上传后提交异步检测，几分钟到半小时出结果。违规的自动删除文件；拿不准的进后台"图片审核"等人工复核 |

图片检测结果靠微信回调通知，需要在微信公众平台「开发管理 → 开发设置 → 消息推送」里配置：

- URL：`https://你的域名/api/wx/callback`
- Token：自己定一个随机字符串，并通过 `WX_CALLBACK_TOKEN` 传给后端
- 消息加密方式：**明文模式**
- 数据格式：**JSON**

没有配置回调时，图片会一直停在"检测中"，可以在后台"图片审核"里筛选出来人工处理。

## 好友点菜提醒

好友在饭局里第一次点菜时，可以通过微信订阅消息提醒主人。需要先配置：

1. 在微信公众平台「功能 → 订阅消息」里选用一个一次性订阅模板，包含三个字段：饭局名称、点菜人、时间。
2. 把模板 ID 填到两个地方：后端的 `WX_SUBSCRIBE_TEMPLATE_ID`，和 `chilema-miniprogram/utils/config.js` 的 `mealOrderTemplateId`。
3. 在模板详情里查看三个字段的键名（形如 `thing1`、`thing2`、`time3`），和默认值不一样的话通过上表的环境变量改。

微信规定用户同意一次只能发一条消息，所以：发起饭局时同意一次，会在第一位好友点菜时提醒；之后想继续收到提醒，要在点菜页的"查看已点"里再点一次"开启提醒"。

mock 登录模式下不会发送。

## 上线

```bash
cd chilema-backend
mvn -DskipTests package
java -jar chilema-server/target/chilema-server-1.0.0-SNAPSHOT.jar --spring.profiles.active=prod
java -jar chilema-admin/target/chilema-admin-1.0.0-SNAPSHOT.jar --spring.profiles.active=prod
```

`prod` 环境使用 MySQL，连接信息通过 `MYSQL_HOST` / `MYSQL_PORT` / `MYSQL_DB` / `MYSQL_USER` / `MYSQL_PASSWORD` 传入，需要先建好空库。两个服务要连同一个库，`UPLOAD_DIR` 也要指向同一个目录。

上线前还需要：

- 一个已备案的域名并配置 HTTPS，在小程序后台把它加到 request、uploadFile 和 downloadFile 的合法域名里
- 把小程序的 `baseUrl` 和小程序后端的 `UPLOAD_BASE_URL` 都改成这个域名。域名是公开信息，上线时可以直接写进 `config.js` 的默认值
- 修改管理后台的初始密码
