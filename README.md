# ArcHelper

一款面向 **Arcaea** 玩家的 Android 辅助工具，采用 Kotlin 与 Jetpack Compose (Material 3) 构建，支持 ST3 存档导入、Best 50 潜力值（PTT）统计与长图导出、定数完成表以及基于 DeepSeek OCR 的结算截图算分。

## 主要功能

- **B50 报告**
  - 支持通过 Root 读取本机 Arcaea 的 `st3` 存档，或手动选择本地 `st3` 文件导入。
  - 自动匹配曲目定数，计算 Best 50、溢出（B51-60）及全部成绩，展示潜力值均值、最高/最低与跨度。
  - 支持成绩搜索、本地分数记录保存/修正，以及生成并分享高清 B50 报告长图。
- **完成表**
  - 按定数区间展示谱面完成度与 Clear 状态，支持难度筛选、隐藏未游玩谱面及排序。
  - 支持点击查看与编辑单曲成绩详情，以及导出完成表长图。
- **截图算分（OCR）**
  - 支持从相册选择截图，或通过系统「分享」菜单将结算截图直接发送至 ArcHelper。
  - 调用 DeepSeek OCR 识别曲名、难度与分数，计算单曲 PTT 并预估对当前 B50 的影响。
- **定数库与个性化设置**
  - 内置曲目定数数据库，支持在设置中从 [SmartRTE/SmartRTE.github.io](https://github.com/SmartRTE/SmartRTE.github.io) 在线更新最新定数表（亦可通过 `tools/build_chart_db.py` 离线构建）。
  - 支持跟随系统 / 浅色 / 深色主题与 Android 12+ Material You 动态取色。

## 技术栈

- **语言与 UI**：Kotlin 2.1.10、Jetpack Compose (Material 3)、Material Icons Extended
- **网络与序列化**：OkHttp 4、Kotlinx Serialization JSON
- **图片加载**：Coil Compose
- **本地数据与测试**：SQLite (`sqlite-jdbc` 用于单元测试)、JUnit 4

## 环境要求与构建

- **JDK**：17
- **Android SDK**：`minSdk 26` / `compileSdk 36` / `targetSdk 36`
- **构建工具**：AGP 8.8.2（项目已包含 Gradle Wrapper）

```bash
# 运行单元测试
./gradlew test

# 构建 Debug APK
./gradlew assembleDebug
```

### 使用与签名说明

1. **DeepSeek API Key**：如需使用「截图算分」功能，请在应用内 **设置 → API 与游戏配置** 中填写你自己的 DeepSeek API Key。
2. **Release 签名（可选）**：`app/build.gradle.kts` 会读取 `keystore/keystore.properties` 中的 `storeFile`、`storePassword`、`keyAlias`、`keyPassword`（`keystore/` 目录已在 `.gitignore` 中忽略，不会纳入版本控制）。
