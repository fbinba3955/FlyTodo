# FlyTodo HarmonyOS NEXT 原生客户端

基于 **HarmonyOS 6 / NEXT**（ArkTS + ArkUI State V2 + `@kit.UIDesignKit`）实现的 FlyTodo 纯血鸿蒙原生 App，完整对接一期 `docker/backend` 的 `/api/v1/*` 接口契约。

## 环境要求

- DevEco Studio（HarmonyOS SDK `compatibleSdkVersion: 6.0.1(21)` / `targetSdkVersion: 26.0.0`）
- `signingConfigs` 在 `build-profile.json5` 中默认为空数组 `[]`（请勿提交个人签名证书或密码；真机调试请在 DevEco Studio 中通过 `File → Project Structure → Signing Configs` 配置自动签名）

## 本地命令行构建验证

```bash
export NODE_HOME=/Applications/DevEco-Studio.app/Contents/tools/node
export DEVECO_SDK_HOME=/Applications/DevEco-Studio.app/Contents/sdk
export PATH="$NODE_HOME/bin:/Applications/DevEco-Studio.app/Contents/tools/ohpm/bin:/Applications/DevEco-Studio.app/Contents/tools/hvigor/bin:$PATH"

cd harmonyos
ohpm install --all
hvigorw assembleHap --mode module -p product=default -p buildMode=debug --no-daemon
```

## 工程结构

- `AppScope/`：应用标识（`com.flytodo.harmony`）与基于 `docs/brand/flytodo-icon.svg` 生成的分层应用图标
- `lib_hds_button/`：复用自 Flymby 的光学玻璃浮动迷你栏按钮 HAR 模块（`HdsMiniBarButton`）
- `entry/`：主 HAP 模块
  - `entryability/`：`EntryAbility`（沉浸全屏窗口、状态栏同步、`flytodo://` Deep Link、前后台 SSE/提醒生命周期）
  - `shareability/`：`ShareReceiveAbility`（`systemShare` UTD 接收图文音并立即转存沙箱）
  - `model/`：严格对齐 `schemas.py` 的 API DTO 与本地模型
  - `designsystem/`：三态主题存储与复用自 Flymby 的 HDS 沉浸导航、半模态、分段器、光感面板及设置行组件
  - `database/`：`@kit.AssetStoreKit` 硬件级 Token 存储、多服务器 Profile 存储与 RDB 本地数据库
  - `network/`：`@kit.RemoteCommunicationKit` (`rcp`) REST/Multipart 客户端、短期签名 URL 过期 Bearer 兜底与缓存归一化、SSE 实时推送客户端
  - `media/`：私有沙箱文件管理、`AVRecorder` M4A/AAC 录音服务、全局单一 `AVPlayer` 音频焦点管理服务
  - `services/`：中心响应式状态仓、幂等离线草稿上传调度器、`reminderAgentManager` 滚动 30 条系统代理提醒管理器
  - `components/`：原生 Markdown 渲染器 (`FlyMarkdownView`)、事件卡片、三项快记菜单、标签管理、事件簿表单、待办编辑、高清原图灯箱与删除确认面板
  - `pages/`：服务器连接探测、多端登录注册、主框架 (`Index`)、事件簿、事件簿封面墙、待办中心、一体化记录器、笔记式事件详情、我的、离线草稿箱、提醒与账户设置、系统分享半屏接收页
