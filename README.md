# 忍者动作录制器（Android）

这是一个 Android 原生无障碍手势回放 MVP。

## 当前能力
- 无障碍服务悬浮控制面板。
- 记录系统可访问界面发出的点击/长按事件及大致坐标。
- 将步骤保存在应用私有 SharedPreferences。
- 使用 Android AccessibilityService 手势 API 回放，支持一次或循环 10 次。
- GitHub Actions 自动构建 debug APK 并上传为 workflow artifact。

## 重要限制
Android 无障碍服务通常无法可靠监听游戏自绘画面中的普通原始触摸。当前录制依赖 TYPE_VIEW_CLICKED / TYPE_VIEW_LONG_CLICKED 事件；若游戏不暴露这些事件，录制列表可能为空。回放通过系统无障碍手势执行，需要用户自行启用服务。不要用于绕过游戏反作弊或违反游戏规则。

## 构建
推送到 main 后，GitHub Actions 会执行 `gradle assembleDebug`。在 Actions 对应运行记录的 Artifacts 下载 APK。
