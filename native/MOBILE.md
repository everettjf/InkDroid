# InkDroid Reader 0.3.0-rc1 · 手机首次初始化

适用于能安装 armeabi-v7a 应用、使用 4 KiB 内存页的 Android 10 及以上设备。以 Pixel 6 为验证目标。仅支持 64 位应用的设备无法安装。无需电脑、Root 或 QEMU。

1. 安装 `InkDroid-0.3.0-rc1.apk`。它使用独立包名 `dev.inkdroid.mobile`，与旧版个人包的书库、进度相互独立。系统若提示 32 位应用兼容性，确认后继续。
2. 首次打开即联网，建议先连 Wi-Fi，预留 2.2 GiB，保持初始化界面打开。下载约 393 MiB，可能产生流量费用。中断后重新打开会尝试续传。
3. 应用校验完整固件、解出并核对文件、创建离线书库。成功后清理固件和临时镜像。失败时可点 Retry，或点 Choose file 选择从[亚马逊下载的原始 .bin](https://s3.amazonaws.com/firmwaredownloads/update_kindle_all_new_paperwhite_12th_5.20.1.bin)。仅接受 Paperwhite 第 12 代 5.20.1。
4. 在 Library 里打开 InkDroid Field Notes。遇到登录提示点 Cancel。用 Import MOBI 导入可信、无 DRM 的 MOBI6/7 或包含同格式的 .azw，单本不超过 128 MiB。点左右边缘翻页。Close book 关书后可从书库续读。卸载或清除应用数据会丢失本地书库和进度。

## 来源和许可

固件优先从 Amazon CloudFront 下载，失败时尝试 Amazon S3。固定 SHA-256 为 `2720e427a5d2ea55fb534f85bf2b3a27cec6ee8da6895e81acdd1d00ef1d313c`。初始化完成后可离线启动，应用保留网络权限。请在有权使用软件的前提下使用。InkDroid 与 Amazon 无隶属关系。项目 GPL 许可不覆盖亚马逊软件。

APK 包含项目代码、示例和 Debian 的显示组件。各组件版权声明在 assets/NOTICE-* 中。Debian 二进制包版本和哈希见 [display-deps.sha256](display-deps.sha256)，对应源码可按版本从 [Debian Sources](https://sources.debian.org/) 查阅。发布方需遵守各组件的源码提供要求。

## 维护者构建与测试

使用 [本机构建环境](README.md) 与受信任的 5.20.1 rootfs.img。生成提取清单需要该镜像。终端用户无需提供镜像。保管好签名密钥，升级时继续使用同一密钥。

```sh
bash native/mobile.sh /path/to/rootfs.img
shasum -a 256 -c build/InkDroid-0.3.0-rc1.apk.sha256
bash scripts/test.sh
"/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/java" -Xmx64m -cp build/test \
    dev.inkdroid.nativehost.FirmwareTest build/InkDroid-0.3.0-rc1.apk build
```

最后一条会测试错误文件拒绝、真实下载中断与续传、使用签名包内清单解包。末尾可追加本地 .bin 路径跳过下载。测试数据保留在 build/pw6-* 供比对，不能发布。发布前用全新应用数据实测下载、开书、翻页、关闭、强制停止和再次打开。不要发布个人版 InkDroidReader.apk、开发版、签名材料、提取目录或固件。

执行 `python3 native/sources.py` 可生成 `build/InkDroid-display-source.zip`。它包含 Debian 源码包与补丁，需与 Android 安装包、此版本的项目源码、校验值一起提供。构建时不应禁用 Python 断言。原厂程序在本机子进程中运行，利用 seccomp 限制其 socket 创建为 Unix 域，安装器保留联网能力。
