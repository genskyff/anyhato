# SimHato

SimHato 是一款面向个人使用的 Android 短信转发应用，计划支持按 SIM 卡区分短信来源、转发至 Telegram Bot，并记录成功和失败的转发。

当前版本仅包含应用首页和开发环境。它不申请短信或网络权限，不接收、保存或转发短信。

## 本地开发

1. 在 Android Studio 中准备 JBR 25、Android SDK Platform 37.1 和 Build Tools 36.0.0。项目最低支持 Android 15（API 35），目标 API 为 37。
2. 用 Android Studio 打开仓库根目录并同步 Gradle。使用命令行时，先检查 [mise.toml](mise.toml)，若 mise 提示未信任该文件，运行 `mise trust ./mise.toml`。
3. 执行 `mise run check`。在 Android Studio 中选择 API 35 或更高版本的模拟器或真机，运行 `app`。

Windows 默认使用 Android Studio 自带的 JBR 和当前用户的 Android SDK，命令行工具目录为 `cmdline-tools/24.0`。在 Linux 或 macOS 上，启动 mise 前设置好 `JAVA_HOME` 和 `ANDROID_HOME`。Gradle Wrapper 自动下载指定的 Gradle 版本和项目依赖。项目已关闭 mise 工具、JDK 和 Android SDK 的自动安装。

## 常用命令

| 命令 | 用途 |
| --- | --- |
| `mise run fmt` | 通过 Spotless 和 ktfmt 格式化 Kotlin 源码及 Gradle Kotlin 脚本 |
| `mise run lint` | 检查格式并执行 Android Lint |
| `mise run test` | 运行 JVM 单元测试 |
| `mise run build` | 生成 `app/build/outputs/apk/debug/app-debug.apk` |
| `mise run check` | 检查格式、执行 Lint、运行单元测试并构建 Debug APK |
| `mise run test-device` | 在已连接的设备或模拟器上运行 Compose 测试 |

[GitHub Actions](.github/workflows/ci.yaml) 在推送到任意分支或打开、更新、重新打开拉取请求时运行检查。单独推送标签不会触发此工作流。CI 会检查代码，构建 Debug 和未签名 Release APK，并在 API 35 模拟器上执行界面测试。

## 代码入口

- [SimHatoApp](app/src/main/java/dev/rin/simhato/SimHatoApp.kt) 通过 Navigation 3 管理导航栈，目前只有首页。
- [HomeViewModel](app/src/main/java/dev/rin/simhato/viewmodel/HomeViewModel.kt) 通过 StateFlow 提供说明的展开状态。
- [HomeScreen](app/src/main/java/dev/rin/simhato/ui/screens/HomeScreen.kt) 使用 Jetpack Compose、Material 3 和 Lucide 图标。
- [单元测试](app/src/test/java/dev/rin/simhato/viewmodel/HomeViewModelTest.kt) 验证状态变化，[设备测试](app/src/androidTest/java/dev/rin/simhato/SimHatoAppTest.kt) 验证首页启动和 Activity 重建后的界面状态。

## 许可证

[GNU AGPL v3](LICENSE)
