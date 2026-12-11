<p align="center">
  <img src="docs/icon.png" width="112" alt="Any Audio Video Remuxer 应用图标">
</p>

<h1 align="center">Any Audio Video Remuxer</h1>

<p align="center">
  <b>无损地重新封装、截取、剪切、分割和合并音视频文件——离线运行，不重新编码。</b><br>
  流复制 · 11 种语言 · 批量队列 · 无需联网
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 3.0" src="https://img.shields.io/badge/Version-3.0-success"></a>
  <img alt="No internet permission" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <b>中文</b> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

Any Audio Video Remuxer 可以更换音视频文件的容器或对其进行剪切，全程不解码、不重新编码。每个输出文件都通过 FFmpeg 流复制（`-c copy`）写入，画面和声音与源文件完全一致。写入之前，**无损检查**会显示实际使用的关键帧和数据包位置，并拒绝那些必须修改才能完成的组合。 在手机上，应用名称为 **AV Remuxer**。

**下载：** APK 位于 [Releases 页面](../../releases/latest)。需要 Android 8.0 或更高版本。

## 截图

<table>
<tr>
<td><img src="docs/screenshots/zh/main.png" width="200" alt="编辑界面"></td>
<td><img src="docs/screenshots/zh/queue.png" width="200" alt="带进度的队列"></td>
<td><img src="docs/screenshots/zh/settings.png" width="200" alt="设置"></td>
</tr>
</table>

## 应用功能

| 操作 | 效果 |
|---|---|
| Remux | 将所选的流复制到另一种容器（MKV、MP4、MOV、WebM、TS、M2TS、OGG 等） |
| Trim | 保留一段范围 |
| Cut | 删除一段或多段范围，并将其余部分合并 |
| Split | 在指定时间点分割 |
| Interval | 分割为等长的片段 |
| Join | 合并流参数完全相同的文件 |

压缩视频在不重新编码的情况下无法在任意帧处剪切。因此剪切点会移到下一个关键帧，检查会在开始前显示精确的偏差。

## 功能

- 批量处理多个文件或整个文件夹（可选包含子文件夹）
- 队列可在后台继续运行（类型为 `mediaProcessing` 的 Android 前台服务）
- 进度条显示百分比、已用时间和预计剩余时间——针对单个文件和整个队列
- 调试日志保存为 .txt 文件：安装后 24 小时内启用，之后在每次启动后的一分钟内启用；可立即开启，也可设置为若干分钟直至永久；可查看、复制、分享和导出
- 11 种界面语言：英语、德语、普通话（中文）、印地语、西班牙语、法语、阿拉伯语、孟加拉语、葡萄牙语、俄语和乌尔都语——首次启动时选择，之后可随时在设置中更改
- 一键重置所有输入，一键退出应用
- 无联网权限、无跟踪、无广告

## 后台时间限制

从 Android 15 开始，24 小时内大约允许六小时的后台媒体处理。达到此限制后，正在处理的文件会被安全停止，未完成的输出会被删除，任务重新在队列中等待。请打开应用并点按 **继续处理**。

## 自行构建

在 Android Studio 中打开项目（JDK 17 或更高版本，Android SDK 35），构建 `githubRelease` 变体，或运行：

```
./gradlew assembleGithubRelease
./gradlew testGithubDebugUnitTest
```

如果没有自己的 `github-signing.properties`，APK 将使用本地调试密钥签名。

## 许可证

Apache License 2.0——参见 [LICENSE](LICENSE)。本应用使用 FFmpegKit（`dev.ffmpegkit-maintained:ffmpeg-kit-full` 8.1.9）及 FFmpeg 8.1 库，二者均采用 LGPL 许可证。
