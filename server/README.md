# FBox 账号与同步服务

## 启动

需要 Go 1.21 或更新版本，以及支持 CGO 的 C 编译器。SQLite 驱动随程序编译。

```sh
cd server
go test -race ./...
CGO_ENABLED=1 go build -o fbox-sync .
FBOX_DB=./data/fbox.db ./fbox-sync
```

默认在 `127.0.0.1:8080` 监听，健康检查为 `GET /healthz`。生产环境将 HTTPS 域名反向代理至该地址，或使用 `FBOX_TLS_CERT` 和 `FBOX_TLS_KEY` 指定证书与私钥，配合 `FBOX_ADDR` 设置监听地址。代理需允许至少 8 MiB 的请求体。账号、会话和同步数据保存在 `FBOX_DB` 指定的 SQLite 文件中。服务器运行时可执行 `sqlite3 data/fbox.db '.backup /path/to/backup.db'` 备份。

在 Android 的 **设置 → 账号与同步** 输入 HTTPS 服务地址，注册或用已有账号登录。各设备使用相同地址和用户名。调试包还支持本机回环地址与 Android 模拟器的 `10.0.2.2`，便于联调。

当前 Android 构建的默认服务是 `https://139.196.175.138/fbox-sync`，可通过 Gradle 的 `fboxSyncUrl` 属性覆盖。生产部署使用 [systemd 和 Nginx 配置](deploy/)。Go 服务在 `127.0.0.1:17870` 监听，数据库目录由 systemd 管理，Nginx 将 `/fbox-sync/` 转发给 Go 服务。启用 `FBOX_TRUST_LOOPBACK_PROXY=true` 时，代理必须覆盖 `X-Real-IP`，以便登录限流按实际客户端地址计数。

公网 IP 的 Let's Encrypt 证书使用 `shortlived` 配置。现有 HTTP 站点包含 `fbox-sync-acme.conf`，用于证书验证。证书续期由 `fbox-sync-renew.timer` 每天检查两次，更新后自动重载 Nginx。可通过 `systemctl list-timers fbox-sync-renew.timer` 查看续期计划，通过 `journalctl -u fbox-sync -u fbox-sync-renew` 查看服务日志。

## 同步规则

- 同步观看历史、所选集数、续播位置、搜索词、收藏，以及网络订阅地址、线路和历史、首页、搜索、播放器、弹幕、字幕与部分直播设置。
- 访客与不同账号使用独立的本地历史、收藏和设置。首次在一台设备登录时，可把符合条件的访客数据合并到账号。云端已有的同一项及其删除记录优先。
- 设备文件、下载、字幕文件、第三方授权凭据和缓存留在本机。已有的续播位置使用原缓存键迁移。
- 自动同步在打开应用、应用前台运行期间和本地变更后触发，也可点 **立即同步**。离线修改保留在本机，恢复连接后继续处理。两台设备改动不同记录时会合并，改动同一项时先被服务端接受的版本优先。清空会删除本机已知的记录，其他设备新增的独立记录仍可合并进来。
- 会话有效期为 90 天。修改密码后保留当前设备的登录状态，并撤销其他设备的会话。离线退出会立即切回访客，待恢复连接后撤销旧会话。

## 接口

写入接口使用 JSON。登录返回 `id`、`username` 和 `token`。带登录状态的请求使用 `Authorization: Bearer <token>`。

| 方法和路径 | 请求字段 |
| --- | --- |
| `GET /healthz` | 无 |
| `POST /v1/auth/register` | `username`, `password` |
| `POST /v1/auth/login` | `username`, `password` |
| `POST /v1/auth/logout` | 无 |
| `POST /v1/account/password` | `password`, `new_password` |
| `POST /v1/sync` | `cursor`, `changes` |

同步请求中的每项修改包含 `key`、`base` 和 `value`。`base` 为客户端看到的记录版本，新记录填 `0`。`value` 为 JSON 字符串，删除填 `null`。返回 `cursor`、`more` 和 `entries`，其中记录有 `key`、`revision` 和 `value`。新客户端从游标 `0` 开始。游标落后时先拉取云端变更，再提交独立的本地修改。客户端保存同步进度和待应用的服务端页面，支持网络中断和应用重启后的重试。单条记录上限 64 KiB。

## Android 双设备联调

在仓库根目录构建，并在两台空白测试设备上安装调试包和专项测试包。测试使用专用账号。

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest -PfboxSyncTestsOnly
adb -s <设备> install -r app/build/outputs/apk/debug/app-debug.apk
adb -s <设备> install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s <设备> reverse tcp:8080 tcp:8080
```

使用同一测试用户名，依序运行以下方法。

| 设备 | 方法 | 连接 |
| --- | --- | --- |
| A | `producerImportsGuestAndUploads` | 已连接 |
| B | `secondDeviceDownloadsThenDeletes` | 已连接 |
| A | `producerDownloadsDeletesAndKeepsOfflineEdit` | 先用 `adb reverse --remove tcp:8080` 断开 |
| A | `producerRecoversAndSwitchesToGuest` | 重新建立 reverse |
| B | `secondDeviceReceivesOfflineEditAndPasswordRevocation` | 已连接 |
| A | `producerReauthenticatesAfterPasswordChange` | 已连接 |

```sh
adb -s <设备> shell am instrument -w \
  -e fboxSyncServer http://127.0.0.1:8080 -e fboxSyncUser <测试用户名> \
  -e class 'com.fbox.mobile.sync.AccountSyncBehaviorTest#<方法>' \
  com.fbox.fbox.test/androidx.test.runner.AndroidJUnitRunner
```
