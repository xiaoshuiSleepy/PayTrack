# Kitty记账（PayTrack）

> 人工智能基础与应用 · 期末课程作品
> 一只会自动记账的 Kitty 🎀 —— 微信 / 支付宝付款后，账单自己跳进 App

## 一、项目介绍

Kitty记账是一款**原生 Android 记账 App**（Kotlin 开发），核心亮点是**基于通知监听的自动记账**：
无需手动输入，当你用微信支付或支付宝付款后，App 会自动捕获支付通知、解析金额与商户、
智能归类消费类别，生成待确认账单，一键确认即入账。

整体界面为 Hello Kitty 卡通甜品主题（奶粉 × 玫瑰 × 奶油配色），兼具实用性与趣味性。

## 界面预览

| 首页：预算 + 自动捕获 | 统计：净值柱状图 | 手动记账 |
| --- | --- | --- |
| ![首页](docs/screenshot-home.png) | ![统计](docs/shot-stats.jpg) | ![记一笔](docs/shot-add.jpg) |

| 记账可选日期 | 分类选择 | |
| --- | --- | --- |
| ![日期选择](docs/shot-date.jpg) | ![分类选择](docs/shot-category.jpg) | |

## 二、功能说明

### 1. 自动记账（核心）
- 监听微信 / 支付宝的支付通知（NotificationListenerService）
- 三层解析器：金额提取（¥xx / xx元）→ 收支判断（关键词）→ 商户识别
- 内容签名去重：解决微信「同一通知原地更新」导致的重复记账问题
- 捕获的账单进入「待确认」列表，确认后正式入账，避免误记

### 2. AI 相关：可解释的轻量级文本分类
- 基于规则的分类器（CategoryClassifier）：根据商户名 / 通知原文关键词
  将账单自动归入 10 个消费类别（餐饮美食、交通出行、购物消费等）
- 透明、可手工维护，是后续接入真正模型分类的占位接口

### 3. 记账与统计
- 手动记账：金额、收支类型、商户、**可选日期**（默认当天，补记不乱账）
- 每月预算：首页顶部实时显示本月预算剩余，进度条随用量变色（白 → 金 → 深红）
- 按月浏览：账单按日期分组，左右箭头或点击月份弹出快速选择器跨年跨月直达
- 统计页：月度收支汇总、**每日收支净值柱状图**（支出−收入，正负双向、跟手滑动、点击查看明细）、分类占比排行

### 4. 卡通主题
- 全部界面元素 Hello Kitty 风格化：贴纸分类图标、Kitty 徽章预算卡、
  甜品插画空状态、粉底波点应用图标

## 三、技术栈

| 项 | 说明 |
| --- | --- |
| 语言 | Kotlin |
| UI | 原生 View 体系（RecyclerView / 自绘 Canvas 柱状图），无第三方图表库 |
| 数据存储 | 本地 JSON 文件（BillStore 持久化）+ SharedPreferences |
| 系统能力 | NotificationListenerService（支付通知监听） |
| 构建 | Gradle Kotlin DSL，JDK 21，minSdk 26+ |

## 四、源代码结构

```
app/src/main/java/com/coursework/paytrack/
├── MainActivity.kt                  # 主界面：账单 / 统计 / 设置三页
├── model/Bill.kt                    # 账单数据模型（类型 / 来源 / 状态）
├── data/BillStore.kt                # 本地存储 + 通知签名去重
├── service/
│   └── PayNotificationListenerService.kt  # 支付通知监听服务
├── parser/
│   ├── NotificationParser.kt        # 通知文本 → 账单（金额/收支/商户三层解析）
│   └── CategoryClassifier.kt        # 规则分类器（AI 课程核心）
└── ui/
    ├── BarChartView.kt              # 自绘净值柱状图（跟手滑动 / 正负双向）
    ├── MonthBillsAdapter.kt         # 账单列表（按日期分组）
    ├── PendingAdapter.kt            # 待确认账单
    ├── CategoryStatAdapter.kt       # 分类排行
    └── CategoryIcon.kt              # 分类贴纸图标映射
```

## 五、运行方法

### 方式一：直接安装 APK

下载地址（仓库内直接下载）：
[Kitty记账-v2.1.apk](https://github.com/xiaoshuiSleepy/PayTrack/raw/main/release/Kitty记账-v2.1.apk)

也可在仓库 `release/` 目录中点击文件后下载。安装到 Android 手机（Android 8.0+）后：
1. 打开 App → 设置页 → 开启「通知使用权」
2. 用微信 / 支付宝任意付一笔（如给朋友转 0.01 元）
3. 回到 App，「待确认」中出现该账单，点击「确认」入账

> 小米 / HyperOS 用户注意：覆盖安装或被系统清理后，通知监听可能被系统断开，
> 到系统设置里重新开关一次「通知使用权」即可恢复。

### 方式二：源码构建
1. 安装 Android Studio（含 Android SDK）
2. `File → Open` 打开本项目根目录
3. 等待 Gradle 同步完成，连接手机或模拟器，点击 Run ▶

命令行构建：
```bash
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

## 六、开发过程（AI 协作说明）

本项目由 **Kimi Work AI Agent 全程协作开发**，采用「对话式迭代」方式推进：

| 版本 | 迭代内容 |
| --- | --- |
| v1.0 | 基础记账 + 通知捕获骨架 |
| v1.1–1.3 | 修复 HyperOS 通知监听断连、微信通知重复记账问题 |
| v1.4–1.5 | 每月预算 + 首页实时余额 |
| v1.6–1.7 | 账单按月分组 + 月份快速选择器 |
| v1.8–1.9 | 手动记账可选日期、每日支出统计完善 |
| v2.0 | 柱状图重构：净值（支出−收入）正负双向 + 跟手滑动 |
| v2.1 | Hello Kitty 卡通主题 + 贴纸分类图标 + 应用图标 |

完整 AI 交互记录见课程提交附件。
