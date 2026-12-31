# InkDroid 0.1.2 · 手机首次初始化

适用于使用 4 KiB 内存页的 ARM Android 10 及以上设备。通用 APK 在 Pixel 6 上原生运行 ARM32 程序，在 Pixel 10 Pro 上自动使用 ARM64 动态翻译。无需电脑、Root 或 QEMU。

首次设置页或底部工具栏点 **设置 → 语言** 可切换语言。默认跟随系统，中文系统显示简体中文，其他系统显示英文。切换后会重启阅读器，重新打开书籍即可续读。系统文件选择器沿用手机的语言。已有移动版请直接覆盖安装，避免卸载后丢失书库。

1. 安装 `InkDroid-0.1.2.apk`。它使用独立包名 `dev.inkdroid.mobile`，与旧版个人包的书库、进度相互独立。系统若提示 32 位应用兼容性，确认后继续。
2. 预留 2.2 GiB 空间，首次打开选择固件来源。选 **Choose a local .bin file** 可离线导入[亚马逊原始固件](https://s3.amazonaws.com/firmwaredownloads/update_kindle_all_new_paperwhite_12th_5.20.1.bin)，仅接受 Paperwhite 第 12 代 5.20.1。选 **Download from Amazon** 下载约 393 MiB，建议使用 Wi-Fi。中断后点 **Resume download** 继续下载。
3. 保持初始化界面打开。两种方式都会校验完整固件、解包并创建离线书库。取消选取或校验失败会返回选择页，不会自动联网。成功后清理临时文件，保留你选取的原文件。下次启动直接进入桌面。
4. 在图书馆（Library） 里打开 InkDroid Field Notes。遇到登录提示点取消（Cancel）。用导入 MOBI（Import MOBI） 导入可信、无 DRM 的 MOBI6/7 或包含同格式的 .azw，单本不超过 128 MiB。点左右边缘翻页。点击关闭图书（Close book）后可从书库续读。卸载或清除应用数据会丢失本地书库和进度。

## 检查应用更新

从 0.1.0 或 0.1.1 升级时直接覆盖安装 0.1.2。应用名称已改为 InkDroid，包名和签名保持不变。也可以在 **设置 → 检查更新** 中查询 GitHub 正式版。阅读器启动后会在后台检查，成功后 24 小时内不会自动重复检查。可在设置中关闭每天检查更新。

选择“下载更新”后，在浏览器下载 APK，再按 Android 提示确认安装。选择“明天提醒”或“跳过此版”后仍可手动检查。更新只针对 InkDroid，不更换 Kindle 固件。

## 来源和许可

固件优先从 Amazon CloudFront 下载，失败时尝试 Amazon S3。固定 SHA-256 为 `2720e427a5d2ea55fb534f85bf2b3a27cec6ee8da6895e81acdd1d00ef1d313c`。初始化完成后可离线启动，应用保留网络权限。请在有权使用软件的前提下使用。InkDroid 与 Amazon 无隶属关系。项目 GPL 许可不覆盖亚马逊软件。

APK 包含项目代码、示例、a32rt 翻译器和 Debian 的显示组件。各组件版权声明在 assets/NOTICE-* 中。Debian 二进制包版本和哈希见 [display-deps.sha256](display-deps.sha256)，对应源码可按版本从 [Debian Sources](https://sources.debian.org/) 查阅。发布方需遵守各组件的源码提供要求。

## 维护者构建与测试

安装 Zig（测试版本 0.17.0），使用 [本机构建环境](README.md) 与受信任的 5.20.1 rootfs.img。生成提取清单需要该镜像。终端用户无需提供镜像。保管好签名密钥，升级时继续使用同一密钥。

```sh
bash native/mobile.sh /path/to/rootfs.img
shasum -a 256 -c build/InkDroid-0.1.2.apk.sha256
bash scripts/test.sh
"/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/java" -Xmx64m -cp build/test \
    dev.inkdroid.nativehost.FirmwareTest build/InkDroid-0.1.2.apk build
```

最后一条会测试错误文件拒绝、真实下载中断与续传、使用签名包内清单解包。末尾可追加本地 .bin 路径跳过下载。测试数据保留在 build/pw6-* 供比对，不能发布。发布前用全新应用数据实测下载、开书、翻页、关闭、强制停止和再次打开。不要发布个人版 InkDroidReader.apk、开发版、签名材料、提取目录或固件。

执行 `python3 native/sources.py` 可生成 `build/InkDroid-display-source.zip`。它包含 Debian 源码包与补丁，需与 Android 安装包、此版本的项目源码、校验值一起提供。构建时不应禁用 Python 断言。原厂程序在本机子进程中运行，利用 seccomp 限制其 socket 创建为 Unix 域，安装器保留联网能力。
