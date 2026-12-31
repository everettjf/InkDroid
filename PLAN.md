# InkDroid 早期全系统实验计划（历史记录）

> 本文保留项目最初的实验设计。全系统实验已结束，相关代码已移除。当前版本使用 ARM32 原生执行和 ARM64 用户态动态翻译。构建与测试请参阅 [README](README.md) 和 [AGENTS.md](AGENTS.md)。

**建议先做两周验证。** 目标是在一台未 Root 的 arm64 Android 真机上，用普通 APK 本地运行 Kindle 原厂界面和阅读器。先移植上游的 QEMU 全系统模拟，保留上游为启动所做的客体适配。首版允许用 Mac 准备实例，手机导入后必须能断开电脑、离线独立运行。手机直接导入原始固件作为后续里程碑。

## 0.1.0-dev 验证记录

- 已在 Mac、Android 15 ARM64 模拟器和 Android 17 Pixel 6 上看到 PW6 5.20.1 的原厂 Home，能进书库打开自制 PDF。使用 --no-opkg，虚拟机未连接网卡。应用不申请网络权限。首次启动在 Pixel 6 上约 10 分半钟，超过原定目标。
- Pixel 6 支持 arm64-v8a 和 armeabi-v7a。抽检 app_ereader、pdfreader、kfxreader、WebReaderViewer、Xorg、appmgrd 和 lipc-daemon，均是 32 位 ARM ELF。不能直接套用 NixBox 的 ARM64 加载器。
- 首版采用静态 ARM64 QEMU 子进程，借助私有 Unix socket 上的 RFB 显示和触摸，另用 QMP 保存整机快照。通过 SDK 工具直接打包调试版。Android 15 模拟器从文件选择器导入后可阅读，保存第 5 页后重启应用恢复到同一页，可以翻到第 6 页。
- Pixel 6 冷启动测试从第 1 页翻到第 21 页，快速连点有漏翻。新版在 Pixel 6 上验证了加载由 Mac 生成的同机型快照、手机本地保存第 2 页、重启应用后恢复同一页并翻至第 3 页。一次保存约 8 秒，恢复到显示连接约 4 秒。测试时 USB 保持连接，客体及 APK 均不使用网络。
- 尚未完成 100 次连续翻页、长时间耗电和多机型验证。下文保留原始预算和方案，实际构建见 [README](README.md)。

## 初始条件与待证假设

- [上游快速入门](https://github.com/katadelos/eink-emulator#quick-start)给出了 PW6、production、5.20.1 的启动示例。首次启动包含额外软件包安装和虚拟网络配置。需要分别验证首次准备和断网冷启动。进入 Home 只能证明桌面可用。
- [机型配置](https://github.com/katadelos/eink-emulator/blob/main/models.json)中 PW6 使用 aarch64 系统目标、mt8113-bellatrix4、sangria、2G 客体内存和 tb-size=2048。缓存配置不能直接与客体内存相加推算实际驻留量。保留桌面默认值作对照，手机先试 128 和 256 MiB 缓存，测整个应用的 PSS、启动时间和翻页延迟。
- [Android 对 API 29 及以上目标应用的限制](https://developer.android.com/about/versions/10/behavior-changes-10#execute-permission)禁止直接 execve 应用可写主目录中的文件。QEMU 随 APK 放在原生库目录，固件按数据处理。独立验证 TCG 能在普通应用进程内执行。系统模拟目标是 aarch64 也不能证明阅读器 ELF 是 64 位。
- 本机为 Apple Silicon，已找到 Python 3.14、Clang、Ninja、pkg-config、GLib、Pixman、mke2fs、adb 和 NDK r28/r29。PATH 未找到 kindletool。仓库为空，同级目录未找到 iDroid，排期不依赖其代码。尚未构建、启动或实测真机。

## 对照 tiann/iDroid 的架构取舍

参考 [iDroid 分层说明](https://github.com/tiann/iDroid/blob/main/docs/layers.md)和[宿主接口](https://github.com/tiann/iDroid/blob/main/docs/architecture.md#host-links-panel--audio)。采用其宿主与客体分离的思路。首版让上游 QEMU 和客体 Linux 承担虚拟硬件、进程、文件系统及 IPC，无需移植 ikernel、Mach、dyld 或 GPU 翻译。

| iDroid 参考点 | InkDroid 首版做法 | 验证方式 |
| --- | --- | --- |
| [build-apk.sh](https://github.com/tiann/iDroid/blob/main/scripts/build-apk.sh) 和 [Gradle 工程](https://github.com/tiann/iDroid/blob/main/app/build.gradle.kts) | 脚本交叉编译并准备 arm64 产物，Gradle 打包。先把 QEMU 可执行程序按原生库命名并随安装提取，保留上游 main 和退出逻辑 | 先用小程序验证安装目录、执行、日志和退出码。若打包方式受限，改用独立 :vm 服务进程通过 JNI 调用随包库 |
| Kernel.java、PanelView、DisplayLink、PanelLink | Android 服务管理子进程和日志，Activity 只连接显示与输入。QEMU 侧实现最小显示适配器，应用私有目录 Unix socket 校验同 UID，不开放 TCP | 销毁并重建 Activity 后收到完整首帧，虚拟机 PID 和页码不变 |
| [panel.py](https://github.com/tiann/iDroid/blob/main/tools/panel.py) 与 [显示中继](https://github.com/tiann/iDroid/blob/main/tools/display-relay.c) | 先写桌面测试客户端和模拟帧源。协议只包含版本、尺寸、行跨度、像素格式、帧序号和触摸事件。首版由 QEMU 直接接受重连，暂不加中继 | Mac 和手机使用同一张四角标记测试图，核对坐标回传。慢客户端只保留最新完整帧，不阻塞模拟线程 |
| 固件准备和设备身份 | 将只读启动材料与可写磁盘分开，以清单描述实例。屏幕尺寸取自首帧 | 更新前备份磁盘，导入失败可重新打开旧实例 |

原材料提到的无 Gradle 流程与当前上游脚本不符。先独立实现最小接口，避免绑定 iOS 协议。若后续复制代码，先固定提交并逐文件核对 SPDX、[许可证](https://github.com/tiann/iDroid/blob/main/LICENSE)和第三方声明。当前构建脚本标注 GPL-3.0-or-later。

## NixBox 对原生路线的启发

[NixBox](https://github.com/ecooxai/nixbox) 在 Android 上运行 Arch Linux ARM64 用户空间，适合参考 Linux 进程和服务管理。其 [core 构建目标](https://github.com/ecooxai/nixbox/blob/HEAD/core/build.sh) 是静态 ARM64 程序，显示依赖 X11。它没有提供 Kindle 客体内核和电子纸设备。当前未确认仓库整体代码的复用许可，先参考设计。

- 将 ABI 调查提前到第 4 天，和实例清单一起完成。记录 init、Home、阅读器及其动态链接器的 ELF Class、Machine、解释器路径，记录显示服务和必要设备依赖。若关键链包含 ARM32，停止评估直接套用该 ARM64 方案。若均为 ARM64，保留后续原生小实验，仍需验证设备接口。
- 参考 [应用构建脚本](https://github.com/ecooxai/nixbox/blob/HEAD/app/build.sh) 分离 APK 和系统数据。保留本项目 NDK 与 Gradle 工具链，避免依赖从特定手机复制的系统库。
- 参考 [更新中断测试](https://github.com/ecooxai/nixbox/blob/HEAD/tests/swap.sh)，分别在解包、校验、切换实例时中断导入，再启动验证至少一个完整实例可用，旧书籍和进度仍能从旧实例恢复。跨固件迁移单独验证。

## 前十个工作日

以下为一名熟悉 NDK 和 QEMU 的开发者的时间预算。每项到期记录通过、失败或未验证及相应证据。

| 时间 | 工作 | 通过条件 |
| --- | --- | --- |
| 第 1 天 | 核对 KindleTool、e2fsprogs 全套命令和固件可用性。记录上游及 QEMU 子模块提交、固件 SHA-256、工具版本、目标手机型号和系统版本 | 能重复创建同一配置，有一台可供测试的未 Root 真机 |
| 第 2–3 天 | Mac 首启，记录网络依赖。关机后导入自制多页 PDF，断网重启，测试 Home、设置、书库和阅读器 | 连翻 20 页，返回书库后正常关机，断网冷启动仍能打开书并恢复进度。保存串口日志、截图和操作步骤 |
| 第 4 天 | 从 dry-run 和实例目录列出启动文件、磁盘、参数和外部依赖。复制到新路径，断开原目录后用同一 QEMU 直接启动 | 不依赖 Python 启动器或原工作目录，能重现离线阅读。记录磁盘逻辑大小及实际占用 |
| 第 5–8 天 | 用 NDK 交叉编译上游 aarch64-softmmu 和必要依赖，关闭桌面 UI。优先由应用启动随包安装的 QEMU 子进程，先运行自制串口测试程序，再加载 PW6 | 普通 APK 内能执行 TCG，列出目标板并输出可重复的串口标记。记录构建补丁与失败位置 |
| 第 9–10 天 | 手机导入同一实例，无窗口启动，比较串口阶段和客体显示截图，采集内存与退出原因 | 至少两次冷启动进入客体 Linux，争取看到 Home。记录两种缓存配置的结果，决定是否进入交互开发 |

桌面基线命令在独立的上游检出目录执行。首次 create 可能下载固件并编译 QEMU。已有本地包按[固件指南](https://github.com/katadelos/eink-emulator/blob/main/docs/firmware.md)导入。

```sh
git rev-parse HEAD
./eink create pw6 --model kindle-paperwhite-6 --profile production --firmware 5.20.1
git submodule status qemu
./eink run pw6 --dry-run
./eink run pw6
```

按[上游 CLI 说明](https://github.com/katadelos/eink-emulator/blob/main/docs/advanced-cli.md)，持久化测试不能加 -snapshot。日志留在本地，提交前去掉个人路径、设备标识和密钥。固件、书籍、实例和私钥均不入库。

## 两周后的决策

1. **桌面离线阅读和手机 Linux 启动都通过**，继续移植。若手机只到 Linux，先定位与桌面首次分歧的启动阶段，看到 Home 后再做完整 UI。
2. **桌面只能到 Home**，先区分首次安装、文档导入、索引及阅读器问题。用第二份已知兼容的无 DRM 文档复测。仍无法离线阅读就暂停该固件路线。
3. **手机能运行 TCG 但内存压力大**，先缩小缓存并复测。若仍被系统回收，另试上游配置为 512M 的 PW5，重新验证固件、板型和阅读流程。不可直接套用 PW6 镜像。
4. **普通 APK 无法执行测试程序**，区分工具链、库加载、TCG 和系统限制。限时再投入五个工作日，仍未打通则暂停手机移植。桌面串流仅用于诊断，不计入交付。

## 首版交付顺序

通过上述验证后，再预留 4–8 周工程预算，按真机结果修订。

- **实例导入和启动**。桌面工具生成版本化清单，包含机型、固件版本、QEMU 提交、相对路径、长度和摘要。手机检查可用空间、路径和摘要，临时导入成功后再切换。启动参数由应用按机型生成。每个实例只允许一个写入进程，默认禁用端口转发和外网。
- **显示与触摸**。从 QEMU 显示回调经私有 Unix socket 送帧到 Android Surface，先整帧再局部刷新。通过 QEMU 输入接口传递按下、移动、抬起，验证四角、留白、滑动和长按。Surface 重建时保留虚拟机。
- **书籍和进度**。先沿用桌面已验证的导入方式，手机通过系统文件选择器选书。若需宿主写磁盘，仅在虚拟机关机后操作。优先实现正常关机和磁盘持久化，后台暂停不承诺内存快照。测试强杀后重启和导入中断。
- **真机验收**。断开电脑、开启飞行模式，连续冷启动 3 次，打开本地书，连续翻页 100 次，前后台切换 10 次，正常退出再打开恢复进度。记录从启动到 Home 可交互的时间、触摸到页面稳定的 P50/P95、峰值 PSS、30 分钟阅读耗电与温升。暂定冷启动 90 秒内、翻页 P95 低于 1 秒为体验目标，首轮实测后校准。

公开分发前逐项核对 QEMU 修改、上游脚本、客体组件和固件的许可与分发条件。首版不附带固件或预制实例，不接入账号、商店、云同步或 DRM 内容。

## 何时考虑原生执行

只有在全系统版测得性能或功耗不达标，且定位到 CPU 翻译是主要原因后，再单独立项。先查 Home、阅读器、动态链接器及依赖库的 ELF 架构，再验证一个最小程序的加载、进程通信和显示。QEMU 用户态翻译仍需处理设备接口和系统服务。首版只保留启动、停止、显示、输入和日志边界，不预建三套后端。
