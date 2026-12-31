# InkDroid Reader 0.2.0 安装与升级

在支持 32 位 ARM 应用和 4 KiB 内存页的 Android 设备上使用。已实测 Pixel 6 和 Android 17。仅支持 64 位应用的手机无法安装。无需 Root，阅读时无需联网。

## 已有自己构建的安装包

1. 将 `InkDroidReader.apk` 复制到手机，用文件管理器打开安装。首次启动若出现 32 位兼容提示，确认后继续。
2. 打开 **InkDroid Reader**。首次启动会准备资源和字体。看到使用说明后点 **Got it**。
3. 点 **Library**。如果 Kindle 提示登录，点 **Cancel**。点 **InkDroid Field Notes** 试读，无需下载图书或导入系统镜像。
4. 点底部 **Import MOBI**，从系统文件选择器选取可信、无加密的 MOBI6/7 电子书。相同格式的 .azw 也可以，单本上限 128 MiB。导入会重新加载书库。暂不支持 EPUB、AZW3、KFX 或 PDF 导入。
5. 点封面打开，左右翻页。点 **Close book** 回到书库。每本书分别保存最近显示的正文位置，向前或向后翻都生效。关书或重启应用后再点同一本书即可续读。封面百分比是启动时更新的估算值。

书库和进度保存在本机。卸载、清除应用数据或换包名不会保留原书库。旧的 InkDroid Native 调试版和 Reader 可以共存，数据彼此独立。没有账号、云同步或跨设备恢复。

## 从源码生成个人安装包

公开源码不含亚马逊固件。以下流程在 Apple Silicon Mac 上执行。准备 Python 3.10 以上及 pip、Git、Xcode 命令行工具、Homebrew 的 e2fsprogs、Android Studio。用 SDK Manager 安装 Android SDK Platform 35、Build Tools 36.0.0、NDK 29.0.14206865。默认读取 `~/Library/Android/sdk`，可通过 `ANDROID_HOME` 修改。

打开终端，进入解压后的源码根目录。已有 PW6 5.20.1 的原厂 rootfs.img 时执行

```sh
bash native/reader.sh /完整路径/rootfs.img
```

也可先安装 [KindleTool](https://github.com/NiLuJe/KindleTool)，确保终端能执行 `kindletool`，再运行以下命令。脚本使用固定版本的 eink 下载工具，校验镜像并在本地构建，无需编译 QEMU。

```sh
bash native/reader.sh --download
```

第一次构建需联网获取依赖。生成后执行 `shasum -a 256 -c build/InkDroidReader.apk.sha256` 校验文件。只把 `build/InkDroidReader.apk` 传到自己的手机。它包含原厂程序和字体，请勿上传到公共仓库。

## 保留进度升级

首次构建会在 `work/reader-signing/` 生成个人签名文件及其密码。请妥善备份整个目录，切勿公开。以后用同一目录签名再覆盖安装，勿先卸载。换源码目录构建时，将 `INK_SIGNING_DIR` 设为以前签名目录的绝对路径。若 Android 报签名冲突，请找回原签名文件。

## 测试范围

Pixel 6 上已验证全新安装、样书试读、中文 MOBI 导入、前后翻页、关书重开、强制停止后重新启动、覆盖安装及多本书分别续读。未验证手机系统重启或其他机型。
