# FlyTodo Android 原生客户端（二期）

本目录用于存放 **FlyTodo 二期 Android 原生项目**（Kotlin + Jetpack Compose）。

核心能力规划：
- 自定义自建 Docker 服务器地址与多端 Token 登录
- 接收系统分享（`ACTION_SEND` / `ACTION_SEND_MULTIPLE`）：从微信、相册等应用直接分享图片并附备注提交
- 拍照/多图上传、AI 解析进度查看、原图溯源、待办处理与手工新建
- 基于增量同步与 `WorkManager` / `AlarmManager` 的本地到期提醒

接口契约与预留设计见 [FlyTodo架构与设计文档.md](../docs/FlyTodo架构与设计文档.md)。
