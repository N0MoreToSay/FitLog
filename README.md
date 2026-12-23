<p align="center">
  <img src="project/res/mipmap-xxxhdpi/ic_launcher.png" width="88" height="88" alt="FitLog 应用图标">
</p>
<h1 align="center">FitLog</h1>
<p align="center"><strong>今天每一组，下次训练都有数。</strong></p>
<p align="center">Android 离线训练日志 · 无需注册 · 数据留在手机上</p>
<p align="center"><a href="https://github.com/N0MoreToSay/FitLog/releases"><strong>查看 APK 发布页</strong></a> · Android 10 及以上</p>

上次卧推是 60 kg 做了 8 次，还是 10 次？用 FitLog 逐组记下重量和次数，下次练同一个动作时翻出记录，再决定要不要加重。

## 界面预览

<p align="center">
  <img src="docs/screenshots/home.webp" width="29%" alt="FitLog 首页：点击开始即可记录训练">
  <img src="docs/screenshots/workout.webp" width="29%" alt="训练中：逐组记录杠铃深蹲，底部显示组间休息倒计时">
  <img src="docs/screenshots/history.webp" width="29%" alt="训练记录：按日历查看训练日期和每组重量、次数">
</p>
<p align="center">
  <img src="docs/screenshots/progress.webp" width="29%" alt="动作进步：查看最大重量的变化曲线">
  <img src="docs/screenshots/weight.webp" width="29%" alt="体重记录：查看体重曲线和近期变化">
</p>

## 一次训练怎么记

1. **开练前**，选好今天的动作。常练的一套可以存成「推日」或「腿日」，下次直接选用。
2. **组间**，记下 `60 kg × 8`，勾选完成。开启自动休息后，勾完一组就开始倒计时，到点提醒你。
3. **练完后**，回看训练历史，按动作比较最大重量或训练容量。体重曲线和形体照片也可以记在同一个 App 里。

## 记录留在手机上

训练记录、体重和照片都保存在本机。换手机或卸载前，在「设置 → 导出备份」生成 ZIP，把它存到应用之外；在新手机上用「设置 → 导入备份」恢复。

## 安装

发布后，可在 [Releases](https://github.com/N0MoreToSay/FitLog/releases) 的 **Assets** 中下载 `FitLog-*.apk`，在 Android 手机上打开安装。`Source code` 压缩包是源码，不能直接安装。

<details>
<summary>导入自己的动作库</summary>

内置动作库打开就能用。想换成自己的列表，在「设置 → 动作库 → 导入动作库」选择 CSV、TSV 或 JSON 文件，核对动作数量后确认。更换的是选动作时看到的列表，不会删除历史训练或已保存的动作组；也可以在同一页面恢复内置动作库。

[CSV 示例](examples/exercises.csv) · [支持的字段与 JSON 示例](docs/FORMATS.md)

</details>

<details>
<summary>从源码构建与测试</summary>

需要 Python 3、JDK 17、Android SDK Platform 34 和 Build Tools 34.0.0，不需要 Gradle。将 `ANDROID_HOME` 指向 SDK，并设置 `JAVA_HOME` 或将 JDK 的 `bin` 加到 `PATH`。

```sh
python3 build.py
python3 -m unittest discover -s tests -v
```

构建产物是 `build/FitLog-unsigned.apk`，安装前需要签名。要运行 JVM 回归用例，将 `FITLOG_ANDROID_JSON_JAR` 指向 `com.vaadin.external.google:android-json:0.0.20131108.vaadin1` 的本地 JAR；未设置时，这些用例会跳过。

</details>

## 许可证

除应用图标和提示音外，本仓库内容采用 [MIT 许可证](LICENSE)，包括内置动作库。应用图标资源（`project/res/mipmap-*/ic_launcher*` 和 `project/res/drawable/icon_bg.xml`）及提示音（`project/res/raw/*.wav`）不适用 MIT 许可证。
