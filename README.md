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

## 怎么用

1. **安装。** 在 [Releases](https://github.com/N0MoreToSay/FitLog/releases) 的 **Assets** 下载 `FitLog-*.apk`，在 Android 手机上打开安装。`Source code` 是源码，不是安装包。
2. **开始训练。** 在「训练」页点「开始 → 添加动作」。可以从动作库挑选，也可以从「动作组」或「最近训练」选用常练的动作。
3. **练一组，记一组。** 比如卧推做了 `60 kg × 8`，填好重量和次数后勾选完成。开启「自动开始休息」后，勾选就会开始倒计时；也可以手动计时。跑步、骑车等有氧动作按时长和距离记录。
4. **结束并保存。** 点底部训练条里的「结束训练」并确认。漏记了一次？到「记录」页选中日期，点「添加记录」补记，也能修改已有动作和组数。
5. **回看变化。** 在「分析」页选择指标、部位和日期范围；想看体重曲线或整理形体照片，打开「体型」页。

## FitLog 有什么特点

| 功能       | 能做什么                                                                                                                                              |
| -------- | ------------------------------------------------------------------------------------------------------------------------------------------------- |
| 动作组与最近训练      | 把常练的一套存成「推日」或「腿日」，开练时直接选，不用每次重新找动作。或者通过「最近训练」直接沿用某一天的训练安排。                                                                                             |
| 组标记 | 训练过程中可以长按组号把一组标为热身组，保留记录但不计入正式训练数据；也可以进行递减组、超级组与自定义组的标记。                                                                          |
| 休息提醒 | 可以在状态栏以及息屏界面看到当前组和下一组，以及进行组间休息等操作，需打开相应通知权限；想在息屏时收到休息提醒，需要允许通知并避免系统限制后台活动。                                                                          |
| 训练分析     | 按动作查看最大重量、估算 1RM（单次最大重量）和训练容量。
                 |
| 体重与形体照片  | 记录体重并沿曲线查看每天的数值，也可以从手机导入形体照片，留作日后对照。                                                                                                              |
| 自定义动作库   | 可以添加自己的动作，也能在「设置 → 动作库 → 导入动作库」用 CSV、TSV 或 JSON 换成自己的列表。切换或恢复内置动作库不会删除训练历史。见 [CSV 示例](examples/exercises.csv) 和[支持的字段与 JSON 示例](docs/FORMATS.md)。 |
| 外观设置     | 支持切换主题和自定义强调色。                                                                                                                                    |

## 离线使用与备份

不用注册，也不用联网。训练记录、体重和照片都保存在手机上，不会自动同步。换手机或卸载前，在「设置 → 导出备份」生成 ZIP，把文件另存到应用之外；在新手机上用「设置 → 导入备份」恢复。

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
