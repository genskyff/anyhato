# AnyHato

**AnyHato** 将 Android 15 及以上手机收到的新短信转发到你的 Telegram 会话。支持多张 SIM 卡、eSIM 和多个转发目标。

## 开始使用

1. 在 Telegram 向 [@BotFather](https://t.me/BotFather) 发送 `/newbot`，创建 Bot 并保存 Token。打开 Bot，发送一条测试消息。
2. 在应用中添加转发目标，依次填写名称、Bot Token 和 Chat ID。获取 Chat ID 的步骤见编辑页右上角的「说明」。复制的 API 链接可能含 Token，请勿分享。
3. 允许「接收短信」，核对目标并开启转发。用一条不含敏感信息的短信测试，在首页查看结果。

**未创建规则或规则全部关闭时，所有新短信都会发往已开启的全部目标。** 可按接收卡、发件人、运营商和正文筛选。多条规则命中同一目标只发一次。未授权识别接收卡时，指定 SIM 的规则暂停，卡槽规则仅在系统提供卡槽信息时匹配。

应用检测到没有可用路径时会关闭总开关，恢复后需手动开启。应用未运行期间撤销又恢复的权限可能无法检测到。若关闭状态保存失败，当前进程仍会停止转发，下次读写设置时重试。

「设置 → 消息模板」按来源和渠道类型分组。每个目标可单独选择模板，同类目标可共用。点变量插入光标处，可预览普通短信和双卡互发。Telegram 支持 `*加粗*` 和 `||隐藏||`，内置模板默认遮住短信正文。

重启手机后请先解锁一次。锁屏后收不到转发时，查看「设置 → 后台运行」。RCS 和网络服务信息可能不会触发短信广播。

## 隐私与权限

- 转发短信只需接收短信权限。识别接收卡、读取本机号码、搜索系统收件箱和显示通知均可选。转发状态通知默认选「仅通知栏」。
- 短信可能含验证码。消息通过 HTTPS 发给 Telegram Bot，不提供端到端加密。剧透遮罩只影响显示。
- 新安装时，发件人和接收卡号码默认脱敏，7 位及以下的短号码完整显示。两项可分别选「无」「脱敏」或「完整」，只影响转发模板，不改写正文。
- 配置和日志保存在应用私有目录，排除云备份和换机迁移。Token 未额外加密。
- 日志保留原始发件人，开启「记录接收卡号码」后还会保存完整的接收卡号码。正文不落盘，仅主动搜索时查询系统收件箱。

## 构建

准备 JBR 25、Android SDK Platform 37.1 和 Build Tools 36.0.0，在仓库根目录运行以下命令。

```shell
mise run check
mise x -- adb install -r app/build/outputs/apk/debug/app-debug.apk
```

设备测试请在独立模拟器上运行 `mise run test-device`。

升级依赖后运行 `mise run deps-lock`，核对 `*.lockfile` 和 `gradle/verification-metadata.xml` 的变化。升级 AGP 时要同时核对 Windows 和 Linux 版 AAPT2。

`:app` 是唯一的应用入口。`build-logic/` 的 `anyhato.android` 插件统一 Android 构建配置。库模块集中在 `modules/` 下，`:core` 负责规则路由、模板渲染和投递。`:source-sms` 提供短信来源，`:channel-telegram` 提供 Telegram Bot 渠道。两者只依赖 `:core`。

扩展时在 `modules/` 下新建 Android Library，应用 `anyhato.android` 插件并实现 `Source` 或 `Channel`。在 `settings.gradle.kts` 和 `app/build.gradle.kts` 接入模块，再把实例加入 `Registry.kt` 的 `installed`。模块自行声明 Android 组件与权限，来源通过 `EventHost` 提交事件。`SourceListener` 支持进程存活期间的动态监听。模块 ID 和序列化名称须保持稳定。

`:source-fake` 和 `:channel-fake` 只供 `ModuleIntegrationTest` 验证，不随应用发布。

[AGPL-3.0](LICENSE) · [Google Sans Flex 字体许可](modules/core/src/main/assets/OFL.txt)
