# FlyTodo 移动端功能与架构设计文档（Android & HarmonyOS NEXT）

> **文档版本**：v1.4（二期原生双端设计基线 · 对齐 Flymby 真实鸿蒙 HDS 沉浸光感 + 复用 Flymby 组件库 + 对称 4-Tab 导航「事件簿/笔记/待办/我的」+ 一键「转化为笔记」+ 右下角 `+` 三项快记）  
> **目标平台**：Android 原生（Kotlin + Jetpack Compose，minSdk 26 / targetSdk 35）& HarmonyOS 6 / NEXT 纯血鸿蒙原生（ArkTS + ArkUI + `@kit.UIDesignKit`，compatibleSdk 6.0.1(21) / targetSdk 26.0.0，与 Flymby 保持同源）  
> **后端兼容基线**：完全复用一期已落地的 `docker/backend`（FastAPI + SQLite WAL + `/api/v1/*`），**零破坏性改动即可启动双端开发**  
> **参考文档与组件源**：[FlyTodo架构与设计文档.md](./FlyTodo架构与设计文档.md) · [theme.css](../docker/frontend/app/assets/css/theme.css) · [schemas.py](../docker/backend/app/schemas.py) · Flymby 鸿蒙工程（`flymby/lib_hds_button`、`flymby/common`、`flymby/main`、`flymby/lib_imageknife`、`flymby/lib_image_previewer`）

---

## 1. 移动端产品定位与设计原则

### 1.1 核心定位

一期 Web 端已经跑通了「**事件簿 → 事件（图文/音频） → AI 摘要与标签复用 → 待办闭环 → 搞定归档**」的完整工作台体验。然而真实工作与生活中，超过 80% 的非结构化信息源（微信聊天截图、现场白板拍照、会议口述录音、纸质单据、系统相册转发）**天然产生在手机端**。

FlyTodo 移动端的定位不是“把 Web 页面塞进小屏”，而是围绕移动场景补齐 Web 端无法触达的原生能力，确立四大核心价值：

1. **3 秒快记**：无论在微信看图、相册浏览，还是在 App 内随手拍/按住录音，都能在 3 秒内完成采集与提交，不打断原任务节奏。
2. **随时溯源**：待办与原事件（原图、录音、文字上下文、AI 摘要）双向强关联；点击任意待办的缩略图或溯源标签，1 秒直达笔记式事件详情与高清原图。
3. **精准提醒**：利用双端原生后台任务与系统级代理提醒能力，基于增量同步实现准时、可靠的本地到期通知，不依赖第三方云推送亦可离线触发。
4. **离线不丢**：弱网、电梯、高铁或内网 NAS 暂时离线时，图片、录音与文字全部先落本地沙箱与草稿库，联网后凭客户端唯一 `client_request_id` 静默幂等续传。

### 1.2 核心设计原则

- **架构同源，视觉因端制宜（对齐真实鸿蒙手机与 Flymby 规范）**：双端严格共享同一套信息架构与语义设计体系，原生支持 **浅色（Light） / 深色（Dark） / 跟随系统（System）** 三态主题切换，但在材质与层次上尊重各平台原生审美——**Android 端**延续 Web 端的“极简清晰、实色卡片、1px 清晰描边、克制留白”风格；**HarmonyOS 端**严格对齐 **Flymby 鸿蒙版本与真实华为 HarmonyOS 6 手机视觉语言**：使用**纯净中性画布（浅色 `#F3F3F3` / 深色纯黑 `#000000`）+ 实色 `20vp` 连续圆角内容卡（`#FFFFFF` / `#1A1A1A`）+ 纯净实色鸿蒙宇宙蓝 `#0A59F7`**，拒绝彩色极光背景雾与浑浊半透明阅读卡片；真正的 **HDS 沉浸光感光学玻璃材质（`HdsTabs` / `HdsMiniBarButton` / `HdsNavigation` / `uiMaterial.ImmersiveMaterial`）** 精准聚焦在底部悬浮胶囊、右侧独立光学圆形 `+` 钮、顶部渐进模糊标题栏与半模态 Sheet 等悬浮交互层。
- **后端零破坏复用**：100% 对接一期后端 `/api/v1/*` REST 契约、Opaque Bearer Token 鉴权（App 端自动签发 90 天长会话）、短期签名媒体 URL 及 SSE 实时推送，不要求为移动端改造一期数据库表结构。
- **原生体验优先**：双端各自遵循平台第一性交互规范（Android Material 3 动效与手势、HarmonyOS NEXT 沉浸光感材质、半模态 `bindSheet` 与系统分享 UTD 规范），禁止 WebView 套壳。
- **单手拇指友好与视觉对称**：采用黄金对称的底部 3 Tab 导航搭配右下角独立悬浮 `+` 快记按钮，确保高频操作（切换主 Tab、一键快记、录音按钮、待办勾选、左滑归档）均落在单手拇指自然舒适区；复杂筛选与切换优先使用 Bottom Sheet / 半模态弹窗承载。

---

## 2. 信息架构与导航设计

### 2.1 对称 4 Tab 底部导航 + 独立悬浮 `+` 快记按钮

随着「笔记」独立汇总概念的引入，移动端采用 **黄金对称 4 Tab 底部导航（`事件簿` / `笔记` / `待办` / `我的`）+ 独立悬浮 `+` 快记按钮**，与 Web 端移动端视图体系完全对齐：

| 入口位置 | 名称 | 图标语义 | 承载内容 | 交互说明 |
| :--- | :--- | :--- | :--- | :--- |
| **Tab 1** | **事件簿** | 书籍/文件夹 | 当前选中事件簿的事件流（仅 `entry_type=event`）+「进行中 / 已归档 / 笔记」三段切换 + 封面墙入口 | 顶部点击事件簿标题拉起切换浮层，显眼 `#` 钮直达标签管理，事件卡片在「✓ 搞定」旁提供一键「转笔记」 |
| **Tab 2** | **笔记** | 文档/笔记本 | **全局笔记汇总视图**（`GET /api/v1/events?entry_type=note`），跨事件簿沉淀长期知识与已转化记录 | 支持按事件簿胶囊（带 `note_count`）、标签与关键词筛选，提供「+ 新建笔记」直达记录器（`entry_type=note`） |
| **Tab 3** | **待办** | 勾选圆框 | 待办中心（今日 / 即将到期 / 已逾期 / 全部 / 已完成） | 视觉重心清晰；右上角提供搜索与快速添加，转化为笔记后的原待办自动从此处消失 |
| **Tab 4** | **我的** | 个人头像/轮廓 | 当前服务器与账户切换、离线草稿箱（带未传红点角标）、主题外观、提醒与设备会话、设置 | 汇总低频管理项与系统健康状态；进入本页自动隐去 `+` 按钮并居中悬浮胶囊 |
| **独立悬浮入口** | **`+` 快记** | 醒目 `+` 图标（不占 Tab 槽位，展开时平滑旋为 `×`） | 向上弹出 **3 项快捷采集菜单**：<br>1. **✏️ 笔**：新建完整事件 / 笔记（Markdown 正文 + 图文语音）<br>2. **📷 相机**：拍照或上传图片（支持一次多张，最多 9 张）<br>3. **🎙️ 麦克风**：立即录制一段音频（M4A / AAC） | 处于右手大拇指黄金热区；在「笔记」Tab 点开默认预选 `entry_type=note`，在「事件簿 / 待办」Tab 默认 `entry_type=event`；在「我的」Tab 自动隐去 |

#### 双端底部导航与 `+` 快记弹出菜单差异化形态

双端保持完全一致的 **4 Tab（事件簿 / 笔记 / 待办 / 我的）+ 独立悬浮 `+`（点击展开「笔 / 相机 / 麦克风」）** 信息结构，但在呈现形态上深度契合各自平台视觉语言（鸿蒙端直接复用 Flymby 成熟组件）：

| 维度 | Android（Material 3 极简清晰风） | HarmonyOS 6 / NEXT（对齐 Flymby HDS 沉浸光感） |
| :--- | :--- | :--- |
| **4-Tab 导航载体** | 底部**全宽极简 4 等分 `NavigationBar`**（`--bg-surface` 实色底 + 顶部 `1px` `--line` 清晰分割边，选中态使用轻量圆角指示胶囊） | 原生 **`HdsTabs`** 悬浮光学玻璃胶囊 4-Tab 栏（`barOverlap(true)` + `barFloatingStyle` + `HdsMaterialCompat.buildImmersiveSystemMaterialEffect()`，选中项使用中性微透胶囊 + 鸿蒙蓝 `#0A59F7` 图标文字；API 21/22 自动降级 `BlurStyle.COMPONENT_THIN`） |
| **独立 `+` 快记按钮** | 位于底栏正上方右侧的**圆角方 `FloatingActionButton`**（`56×56dp`，圆角 `16dp`，底色 `--btn-bg` / 图标 `--btn-ink`，距底栏与右边距均为 `16dp`） | 直接复用 Flymby **`lib_hds_button`（`HdsMiniBarButton`）**：与左侧 `HdsTabs` 共用同一中性 `IMMERSIVE` 光学玻璃材质的独立圆形按钮（`52~54vp` 正圆，内嵌 `#0A59F7` `sys.symbol.plus` 图标，API 21/22 自动降级 `FallbackCapsuleButton`）；在「我的」Tab 自动隐去 |
| **点击 `+` 弹出三项快记** | 伴随轻遮罩向上展开 3 枚 Material 3 Speed-Dial 卡片标签 + `44dp` 圆角方子钮（**✏️ 新建完整事件 / 📷 拍照或上传多图 / 🎙️ 录制一段音频**），主 FAB 旋转 45° 为 `×` | 伴随轻遮罩向上展开 3 枚光学玻璃胶囊标签 + `48vp` 圆形子钮（复用 **`HdsMiniBarButton` / `FlyGlassCloseButton`** 中性光学玻璃 + `clickEffect` 弹性反馈），图标对应 `sys.symbol.square_and_pencil`、`sys.symbol.camera`、`sys.symbol.mic` |
| **内容滚经底栏效果** | 内容区止于 `NavigationBar` 上缘，层次分明、信息边界极度清晰，零视觉干扰 | 列表与实色卡片完整穿透至底部安全区（`ignoreLayoutSafeArea([TOP, BOTTOM])` + `HdsTabs` `gradientMask`），卡片滚经悬浮胶囊与圆形 `+` 下方时呈现真实物理光学模糊与折射透色 |

#### 为何采用「黄金对称 3 Tab + 独立悬浮 `+` + 事件簿顶部切换/封面墙」？

1. **视觉对称与空间平衡**：相比左 2 右 1 的失衡 4 槽布局，3 等分 `事件簿 / 待办 / 我的` 构成天然的黄金对称视觉轴线；将高频采集动作抽离为独立悬浮 `+` 按钮，既凸显「3 秒快记」的核心地位，又不打乱页面导航的稳定心智。
2. **屏幕宽度约束与高频直达**：手机竖屏可用逻辑宽度通常仅 `360dp~412dp`，桌面端 `240px` 左侧栏在移动端若常驻会挤压 60% 以上的内容区。对称 3 Tab 配合右下角独立悬浮 `+`，让移动端 85% 的启动意图（看今日待办、翻某本事件簿找原图、随时记一条新事）均实现 1 次点击直达。
3. **事件簿切换的低心智负担**：多数个人/小团队用户日常仅在 2~6 个事件簿间切换。事件簿 Tab 记住“上次访问的事件簿”（首次为默认事件簿），顶部标题栏点击即展开带封面色/未完成待办数的**事件簿切换 Sheet**，同时提供“全部事件簿封面墙”入口进行新增、编辑封面与管理，兼顾“日常一步直达”与“多簿全局总览”。

### 2.2 页面路由流转与完整路由表

```mermaid
flowchart TD
    Splash["启动页 Splash\n校验本地服务器与会话"] --> ServerConn["服务器连接页\nServerConnect"]
    Splash -->|已选服务器未登录| Auth["登录 / 邀请码注册页\nAuthScreen"]
    Splash -->|会话有效| MainTabs["主框架：对称 3 Tab + 独立悬浮 + 按钮\nMainShell"]
    ServerConn -->|校验 /system/info 通过| Auth
    Auth -->|登录/注册成功| MainTabs

    subgraph MainTabs["主框架 MainShell（黄金对称 3 Tab）"]
        TabBook["事件簿主页 (Tab 1)\n/books/active"]
        TabTodo["待办主页 (Tab 2 · 默认首屏)\n/todos"]
        TabMe["我的页面 (Tab 3)\n/me"]
    end

    TabBook --> BookWall["事件簿封面墙与管理页\n/books/manage"]
    BookWall --> BookDetail["事件簿详情与标签管理\n/books/{bookId}"]
    TabBook --> BookDetail

    MainTabs -->|点击独立悬浮 + 按钮| FabMenu["三项快记弹出菜单\n✏️ 新建完整事件 / 📷 拍照传多图 / 🎙️ 录音"]
    FabMenu -->|笔 / 相机多图 / 现场录音| Composer["一体化事件记录页\n/composer (Modal · 支持 Markdown)"]
    TabTodo -->|点击溯源事件| EventDetail["笔记式事件详情页\n/events/{eventId}"]
    TabBook -->|点击事件卡片| EventDetail
    EventDetail -->|点击图片| Lightbox["高清原图查看器\n/viewer/image"]

    TabMe --> DraftBox["离线草稿箱\n/drafts"]
    DraftBox -->|编辑重发| Composer
    TabMe --> Settings["提醒与账户设置页\n/settings"]
    TabMe --> ServerConn

    OS["外部 App 系统分享\n微信 / 相册 / 文件管理器"] -->|Intent / Want| ShareSheet["系统分享半屏接收页\nShareBottomSheet (独立透明载体)"]
    ShareSheet -->|一键提交后台上传| OS
```

#### 完整页面路由表（双端统一语义路由）

| 路由标识 | 页面名称 | 载体形态 | 入口来源 | 核心能力与参数 |
| :--- | :--- | :--- | :--- | :--- |
| `splash` | 启动与状态路由页 | 全屏无栏 | 冷启动 | 读取当前激活的 `ServerProfile` 与本地加密 Token，静默探测 `/api/v1/system/info` 并分流 |
| `server_connect` | 服务器连接与管理页 | 全屏页面 | 首次启动 / 「我的」切换服务器 | 输入自建服务器 URL、历史服务器列表、连通性/版本/上传限制探测、多环境切换 |
| `auth` | 登录 / 邀请码注册页 | 全屏页面 | 服务器校验通过后 / 401 失效回退 | 账号密码登录；依据 `registration_mode` 动态展示邀请码注册或开放注册 Tab；未初始化时提示前往 Web `/setup` |
| `tabs/books` | 事件簿主页 | 底部 Tab 1（左） | 主框架 | 顶部事件簿切换器、标签横向多选胶囊、「进行中/已归档」分段、独立圆角卡片事件流、左滑搞定归档 |
| `tabs/todos` | 待办主页 | 底部 Tab 2（中 · 默认首屏） | 主框架 | 视图分段（今日/即将/逾期/全部/已完成）、事件簿筛选、一键勾选、新建/编辑待办、溯源跳转事件 |
| `tabs/me` | 我的页面 | 底部 Tab 3（右） | 主框架 | 服务器/账户切换、离线草稿箱入口与角标、外观主题切换、本地提醒自检与系统设置 |
| `books/manage` | 事件簿封面墙与管理页 | Push 二级页 | 事件簿主页右上角 | 双列封面卡片墙、新建事件簿、修改名称/简介/封面图/主题色、删除自定义事件簿（策略选择） |
| `books/{bookId}/tags` | 事件簿标签管理页 | Sheet / 二级页 | 事件簿头部「管理标签」 | 查看标签事件计数与 AI 创建标识、新建/重命名/改色/删除标签 |
| `composer` | 一体化事件记录页 | 全屏 Modal / Sheet | 独立悬浮 `+` 按钮 / 事件簿内快记 / 草稿再编辑 | 参数：`bookId?`, `draftId?`, `initialAction?(camera\|audio)`；大输入框 + 附件托盘 + 拍照/相册/录音/剪贴板 + 属性条 |
| `events/{eventId}` | 笔记式事件详情页 | Push 二级页 | 事件流卡片 / 待办溯源 / 通知点击 | 沉浸式单栏笔记编辑、标签增删、AI 摘要编辑、行内待办增改、图片画廊排序增删、音频增删播下、重跑 AI、跨簿移动、搞定归档 |
| `viewer/image` | 高清原图查看器 | 全屏黑底 Modal | 事件卡片缩略图 / 事件详情画廊 | 参数：`eventId`, `initialIndex`；双指缩放、左右滑动切换、原图加载进度、保存到系统相册、系统转发 |
| `share/receive` | 系统分享半屏接收页 | 独立透明 Activity / 半模态 Sheet | 系统分享菜单（微信/相册/文件） | 接收 1~9 张图、1~5 段音频或文本；预选上次事件簿与 AI 模式；一键提交转后台静默上传并自动关闭 |
| `drafts` | 离线草稿箱 | Push 二级页 | 「我的」/ 顶部离线横幅 | 展示 `QUEUED / UPLOADING / FAILED / LOCAL_DRAFT` 列表；支持单条重试、全部续传、进入编辑器修改、删除并清理沙箱文件 |
| `settings` | 提醒与账户设置页 | Push 二级页 | 「我的」 | 主题三态（浅/深/跟随系统）、本地提醒总开关与提前量配置、权限自检、昵称/时区/密码修改、多端已登录设备管理与远程踢下线 |

#### 统一内部 Deep Link 协议（通知栏点击与外部唤起）

- `flytodo://todo/{todoId}`：直达待办详情/定位并高亮对应待办（点击系统到期提醒通知默认跳转）。
- `flytodo://event/{eventId}`：直达笔记式事件详情页（点击 AI 分析完成通知或待办溯源通知）。
- `flytodo://drafts`：直达离线草稿箱（点击上传失败常驻通知）。
- `flytodo://composer?action=camera|audio&bookId={bookId}`：供桌面快捷方式（Android App Shortcuts / 鸿蒙桌面卡片快捷键）3 秒直达拍照或录音快记。

---

## 3. 核心功能模块详设

### 3.1 自建服务器连接与多环境/多账户切换

FlyTodo 面向小团队与个人私有化自建，移动端必须优雅处理域名、内网 IP、非标端口与自签名/HTTP 局域网环境。

#### 连接与登录状态流转

1. **URL 自动规范化 (`ServerUrlNormalizer`)**：
   - 去除首尾空白与尾部多余 `/`（及误贴的 `/api/v1` 后缀）。
   - 若用户未填写协议（如输入 `nas.home.lan:8080` 或 `192.168.1.100:8080`）：
     - 若主机为私有网段 IP（`10.x`、`172.16-31.x`、`192.168.x`、`localhost`、`.local`、`.lan`）或显式带非 `443` 端口，优先探测 `http://`，失败再回退 `https://`；
     - 若为标准公网域名，优先探测 `https://`，失败提示是否尝试不安全的 `http://`（需用户显式确认）。
2. **服务端能力探测 (`GET /api/v1/system/info`)**：
   - 校验响应体包含 `app_name == "FlyTodo"`，并记录 `version`、`initialized`、`has_default_llm`、`registration_mode`、`max_images_per_event`、`max_image_size_mb`。
   - 若 `initialized == false`：给出清晰引导“该 FlyTodo 服务尚未完成首次初始化，请先在浏览器打开 `{baseUrl}/setup` 创建首个管理员账号”（不强行在移动端塞复杂初始化流程，或提供一键外链浏览器打开）。
   - 同步探测连通耗时（ms），给出清晰错误分类（DNS 解析失败 / 端口不可达 / TLS 证书不受信任 / 路径非 FlyTodo 服务）。
3. **多端标识登录与注册 (`POST /api/v1/auth/login` & `/register`)**：
   - 请求体必传：
     - `device_type`：Android 固定 `"android"`，纯血鸿蒙固定 `"harmonyos"`；
     - `device_name`：采集真实机型可读名（如 Android `Build.MANUFACTURER + " " + Build.MODEL` -> `"Xiaomi 14 Pro"`；鸿蒙 `deviceInfo.marketName` -> `"HUAWEI Mate 60 Pro"`），便于用户在「我的 → 已登录设备」准确识别与远程吊销。
   - 一期后端已为非 `web` 设备自动签发 **90 天有效期** 的 Opaque Token（`session_ttl_days_app = 90`），客户端收到 `AuthTokenResponse` 后，将 `token` 存入系统硬件级安全存储（Android `EncryptedSharedPreferences` / Keystore；鸿蒙 `@kit.AssetStoreKit`）。
4. **多服务器与多账户切换（Profile 隔离）**：
   - 本地持久化 `ServerProfile` 列表（例如：“家庭 NAS · 张三”、“公司研发内网 · zhangsan”）：
     ```text
     ServerProfile {
       profileId: String (UUID)
       alias: String               // 用户自定义名称，如 "家庭 NAS"
       baseUrl: String             // 规范化后的根地址
       allowInsecureHttp: Boolean
       userId: String?
       username: String?
       displayName: String?
       defaultBookId: String?
       lastActiveBookId: String?
       tokenRefKey: String         // 指向安全存储中 Token 的索引 Key，不入明文库
       serverCapabilitiesJson: String // 缓存 SystemInfoResponse
       isActive: Boolean
     }
     ```
   - **严格数据隔离**：本地数据库中的缓存表（`cached_books`、`cached_events`、`cached_todos`、`draft_events`）均包含 `profile_id` 列；切换 Profile 时：① 断开当前 SSE；② 清理内存状态；③ 切换 Retrofit/RCP 动态 BaseUrl 与 Token；④ 取消旧 Profile 注册的本地到期提醒并重新调度新 Profile 的提醒；⑤ 离线草稿仍归属原 `profile_id`，切回后继续上传，绝不串库。

---

### 3.2 一体化大输入框记录器（移动端特色增强）

延续 Web 端备受好评的“一体化大输入框”交互哲学，并结合移动端高频采集能力（相机、相册、麦克风、剪贴板）做深度重构：

#### 界面结构（自上而下，软键盘弹起时工具栏贴底跟随）

1. **顶部极简导航栏**：左侧「取消」（有内容时弹出「存为草稿 / 放弃 / 继续编辑」），中间显示当前目标事件簿名称（点击可切换），右侧主按钮「保存」（依据当前模式显示 `AI 保存` 或 `原样保存`）。
2. **核心大文本输入区（原生支持 Markdown）**：占满剩余可视高度，无外框干扰，支持多行自动滚动（上限 `5000` 字符，与后端 `events.py` `cleaned_note[:5000]` 对齐）；顶部提供轻量 **「编辑 / 预览」** 切换，手动录入支持标准 Markdown 语法（标题、加粗、列表、勾选框、行内代码 `` `账号/邮箱` `` 与表格），Placeholder 提示“写下事件经过、关键信息或 Markdown 笔记，也可拍张照、录段音…”。
3. **内置附件托盘（位于文本区下方，有附件时平滑展开）**：
   - **图片横向缩略条**：显示序号角标（`1..N`）、右上角移除按钮、点击可预览大图、长按左右拖动调整上传顺序；右侧计数 `图片 x / max_images_per_event`（默认 9 张，动态读取 `/system/info`）。
   - **音频胶囊列表**：显示音频文件名/录音时间戳、时长与大小、**内联播放/暂停试听按钮**、移除按钮；上限 5 个（与后端 `len(valid_audios) > 5` 严格一致），单文件上限 `max(30, max_image_size_mb)` MB。
4. **轻盈属性条（可横向滑动的胶囊行）**：
   - **事件簿胶囊**：默认选中“当前所在事件簿”或“上次记录使用的事件簿”（首次为 `default_book_id`），点击弹 Sheet 切换。
   - **保存模式胶囊**：若 `has_default_llm == true` 默认选中 **`✨ AI 分析保存`**，一键切换为 **`📄 原样保存`**；若未配置大模型则默认原样保存并置灰 AI 选项且点击给出温和提示。
   - **模型选择胶囊**（仅 `ai` 模式且 `llmOptions.size > 1` 时显示）：数据来自 `GET /api/v1/system/llm-options`。
   - **标签快选胶囊**：点击展开目标事件簿的已有标签勾选列表 + 行内输入框直接添加 `new_tags`。
5. **贴底快捷工具栏（固定紧贴输入法上方）**：
   - **📷 拍照**：调用原生 CameraX / 鸿蒙 `cameraPicker`，拍完自动压缩检查并加入附件条（保留原比例，不强制裁剪）。
   - **🖼️ 相册多选**：调用系统 Photo Picker（Android `PickMultipleVisualMedia(maxItems)` / 鸿蒙 `PhotoViewPicker`），支持根据剩余配额动态限制可选张数（`maxImages - currentCount`）。
   - **🎙️ 现场录音（核心亮点）**：支持**点击展开录音面板（开始/暂停/完成）或长按快速录音**；录制为跨平台通用且体积小巧的 **M4A (MPEG-4 容器 + AAC-LC 编码，44.1kHz/64kbps 单声道)**，后端 `ALLOWED_AUDIO_EXT_MIME` 已原生支持 `.m4a -> audio/mp4`；录制时展示实时声波振幅与时长计时，松开/完成后立即入托盘并可试听。
   - **📎 音频文件**：拉起系统文档选择器，过滤 `.mp3/.wav/.m4a/.aac/.ogg/.opus/.webm/.flac/.amr`。
   - **📋 粘贴剪贴板图片**：打开记录器或点击按钮时智能检测系统剪贴板是否包含图片（规避频繁弹隐私提示：仅在用户点击粘贴按钮或焦点进入输入框时读取一次），一键将微信/浏览器刚复制的截图插入附件条。

#### 提交校验与流畅反馈

- **提交条件**：`note.isNotBlank() || images.isNotEmpty() || audios.isNotEmpty()`（与后端 `create_event` 校验规则完全一致）。
- **提交行为**：生成 `client_request_id = UUID.randomUUID()`，立即将待传内容快照写入本地草稿表（状态 `UPLOADING`），关闭记录器并切回事件流顶部展示**乐观插入卡片（带上传进度条）**；若网络成功，服务端返回完整 `EventItem` 替换本地占位卡片并删除草稿；若超时或断网，自动保留为草稿并提示“已保存至离线草稿箱，联网后自动上传”。

---

### 3.3 系统分享菜单直传（核心杀手级场景）

这是 FlyTodo 移动端最高频的入口：用户在**微信看到群通知截图**、在**系统相册选中 4 张白板照片**、或在**文件管理器收到一段会议录音**，点击系统「分享 / 发送给其他应用 → FlyTodo」即可完成归档与 AI 拆解，**全程不离开原 App**。

#### 完整交互与数据流

```mermaid
sequenceDiagram
    participant ExtApp as 外部 App (微信 / 相册 / 文件管理器)
    participant OS as 操作系统 (Android Intent / HarmonyOS Want)
    participant Sheet as FlyTodo 透明半屏接收页
    participant Sandbox as 应用沙箱 files/drafts/{id}
    participant Queue as 后台上传队列 (WorkManager / BackgroundTask)
    participant API as POST /api/v1/events

    ExtApp->>OS: 用户点击分享 (1~9张图片 / 音频 / 文本)
    OS->>Sheet: 拉起透明载体，弹出半屏 Bottom Sheet (高度约 55%~68%)
    Sheet->>Sandbox: 立即流式拷贝共享 URI 文件至应用私有沙箱 (释放临时权限依赖)
    Sheet-->>Sheet: 预填：分享附件预览 + 上次事件簿 + 默认 AI 分析保存 + 简要备注框
    Note over Sheet: 用户可选改事件簿/写一句补充/切原样保存，也可直接点「保存」
    Sheet->>Queue: 生成 client_request_id，入库 draft_events 并提交后台上传任务
    Sheet-->>ExtApp: 显示轻提示「已提交，后台上传中」并立即 finish/terminate，无缝返回原 App
    Queue->>API: multipart/form-data (source=android_share|harmony_share)
    API-->>Queue: 201 Created (ai_status=pending/none)
    Queue->>Sandbox: 上传成功，清理沙箱临时文件并更新本地缓存
```

#### 关键工程约束

1. **绝不直接持有外部 URI 进后台**：微信/相册通过 `content://`（Android）或 `file://media/...`（鸿蒙）授予的读权限仅在分享 Activity/Extension 生命周期内有效。一旦半屏页关闭，后台 Worker 再读原 URI 必然报 `SecurityException` / `EACCES`。因此半屏页初始化时**必须先同步/协程将分享文件拷贝到应用私有沙箱目录**（`files/drafts/{draftId}/`），并校验数量与单文件大小上限（超过 `max_images_per_event` 截取前 N 张并温和提示）。
2. **未登录/未配置服务器兜底**：若用户尚未配置服务器或 Token 失效，半屏页仍允许用户先点「暂存草稿箱」，或引导点击「去登录 FlyTodo」并在登录后自动接续该分享内容。
3. **支持多类型混合分享**：
   - 纯图片（1~9 张）
   - 纯音频（1~5 个，如微信语音导出文件、录音机分享）
   - 纯文本（如微信长文字通知、网页标题+链接，自动填入 `note`）
   - 图文混合（如 `EXTRA_TEXT` + `EXTRA_STREAM`）
4. **轻量性能要求**：半屏页所在进程/载体不加载全量待办与事件列表，仅从本地轻量缓存读取 `books` 列表与 `has_default_llm`，目标**冷启动唤起时间 < 400ms**。

---

### 3.4 事件簿、标签与“搞定归档”

1. **事件簿切换器与封面墙**：
   - **默认事件簿保护**：`is_default == true` 的事件簿永远置顶并带轻量锁形/默认徽章，UI 层隐藏删除入口（与后端 `400 Bad Request` 双重保护一致），仅允许修改名称、简介、封面图或主题色。
   - **事件簿管理与新建预置标签**：支持创建自定义事件簿（`POST /api/v1/books` + `POST /api/v1/books/{id}/cover` 选相册图裁切上传封面）、修改主题色与排序；**新建事件簿表单支持直接预置初始标签**（创建后批量调用 `POST /api/v1/books/{id}/tags` 入库，供 AI 首次分析优先复用），**编辑事件簿表单亦支持行内增删改标签**，与 Web 端 `BookFormModal.vue` 体验完全对齐。
   - **删除自定义事件簿**：强确认弹窗提供二选一策略（与后端 `DELETE /api/v1/books/{id}?strategy=...` 对齐）：
     - `move_to_default`（默认推荐）：安全迁移所有事件、待办与标签至默认事件簿；
     - `cascade_delete`：红色警示，二次确认彻底清除事件、待办与原图。
2. **事件簿标签管理与横向胶囊多选筛选**：
   - **显眼管理入口**：事件簿顶栏操作区常驻 **「# 管理标签」** 圆形图标按钮（鸿蒙采用 `HdsNavigation` 菜单项），同时在事件簿切换下拉菜单提供快捷入口；点击拉起半模态 **事件簿标签管理 Sheet**（鸿蒙复用 `DetailBottomSheetController` `ImmersiveMaterial`），支持查看全部标签及其 `event_count` 与 `AI` 创建标识、选色新建、重命名/改色与删除。
   - **横向多选筛选**：位于事件簿头部下方，单行可横向滑动的胶囊条（带标签色圆点），支持**点击多选**（后端 `GET /api/v1/events?tag_ids=id1,id2` 采用 AND 交集筛选），最左侧为「全部」复位按钮。
3. **独立圆角卡片事件流**：
   - 保持清晰分界的独立卡片布局（`12~14dp/vp` 卡片间距；Android 端沿用 `14dp` 圆角 + `1px` 细实色边框，HarmonyOS 端对齐 Flymby 与原生备忘录采用 `20vp` 连续大圆角纯实色卡片 `#FFFFFF` / `#1A1A1A`，确保文字与 Markdown 摘要极致清晰可读），每张卡片结构清晰：
     - **头部**：标题（空则回退展示简介首行或创建时间）+ 时间戳 + AI 状态徽章（`等待 AI` / `AI 分析中…` 带旋转指示器 / `AI 已总结` / `分析失败` / `原样记录`）+ 标签胶囊。
     - **多图自适应网格**：1 张大图（`16:10` 封顶高度 `210dp`）、2 张双列、3~4 张 2×2 或 3 列网格、5~9 张 3 列九宫格（点击任意图直接进入高清原图查看器并定位到该索引）。
     - **内联音频条**：每条音频渲染为紧凑胶囊播放器（播放/暂停按钮 + 进度细条 + 文件名/时长），支持在信息流内直接点播，无需进详情页。
     - **列表摘要 / 正文展示规则（轻量可读）**：
       - **有 AI 总结时**：列表项仅展示大模型生成的**一句话简洁总结（`ai_brief`，1~2 句纯文本，左侧 `2.5dp` 蓝灰竖线引导）**，保持列表清爽高效；点进详情再看完整的 Markdown 关键信息提取；
       - **无 AI 总结时（如原样保存 / 待分析）**：直接展示用户手动录入的**正文内容（`note`，按 Markdown 规则渲染）**。
     - **独立可操作的关联待办快处区**：与上方摘要/正文清晰解耦，最多展示前 3 条关联待办，支持**列表内直接点击勾选完成**（立即触发触觉反馈并调 `PATCH /api/v1/todos/{id}`），超过 3 条显示「还有 N 条待办 →」。
4. **“搞定归档”、一键“转化为笔记”与列表直接删除事件**：
   - 顶部工具条提供三段控件：**「进行中（`entry_type=event&archived=active`）」 / 「已归档（`entry_type=event&archived=archived`）」 / 「笔记（`entry_type=note`）」**，确保笔记挂载在对应事件簿下但**不混入事件流**。
   - **一键搞定归档**：卡片右上角提供轻巧的 **「✓ 搞定」** 按钮，同时支持**事件卡片左滑露出「✓ 搞定归档」与「删除」操作**：
     - 若该事件下存在**未完成待办**：弹出极简确认 Sheet——「同时将关联的 N 条未完成待办标记为已完成？」（提供「归档并完成待办 (`archive_todos=true`)」与「仅归档事件 (`archive_todos=false`)」两个按钮）；
     - 若无未完成待办：一键调 `PATCH /api/v1/events/{id}` (`is_archived=true`)，卡片平滑移出并附带底部 Snackbar「已归档 · 撤销」。
   - **一键「转化为笔记」（紧邻「✓ 搞定」）**：
     - 仅在 `entry_type == 'event'` 的事件卡片与详情顶栏显示；
     - 点击后弹出轻量确认（告知关联的 N 条待办将被整理为 Markdown `### 原待办记录` 写入正文并从待办列表移除），确认后调用 **`POST /api/v1/events/{id}/convert-to-note`**；
     - 成功后立即将该卡片移出事件流、归入「笔记」汇总与事件簿「笔记」段，同步刷新事件簿 `event_count` / `note_count` / `pending_todo_count` 并取消已软删待办的本地系统提醒。
   - **列表卡片直接删除**：每条事件/笔记卡片右上角与详情页顶栏均提供轻巧的 **「删除」** 图标按钮；点击后弹出原生二次确认弹窗（Android Material 3 Dialog / 鸿蒙复用 Flymby `FlyImmersiveGlassPanel`），提供勾选框 **「同时删除关联的 N 条待办」**（对应 `DELETE /api/v1/events/{id}?delete_todos=true|false`）；后端已同步清理 `event_tags` 关联表，前端删除成功后即时刷新列表、待办角标与事件簿标签计数。
   - 在「已归档」视图中，卡片展示 `is-archived` 柔和浅灰态，支持一键「恢复进行中 (`is_archived=false`)」、「转笔记」或直接删除。
5. **全局「笔记」汇总视图（Tab 2）**：
   - 调用 `GET /api/v1/events?entry_type=note` 汇总全部事件簿下挂载的笔记（含直接新建的笔记与事件转化而来的笔记）；
   - 顶部支持按 **事件簿胶囊（全部事件簿 + 各事件簿及 `note_count`）**、标签多选与关键字过滤，右上角提供「+ 新建笔记」入口（自动以 `entry_type=note` 打开记录器）；
   - 笔记详情页（`entry_type == 'note'`）自动隐藏「搞定」「转笔记」与「关联待办清单区」，原待办记录以 Markdown 勾选列表呈现在正文中，同时完整保留原图、语音、AI 关键信息与标签。

---

### 3.5 笔记式事件详情与全量编辑

完全复刻 Web 端 `/events/[id]` 的沉浸式单栏笔记体验，让用户对 AI 产出的内容与原始素材拥有 100% 控制权：

- **顶部工具栏**：返回按钮（自动检测 `isDirty` 脏状态，有未保存文本修改时提示「保存离开 / 放弃修改」）、所属事件簿切换胶囊（修改 `book_id` 自动触发后端跨簿迁移与标签同名重建）、AI 重分析按钮、右上角「保存」与更多菜单（搞定归档/恢复、删除事件）。
- **无框大标题区**：`20sp/fp` 粗体无边框 `TextField`，直接轻触编辑 `title`（≤120 字）。
- **内联标签行**：横向流式展示当前已绑定的标签胶囊（带移除 `×`）+ 末尾「+ 标签」胶囊，点击弹出当前事件簿已有标签勾选 + 输入新标签名回车创建。
- **AI 总结与关键信息区（Markdown 结构化渲染）**：左侧 `3dp` 强调竖线卡片包裹，顶部展示 `ai_brief` 一句话摘要，下方以原生 Markdown 规则完整渲染 `ai_summary`（核心结论 + `### 关键信息` 键值列表/表格，时间、地点、事件、账号、邮箱等以加粗标签与等宽代码胶囊清晰分项呈现，彻底避免大段文本堆砌）；支持点击右上角「编辑 / 预览」分别修改一句话摘要与 Markdown 原文；若 `ai_status == failed` 则以 `--red-soft` 温和提示失败原因并提供「重试 AI 分析」按钮。
- **正文记录区（`note`，支持 Markdown 录入与预览）**：有内容时默认按 Markdown 规范渲染呈现，轻触「编辑 / 预览」或双击即可切入沉浸式无框自撑高 Markdown 编辑器；空内容时直接进入编辑态。
- **独立可操作的关联待办清单区**：与上方 AI 总结及正文严格分离、不混写为纯文本：
  - 展示该事件关联的全部待办，支持一键勾选状态、点击任意待办行内展开/弹 Sheet 编辑标题、描述、优先级（高/中/低）、截止时间 `due_at` 与提醒时间 `remind_at`；
  - 底部提供「+ 添加关联待办」行内快捷输入栏，回车即调 `POST /api/v1/todos`（带 `event_id`）。
- **底部照片画廊与音频附件区**：
  - **照片画廊**：支持点击看原图、点击「+ 追加图片」（`POST /api/v1/events/{id}/images`）、删除单图（`DELETE /api/v1/events/{id}/images/{imgId}`）、**长按拖拽调整顺序**（松手后调 `PATCH /api/v1/events/{id}/images/reorder` 传入最新 `image_ids` 数组）。
  - **音频附件**：支持内联播放、下载/系统外部分享、点击「+ 录音/选音频追加」（`POST /api/v1/events/{id}/audios`）、删除单条音频（`DELETE /api/v1/events/{id}/audios/{audioId}`）。
- **触发 / 重跑 AI 分析弹窗**：
  - 对原样保存事件或已分析事件均可唤起，支持选择具体模型 `provider_id` 与待办合并策略：`replace_uncompleted`（替换未完成的 AI 待办，保留手工与已完成待办）或 `append`（仅追加新识别待办），调 `POST /api/v1/events/{id}/analyze`。
- **删除事件确认**：勾选框「同时删除关联的 N 条待办」（对应查询参数 `delete_todos=true|false`），避免误删重要任务。

---

### 3.6 待办中心与原生本地到期提醒

#### 待办视图体系

- 顶部横向分段/胶囊视图，直接映射 `GET /api/v1/todos?view=...`：
  - **今日**（`today`，基于用户 `timezone` 判定）
  - **即将到期**（`upcoming`）
  - **已逾期**（`overdue`，当数量 > 0 时带 `--red` 数字角标）
  - **全部**（`all`）
  - **已完成**（`completed`）
- 列表行规范：左侧圆角勾选框（`20dp` 可视框 + `44dp` 点击热区）+ 优先级圆点（高红/中琥珀/低灰）+ 待办标题与到期/提醒时间（逾期标红）+ **右侧来源事件微缩图（`32×32dp`）或来源事件徽章**（点击直接跳 `events/{eventId}` 溯源）。
- 支持快速创建独立待办（支持快捷时间芯片：今天 18:00、明天 09:00、自定义日期时间；选择截止时间时可一键勾选“同时设置提醒”或选择提前 15 分钟/1 小时提醒，对应写入 `due_at` 与 `remind_at`）。

#### 增量同步与本地精准提醒机制

```mermaid
flowchart LR
    Trigger["同步触发点\n1. App 切前台 / 登录后\n2. 待办 CRUD 变更后\n3. 后台周期任务 (每 1~4 小时)\n4. SSE 收到 event.ai_completed"] --> SyncDelta["增量拉取\nGET /api/v1/todos?updated_since={cursor}"]
    SyncDelta --> MergeDB["更新本地 Room / RDB\n处理新增 / 修改 / deleted_at 软删"]
    MergeDB --> FetchRem["拉取提醒窗口\nGET /api/v1/todos/reminders?within_hours=168"]
    FetchRem --> Diff["与本地已调度提醒表 Diff\n新增 / 更新时间 / 取消已完成或已删"]
    Diff --> AndroidAlarm["Android: AlarmManager\nsetExactAndAllowWhileIdle"]
    Diff --> HarmonyRem["HarmonyOS: reminderAgentManager\npublishReminder (代理提醒)"]
```

- **增量游标策略**：保存服务端返回的 `TodoListResponse.server_time` 作为下次请求的 `updated_since`（使用服务端时间而非手机本地时钟，避免设备时钟偏移漏拉数据）；首次同步不传 `updated_since` 做全量快照。
- **提醒过滤与去重**：仅针对 `deleted_at == null && status in (pending, in_progress) && remind_at != null && remind_at > now` 的待办调度未来 7 天（`within_hours=168`）内的系统提醒；对已过期但在 30 分钟内刚错过（如手机关机开机后）的提醒，合并展示一条“您有 N 条待办提醒已到达”汇总通知，不轰炸通知栏。
- **提醒交互与快捷操作**：
  - 点击通知主体：通过 `flytodo://todo/{todoId}` 直达对应待办（若该待办关联 `event_id`，同时展示“查看原事件”一键入口）。
  - 通知栏快捷动作按钮（Action）：
    1. **「✓ 标记完成」**：后台直接调 `PATCH /api/v1/todos/{id}` (`status="done"`) 并取消该通知（断网时写入待同步队列）；
    2. **「延后 15 分钟」**：本地顺延提醒并异步调 `PATCH /api/v1/todos/{id}` 更新 `remind_at`。

---

### 3.7 离线草稿队列与弱网幂等上传

#### 本地草稿数据模型（Room / RDB 统一表结构 `draft_events`）

| 字段 | 类型 | 说明 |
| :--- | :--- | :--- |
| `draft_id` | `TEXT PK` | 本地草稿 UUID |
| `profile_id` | `TEXT NOT NULL` | 所属服务器与账户 Profile ID（隔离多环境） |
| `client_request_id` | `TEXT UNIQUE NOT NULL` | 提交后端的幂等键（UUID v4，重试全程保持不变） |
| `book_id` | `TEXT` | 目标事件簿 ID |
| `title` | `TEXT` | 可选标题 |
| `note` | `TEXT` | 事件正文/简介 |
| `save_mode` | `TEXT` | `ai` / `raw` |
| `provider_id` | `TEXT` | 可选指定模型 ID |
| `tag_ids_json` | `TEXT` | JSON 数组字符串 |
| `new_tags_json` | `TEXT` | JSON 数组字符串 |
| `source` | `TEXT` | `android_app` / `android_share` / `harmony_app` / `harmony_share` |
| `attachments_json` | `TEXT` | JSON 数组：沙箱绝对/相对路径、类型（`image`/`audio`）、文件名、MIME、大小、排序 |
| `status` | `TEXT` | `LOCAL_DRAFT` / `QUEUED` / `UPLOADING` / `FAILED_RETRYABLE` / `FAILED_FATAL` / `SYNCED` |
| `retry_count` | `INTEGER` | 已重试次数 |
| `last_error` | `TEXT` | 最近一次失败原因（展示在草稿箱） |
| `created_at` / `updated_at` | `INTEGER` | 毫秒时间戳 |

#### 幂等与容错状态机

```mermaid
stateDiagram-v2
    [*] --> LOCAL_DRAFT: 用户点取消并「存为草稿」
    [*] --> QUEUED: 用户点击「保存」/ 系统分享直传
    LOCAL_DRAFT --> QUEUED: 草稿箱点击「立即上传」或编辑提交
    QUEUED --> UPLOADING: 队列调度器拿到执行权
    UPLOADING --> SYNCED: HTTP 201 成功 (或命中幂等返回已有事件)
    UPLOADING --> FAILED_RETRYABLE: 断网 / 超时 / 5xx / DNS 失败
    UPLOADING --> FAILED_FATAL: HTTP 400 / 403 / 413 (文件超限或权限变更)
    FAILED_RETRYABLE --> QUEUED: 网络恢复 / 指数退避到期 / App 切前台
    FAILED_FATAL --> LOCAL_DRAFT: 用户在草稿箱编辑修正后重发
    SYNCED --> [*]: 清理沙箱媒体文件并移除草稿记录
```

- **幂等防重保证**：一期后端 `POST /api/v1/events` 已实现基于 `(created_by, client_request_id)` 的双重幂等检查（前置查询 + `IntegrityError` 捕获回查）。即便客户端在“服务器已落库但响应包因电梯断网丢失”的极端场景下触发重试，只要沿用同一个 `client_request_id`，后端会直接返回已创建的那条 `EventItem`，**绝对不会产生重复事件与重复扣费的 AI 解析**。
- **沙箱文件生命周期**：所有待传图片/录音均拷贝至 `{appFilesDir}/drafts/{draft_id}/`；仅在草稿进入 `SYNCED` 或被用户显式删除后，异步清理该子目录；App 启动时执行孤儿目录巡检（删除无对应数据库记录且超过 24 小时的残留目录）。

---

## 4. 双端原生视觉与交互规范

### 4.1 双端差异化视觉风格定位

双端共享同一套信息架构、克制留白节奏与三态主题能力（浅色 / 深色 / 跟随系统），但在表面材质、光影层次与底部导航形态上深度匹配各自平台的原生美学：

| 视觉维度 | Android 端：**Material 3 极简清晰风** | HarmonyOS 6 / NEXT 端：**对齐 Flymby 真实鸿蒙 HDS 沉浸光感** |
| :--- | :--- | :--- |
| **整体气质** | 极简大气、高对比清晰、克制留白（与 Web 端 `theme.css` 高度一脉相承） | 对齐真实华为 HarmonyOS 6 手机与 Flymby 鸿蒙端：纯净克制、实色阅读卡 + 悬浮中性光学玻璃交互层，绝不堆砌彩色极光背景雾与青蓝霓虹渐变 |
| **画布与内容卡片** | 浅灰 `#F5F6F8` / 深石墨 `#0B0D11` 画布 + 实色卡片 `#FFFFFF` / `#14171E` + `1px` `--line` 描边 | **纯净中性画布（浅 `#F3F3F3` / 深纯黑 OLED `#000000`）+ 实色 `20vp` 连续圆角卡片（浅 `#FFFFFF` / 深 `#1A1A1A`）**，对齐 Flymby `color.json`（`color_page_bg` / `color_bg`），保障长列表与 Markdown 笔记最高可读性 |
| **品牌强调色** | `--accent-blue` (`#2563EB` / `#60A5FA`) | **鸿蒙官方宇宙蓝 `color_brand: #0A59F7`**（深色高亮文本 `#5291FF`，辅助浅容器 `#EBF0F9` / `#08255E`），纯净实色，无渐变光晕 |
| **顶栏与安全区** | 边缘到边缘 `enableEdgeToEdge`，实色画布与清晰顶栏分区 | 复用 Flymby **`HdsNavigationUtil` + `ImmersiveNavPage`**（`HdsNavigation` / `HdsNavDestination` + `ScrollEffectType.IMMERSIVE_GRADIENT_BLUR` `0→56vp` + `ignoreLayoutSafeArea([TOP, BOTTOM])`），无硬底线，右上角使用系统规范圆形菜单钮（`comp_background_tertiary`） |
| **沉浸光感材质聚焦层** | 标准 Material 3 Surface 层级与涟漪反馈 | **中性无色物理光学玻璃（`HdsMaterialCompat` `IMMERSIVE` / `uiMaterial.ImmersiveMaterial`）仅用于悬浮交互层**：底部 `HdsTabs` 悬浮胶囊、右侧 `HdsMiniBarButton` 圆形 `+` 及弹出的三项快记子钮、`FlyPopupMenu` 下拉菜单与 `DetailBottomSheet` 半模态，并原生遵循鸿蒙 6 系统三档光感强度（强 / 均衡 / 弱）与中性“光随指动”反馈 |
| **底部导航与 `+` 交互** | 底部全宽极简 3 等分 `NavigationBar` + 右下角 `56dp` 圆角方 `FAB`（点击向上展开 Speed-Dial：笔 / 相机 / 麦克风） | 底部 **`HdsTabs` 悬浮胶囊 3-Tab（`barOverlap(true)` + `barFloatingStyle`）+ 右侧复用 Flymby `HdsMiniBarButton` 独立圆形光学玻璃 `+`**（点击旋为 `×` 并向上弹出「笔 / 相机 / 麦克风」三项光学玻璃快记按钮；「我的」页自动隐藏 `+` 并居中胶囊） |

> **真实鸿蒙沉浸光感克制原则**：在真实 HarmonyOS 6 手机（及 Flymby 鸿蒙版）中，“沉浸光感”是**中性无色的物理光学玻璃与空间悬浮层级**，而不是把整页背景涂成青蓝渐变或把阅读卡片做成浑浊半透明。内容区保持纯净实色高对比，光感材质集中在随滚动透色的悬浮胶囊、独立 `+` 按钮、顶栏与半模态，在 API 21/22 设备上通过 `HdsMiniBarButton` / `HdsTabs` 自动平滑降级至 `BlurStyle.Regular` / `COMPONENT_THIN`。

### 4.2 色值 Tokens（与 `theme.css` 100% 对齐 + 鸿蒙光感扩展 Token）

双端严禁在业务组件中硬编码十六进制色值，统一通过语义 Token 层映射，基础语义色 100% 对齐 `docker/frontend/app/assets/css/theme.css`：

| CSS Token (`theme.css`) | Light 浅色值 | Dark 深色值 | 语义用途 | Android Compose (`FlyTodoColors`) | HarmonyOS 资源名 (`color.json`) |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `--bg-canvas` | `#F5F6F8` | `#0B0D11` | 页面底层画布背景 | `bgCanvas` | `$r('app.color.bg_canvas')` |
| `--bg-surface` | `#FFFFFF` | `#14171E` | 卡片、底栏、弹窗表面色 | `bgSurface` | `$r('app.color.bg_surface')` |
| `--bg-subtle` | `#F7F8FA` | `#101319` | 输入框、归档卡片、胶囊底色 | `bgSubtle` | `$r('app.color.bg_subtle')` |
| `--bg-hover` | `#F1F3F6` | `#1C202A` | 按压反馈态 / 列表选中态 | `bgPressed` | `$r('app.color.bg_hover')` |
| `--line` | `#E8EBEF` | `#232834` | 常规细分割线 / 卡片描边 | `line` | `$r('app.color.line')` |
| `--line-strong` | `#D6DCE4` | `#323846` | 强调边框 / 按钮外框 | `lineStrong` | `$r('app.color.line_strong')` |
| `--ink-1` | `#111827` | `#F3F4F6` | 主标题与正文主文字 | `ink1` | `$r('app.color.ink_1')` |
| `--ink-2` | `#4B5563` | `#A1A9B8` | 次要正文、摘要与副标签 | `ink2` | `$r('app.color.ink_2')` |
| `--ink-3` | `#8C95A4` | `#6B7280` | 辅助时间、占位提示文字 | `ink3` | `$r('app.color.ink_3')` |
| `--btn-bg` | `#18181B` | `#F3F4F6` | 主按钮 / `+` 快记强调底色 | `btnBg` | `$r('app.color.btn_bg')` |
| `--btn-ink` | `#FFFFFF` | `#111827` | 主按钮文字与图标色 | `btnInk` | `$r('app.color.btn_ink')` |
| `--accent-blue` | `#2563EB` | `#60A5FA` | 品牌强调蓝、AI 态、标签激活 | `accentBlue` | `$r('app.color.accent_blue')` |
| `--accent-blue-soft` | `#EFF6FF` | `#243B82F6` (`rgba(59,130,246,0.14)`) | AI 徽章底色 / 聚焦光晕 | `accentBlueSoft` | `$r('app.color.accent_blue_soft')` |
| `--accent-blue-border` | `#BFDBFE` | `#5260A5FA` (`rgba(96,165,250,0.32)`) | 选中态胶囊描边 | `accentBlueBorder` | `$r('app.color.accent_blue_border')` |
| `--summary-bar` | `#DBEAFE` | `#5960A5FA` (`rgba(96,165,250,0.35)`) | AI 摘要左侧 2dp 竖线 | `summaryBar` | `$r('app.color.summary_bar')` |
| `--green` / `--green-soft` | `#16A34A` / `#F0FDF4` | `#4ADE80` / `#2422C55E` | 成功态 / 已完成 / 在线连通 | `green` / `greenSoft` | `$r('app.color.green')` / `green_soft` |
| `--amber` / `--amber-soft` | `#D97706` / `#FFFBEB` | `#FBBF24` / `#24F59E0B` | 中优先级 / 警告 / 等待重试 | `amber` / `amberSoft` | `$r('app.color.amber')` / `amber_soft` |
| `--red` / `--red-soft` | `#DC2626` / `#FEF2F2` | `#F87171` / `#24EF4444` | 高优先级 / 逾期 / 危险操作 | `red` / `redSoft` | `$r('app.color.red')` / `red_soft` |
| `--chk-border` | `#CBD5E1` | `#4B5563` | 未勾选待办复选框边框 | `chkBorder` | `$r('app.color.chk_border')` |
| `--avatar-bg` | `#E5E7EB` | `#262C38` | 默认头像占位底色 | `avatarBg` | `$r('app.color.avatar_bg')` |
| `--backdrop` | `#70111827` (`rgba(17,24,39,0.44)`) | `#AD000000` (`rgba(0,0,0,0.68)`) | 弹窗/Sheet 背景蒙层 | `backdrop` | `$r('app.color.backdrop')` |

#### HarmonyOS 6 / Flymby 同源色板与沉浸光感 Token（对齐 `flymby/common/src/main/resources/{base,dark}/element/color.json`）

| 鸿蒙资源名 (`color.json`) | Light 浅色值 | Dark 深色值 | 语义用途与复用组件 |
| :--- | :--- | :--- | :--- |
| `color_page_bg` | `#F3F3F3` | `#000000` | 页面纯净中性底色（深色纯黑 OLED，无彩色背景雾） |
| `color_bg` | `#FFFFFF` | `#1A1A1A` | 事件卡片、待办分组卡、设置卡片实色表面（连续 `20vp` 圆角） |
| `color_brand` | `#0A59F7` | `#0A59F7`（高亮文字 `#5291FF`） | 鸿蒙宇宙蓝主操作、选中 Tab 图标、`+` 图标、开关与勾选框 |
| `color_brand_container` / `color_on_brand_container` | `#EBF0F9` / `#0C378D` | `#08255E` / `#A6BFF2` | AI 标签胶囊、激活筛选胶囊底色与文字色 |
| `color_text_primary` / `secondary` / `tertiary` | `#0B1220` / `#3A4756` / `#6B7785` | `#E5EAF0` / `#B6C0CD` / `#8892A6` | 主标题、次正文、辅助时间戳色阶 |
| `media_store_segment_bg` / `_selected_bg` | `#10000000` / `#F2FFFFFF` | `#22FFFFFF` / `#F2F2F2` | 复用 Flymby `FlySegmentedSelector`（`CapsuleSegmentButtonV2`）胶囊分段器 |
| `popup_menu_panel_glass_tint` / `_border` | `#D9FFFFFF` / `#660B1220` | `#B3282828` / `#59FFFFFF` | 复用 Flymby `FlyPopupMenu` 事件簿切换与操作浮层 |
| `fly_button_bg` / `_border` / `_shadow` | `#F7F7F7` / `#E1E1E1` / `#0D0B0B0B` | `#1A1A1A` / `#232323` / `#40000000` | `HdsMiniBarButton` / `FlyHdsButton` 在 API 21/22 下的降级胶囊外观（API 23+ 由系统 `IMMERSIVE` 光学材质托管） |

> **三态主题切换**：默认 `SYSTEM`（跟随系统深浅色），用户可在「我的 → 外观主题」切换为 `LIGHT` 或 `DARK`，持久化至本地配置并同步更新状态栏与导航栏亮暗图标（Android `enableEdgeToEdge`；鸿蒙 `windowClass.setWindowSystemBarProperties`）。

### 4.3 字号阶梯（适配移动端可读性）

Web 端桌面基准为 `13px`，移动端按人眼阅读距离适当放大 `1~2pt`，保持清晰的视觉层级：

| 层级名称 | 字号 (Android `sp` / 鸿蒙 `fp`) | 字重 | 行高 | 典型应用 |
| :--- | :--- | :--- | :--- | :--- |
| `Display / NoteTitle` | `22` | `SemiBold (600)` | `30` | 笔记式事件详情无框大标题、事件簿头部标题 |
| `PageTitle` | `18` | `SemiBold (600)` | `25` | 顶部导航栏页面标题、Sheet 标题 |
| `CardTitle` | `16` | `SemiBold (600)` | `22` | 事件流卡片标题、事件簿名称 |
| `Body` | `15` | `Regular (400)` | `23` | 事件正文、待办标题、大输入框文字 |
| `BodySecondary` | `13.5` | `Regular (400)` | `21` | AI 摘要摘录、事件簿简介、待办补充描述 |
| `Caption / Chip` | `12` | `Medium (500)` | `16` | 标签胶囊、状态徽章、到期时间、底部 Tab 标签 |
| `Micro / Mono` | `11` | `Medium (500)` | `14` | 图片序号角标、文件大小、音频时长（等宽数字 `tabular-nums`） |

### 4.4 间距、圆角、底部导航参数与触控热区规范

- **页面安全留白**：左右标准页边距 `16dp/vp`；事件流卡片纵向间距 `12dp/vp`；卡片内部 Padding `16dp/vp`；内容区块内部元素间距 `10~12dp/vp`。
- **双端圆角阶梯**：
  - **公共小组件**：`radiusSm = 6dp/vp`（微控件、分段按钮内项）、`radiusMd = 8dp/vp`（常规按钮、输入框、多图网格子图）、`radiusLg = 12dp/vp`（独立区块、封面缩略图、音频播放器条）、`radiusPill = 999dp/vp`（标签胶囊、状态徽章）。
  - **Android 极简清晰圆角**：事件卡片 `radiusCard = 14dp`（对齐 Web `.event-block` 14px）、右下悬浮圆角方 FAB `radiusFab = 16dp`（尺寸 `56×56dp`）、Bottom Sheet 顶部圆角 `radiusSheet = 20dp`。
  - **HarmonyOS NEXT 连续大圆角**：事件卡片 `radiusCard = 20vp`（配合柔影与 1px 顶部高光边）、半模态毛玻璃 Sheet `radiusSheet = 24vp`、底部悬浮毛玻璃胶囊 3-Tab 栏与独立圆形 `+` 按钮 `radiusCapsule = 28vp+`（全胶囊/正圆，`height = 56~60vp`）。
- **底部悬浮导航安全避让**：
  - Android 端列表底部预留 `88dp` 额外滚动余量（防右下 `56dp` FAB 遮挡最后一条卡片的操作按钮）；
  - HarmonyOS NEXT 端列表穿透延展至底部安全区（用于呈现底部毛玻璃实时透色），但列表 `List` / `Scroll` 末尾须配置 `contentEndOffset = 96vp + bottomSafeArea`，确保最后一条卡片可完整滑出至悬浮胶囊之上。
- **触控热区铁律**：所有可点击图标、复选框、标签删除 `×`、卡片右上角操作按钮，即使视觉尺寸为 `18~24dp`，**最小响应热区必须 ≥ `44×44dp/vp`**（推荐 `48×48dp/vp`），避免拇指误触。

### 4.5 骨架屏与触觉反馈（Haptic）规范

- **骨架屏（Skeleton）**：待办主页、事件流首次加载采用与真实卡片同结构的浅灰脉冲占位条（Light `#ECEFF3` -> `#F5F7FA`；Dark `#1A1E27` -> `#232936`），禁止使用阻断式全屏菊花弹窗；二次进入优先渲染本地数据库缓存（Stale-While-Revalidate），无闪烁过渡。
- **触觉反馈矩阵**：

| 交互事件 | 反馈强度 | Android 实现 | HarmonyOS NEXT 实现 |
| :--- | :--- | :--- | :--- |
| 勾选/取消待办完成 | 轻脆确认 | `HapticFeedbackConstants.CONFIRM` / `TextHandleMove` | `vibrator.startVibration({ type: 'preset', effectId: 'haptic.effect.soft' })` |
| 事件卡片「✓ 搞定归档」成功 | 温和双震/确认 | `HapticFeedbackConstants.CONFIRM` | `haptic.effect.click` |
| 长按开始录音 / 长按拖拽排序 | 中等起手反馈 | `HapticFeedbackConstants.LONG_PRESS` | `haptic.effect.hard` |
| 校验失败 / 越界拒绝 | 短促警示 | `HapticFeedbackConstants.REJECT` | `haptic.effect.sharp` |

---

## 5. Android 原生技术架构 (`android/`)

### 5.1 技术栈与依赖基线

| 能力领域 | 推荐选型 | 选型依据与关键配置 |
| :--- | :--- | :--- |
| **语言与并发** | Kotlin 2.0+ / Coroutines + `StateFlow` | 协程结构化并发，统一单向数据流（UDF / MVI-lite） |
| **UI 框架** | Jetpack Compose + Material 3 + Navigation Compose (Type-Safe Routes) | 声明式 UI 与 `FlyTodoTheme` 自定义 `CompositionLocal` 完美契合 |
| **依赖注入** | Hilt (`hilt-android`, `hilt-work`) | 标准化管理 Singleton 网络/数据库与 `CoroutineWorker` 注入 |
| **网络通信** | Retrofit 2 + OkHttp 4 + `kotlinx.serialization` + OkHttp SSE (`okhttp-sse`) | 动态 BaseUrl 切换、Multipart 进度监听、SSE 原生事件流解析 |
| **图片加载** | Coil 3 (`coil-compose`, `coil-network-okhttp`) | 共享 OkHttpClient，便于统一做短期签名过期自动鉴权兜底与缓存 Key 归一化 |
| **本地持久化** | Room 2.6+ (SQLite) + Jetpack DataStore (Proto/Preferences) + Android Keystore (`EncryptedSharedPreferences` / Tink) | Room 存业务缓存与离线草稿；DataStore 存主题与当前 Profile ID；Keystore 加密存储 Opaque Token |
| **后台任务** | WorkManager (`HiltWorker`, `NetworkType.CONNECTED`) | 可靠执行离线草稿指数退避续传、定期待办增量同步与提醒刷新 |
| **本地到期提醒** | `AlarmManager` + `NotificationManagerCompat` | 精准定点触发本地通知；支持通知栏 Action 广播处理 |
| **相机与录音** | CameraX (`camera-core`, `camera-camera2`, `camera-lifecycle`) + `MediaRecorder` (`MPEG_4` + `AAC`) | 内嵌轻量拍照体验；录制标准 `.m4a` 音频 |
| **Markdown 渲染** | 轻量原生 `FlyMarkdownView`（基于 `AnnotatedString` + 块级解析） | 统一渲染 AI 总结与关键信息（标题、键值列表、行内代码胶囊、表格）及用户手动输入的 Markdown 笔记，双主题自动适配 |
| **音频播放** | Media3 (`media3-exoplayer`) | 稳定支持网络签名音频流、Seek 进度与 AudioFocus 托管 |

### 5.2 工程模块划分（Multi-Module Gradle）

```text
android/
├── build-logic/                        # Convention Plugins（统一 Kotlin/Compose/Hilt 配置）
├── app/                                # 应用壳工程：MainActivity、ShareReceiveActivity、Application、导航宿主、DI 组装
├── core/
│   ├── model/                          # 纯 Kotlin 领域模型（EventItem、TodoItem、EventBookItem、ServerProfile、DraftEvent）
│   ├── designsystem/                   # FlyTodoTheme、FlyTodoColors（Light/Dark）、Typography、通用原子组件（TagChip、EventCard、AudioPill）
│   ├── network/                        # FlyTodoApi、DynamicBaseUrlInterceptor、AuthInterceptor、SseClient、MediaFallbackInterceptor
│   ├── database/                       # FlyTodoDatabase (Room)、DAOs（BookDao、EventDao、TodoDao、DraftDao、ReminderDao）
│   ├── datastore/                      # ServerProfileStore、SecureTokenStore（Keystore 加密）、UserPreferences
│   └── media/                          # SandboxFileManager、ImageCompressor、M4aAudioRecorder、AudioPlaybackController
└── feature/
    ├── server-auth/                    # 服务器连接探测页、多环境管理、登录/邀请码注册页
    ├── todos/                          # 待办主页、待办编辑器、TodoReminderScheduler、TodoAlarmReceiver、ReminderSyncWorker
    ├── books/                          # 事件簿主页、事件簿封面墙、事件簿表单与标签管理
    ├── events/                         # 笔记式事件详情与全量编辑页、高清原图查看器
    ├── composer/                       # 一体化大输入框记录器、拍照/相册/录音/剪贴板集成、DraftUploadWorker
    ├── share/                          # 系统分享半屏 Bottom Sheet UI 与 URI 安全转存逻辑
    └── settings/                       # 「我的」、离线草稿箱、主题/提醒/账户与设备会话管理
```

### 5.3 核心类与关键机制设计

1. **`DynamicBaseUrlInterceptor` & `AuthHeaderInterceptor`**：
   - 由于支持用户随时切换多个自建服务器，Retrofit 初始化时使用占位主机（如 `https://flytodo.local/`），每次请求由 `DynamicBaseUrlInterceptor` 从当前激活的 `ServerProfile` 动态替换 `scheme`/`host`/`port`（支持子路径反代，如 `https://nas.example.com/flytodo`）。
   - `AuthHeaderInterceptor` 自动注入 `Authorization: Bearer <token>`；若非登录接口收到 `HTTP 401`，发送全局 `SessionExpiredEvent` 引导重新认证（草稿队列暂停上传但不删除草稿）。
2. **`DraftUploadWorker(CoroutineWorker)`**：
   - 约束条件：`Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()`，回退策略 `BackoffPolicy.EXPONENTIAL`（初始 30s）。
   - 单次运行按 `created_at ASC` 逐条读取当前激活 `profile_id` 下状态为 `QUEUED`/`FAILED_RETRYABLE` 的草稿，拼装 `MultipartBody`（携带 `client_request_id`、`images[]`、`audios[]`）提交 `POST /api/v1/events`。
   - 为避免多个分享并发触发重复执行，使用 `WorkManager.enqueueUniqueWork("flytodo_draft_upload", ExistingWorkPolicy.APPEND_OR_REPLACE, request)` 串行化队列消费。
3. **`TodoReminderScheduler` & `TodoAlarmReceiver`**：
   - 维护 Room 表 `scheduled_reminders(todo_id PK, request_code INT, trigger_at_ms LONG, title TEXT, event_id TEXT)`。
   - **Android 12+ 精准闹钟兼容**：调用 `alarmManager.canScheduleExactAlarms()`；已授权时调用 `setExactAndAllowWhileIdle(RTC_WAKEUP, ...)`，未授权时优雅降级为 `setAndAllowWhileIdle` 并在「设置 → 提醒自检」中提供一键跳转 `ACTION_REQUEST_SCHEDULE_EXACT_ALARM` 引导。
   - 注册 `BootCompletedReceiver`（监听 `BOOT_COMPLETED`、`TIME_SET`、`TIMEZONE_CHANGED`），手机重启或跨时区后从本地 `scheduled_reminders` 自动重建全部未来闹钟。
4. **`ShareReceiveActivity`（半屏透明接收载体）**：
   - 使用 `Theme.FlyTodo.TranslucentSheet`（`windowIsTranslucent = true`、`windowBackground = @android:color/transparent`），`launchMode = "singleTask"` 或 `"standard"` + `excludeFromRecents = true`（不污染最近任务栈）。
   - 解析 `Intent.ACTION_SEND` / `Intent.ACTION_SEND_MULTIPLE` 中的 `EXTRA_STREAM`（兼容 `IntentCompat.getParcelableExtra` / `getParcelableArrayListExtra`）与 `EXTRA_TEXT`，在 `Dispatchers.IO` 将 `content://` 输入流复制到 `files/drafts/{draftId}/` 后立即渲染半屏 Compose `ModalBottomSheet`。

### 5.4 `AndroidManifest.xml` 关键配置片段

```xml
<!-- 核心权限清单（按最小必要原则申请） -->
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<uses-permission android:name="android.permission.CAMERA" />
<uses-permission android:name="android.permission.RECORD_AUDIO" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
<uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM" />
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
<uses-permission android:name="android.permission.VIBRATE" />
<!-- 仅支持用户从外部文件管理器选择非照片音频或保存原图到相册（Android 10+ 用 MediaStore 无需 WRITE 权限） -->
<uses-feature android:name="android.hardware.camera" android:required="false" />

<application
    android:name=".FlyTodoApplication"
    android:usesCleartextTraffic="true"
    android:networkSecurityConfig="@xml/network_security_config">
    <!-- 说明：私有化自建 NAS 常见局域网 HTTP，network_security_config 允许用户显式配置的局域网/自定义明文通信 -->

    <!-- 主入口 + Deep Link -->
    <activity
        android:name=".MainActivity"
        android:exported="true"
        android:launchMode="singleTop"
        android:windowSoftInputMode="adjustResize">
        <intent-filter>
            <action android:name="android.intent.action.MAIN" />
            <category android:name="android.intent.category.LAUNCHER" />
        </intent-filter>
        <intent-filter>
            <action android:name="android.intent.action.VIEW" />
            <category android:name="android.intent.category.DEFAULT" />
            <category android:name="android.intent.category.BROWSABLE" />
            <data android:scheme="flytodo" />
        </intent-filter>
    </activity>

    <!-- 系统分享半屏接收载体 -->
    <activity
        android:name=".share.ShareReceiveActivity"
        android:exported="true"
        android:excludeFromRecents="true"
        android:taskAffinity=""
        android:theme="@style/Theme.FlyTodo.TranslucentSheet"
        android:windowSoftInputMode="adjustResize">
        <!-- 单图 / 单音频 / 纯文本分享 -->
        <intent-filter>
            <action android:name="android.intent.action.SEND" />
            <category android:name="android.intent.category.DEFAULT" />
            <data android:mimeType="image/*" />
        </intent-filter>
        <intent-filter>
            <action android:name="android.intent.action.SEND" />
            <category android:name="android.intent.category.DEFAULT" />
            <data android:mimeType="audio/*" />
        </intent-filter>
        <intent-filter>
            <action android:name="android.intent.action.SEND" />
            <category android:name="android.intent.category.DEFAULT" />
            <data android:mimeType="text/plain" />
        </intent-filter>
        <!-- 多图 / 多音频分享 -->
        <intent-filter>
            <action android:name="android.intent.action.SEND_MULTIPLE" />
            <category android:name="android.intent.category.DEFAULT" />
            <data android:mimeType="image/*" />
        </intent-filter>
        <intent-filter>
            <action android:name="android.intent.action.SEND_MULTIPLE" />
            <category android:name="android.intent.category.DEFAULT" />
            <data android:mimeType="audio/*" />
        </intent-filter>
    </activity>

    <!-- 到期提醒触发与重启重建广播 -->
    <receiver android:name=".todos.reminder.TodoAlarmReceiver" android:exported="false" />
    <receiver android:name=".todos.reminder.TodoNotificationActionReceiver" android:exported="false" />
    <receiver android:name=".todos.reminder.BootCompletedReceiver" android:exported="true">
        <intent-filter>
            <action android:name="android.intent.action.BOOT_COMPLETED" />
            <action android:name="android.intent.action.TIME_SET" />
            <action android:name="android.intent.action.TIMEZONE_CHANGED" />
        </intent-filter>
    </receiver>
</application>
```

---

## 6. 纯血鸿蒙原生技术架构 (`harmonyos/` · 对齐并复用 Flymby 组件)

### 6.1 技术栈、官方 Kit 与 Flymby 已有组件复用清单（compatibleSdk 6.0.1(21) / targetSdk 26.0.0）

为保证视觉与体验 100% 贴合真实华为 HarmonyOS 6 手机并大幅降低重复造轮子成本，FlyTodo 鸿蒙端与现有 `flymby` 保持相同的 SDK 基线，并**直接复用 Flymby 已打磨稳定的 HDS 与基础组件模块**：

| 能力领域 | 官方 Kit / Flymby 复用模块 | 复用来源路径与在 FlyTodo 中的落地位置 |
| :--- | :--- | :--- |
| **开发语言与范式** | ArkTS（严格类型检查，零 `any`）+ ArkUI State Management V2 (`@ObservedV2` / `@Trace` / `@Local`) | 细粒度属性级响应式更新，长事件流与多图网格滚动更丝滑 |
| **沉浸导航与子页容器** | `@kit.UIDesignKit` (`HdsNavigation`, `HdsNavDestination`) + Flymby **`HdsNavigationUtil`** & **`ImmersiveNavPage`** | `flymby/main/src/main/ets/utils/HdsNavigationUtil.ets`、`view/ImmersiveNavPage.ets`、`utils/HdsMaterialCompat.ets` → 用于主导航与笔记详情/草稿箱/设置页的渐进模糊沉浸顶栏（`ScrollEffectType.IMMERSIVE_GRADIENT_BLUR`） |
| **底部悬浮胶囊 3-Tab** | `@kit.UIDesignKit` **`HdsTabs`** (`barOverlap(true)` + `barFloatingStyle` + `HdsMaterialCompat`) | 对齐 `flymby/main/src/main/ets/pages/Index.ets` (`buildMainTabs`) → API 23+ 自动呈现真实系统级 `IMMERSIVE` 光学玻璃胶囊，API 21/22 自动降级 `BlurStyle.COMPONENT_THIN` |
| **独立 `+` 按钮与三项快记子钮** | Flymby **`lib_hds_button` (`HdsMiniBarButton`)** & **`FlyHdsButton`** & **`FlyGlassCloseButton`** | `flymby/lib_hds_button`、`flymby/common/src/main/ets/view/FlyHdsButton.ets`、`FlyGlassButton/index.ets` → 用于右下角独立光学玻璃 `+` 按钮及展开后的「笔 / 相机 / 麦克风」三项快记弹出子钮 |
| **半模态与弹窗面板** | `@kit.ArkUI` (`openBindSheet` + `uiMaterial.ImmersiveMaterial`) + Flymby **`DetailBottomSheetController`** & **`FlyImmersiveGlassPanel`** | `flymby/main/src/main/ets/view/DetailBottomSheet.ets`、`common/src/main/ets/view/FlyImmersiveGlassPanel` → 用于系统分享半屏 Sheet、删除确认、重跑 AI 弹窗（API 26+ 原生 `ImmersiveMaterial`） |
| **分段切换 / 浮层菜单 / 设置行** | Flymby **`FlySegmentedSelector`**、`FlyPopupMenu`、`SettingGroupTitle`、`SettingSwitchItem`、`SettingSelectItem` | `flymby/common/src/main/ets/view/FlySegmentedSelector.ets`、`FlyPopupMenu`、`main/src/main/ets/view/Setting*.ets` → 用于「进行中/已归档」「今日/即将/全部」分段、事件簿下拉切换与「我的」设置页 |
| **图片缓存加载与高清原图查看** | Flymby **`lib_imageknife`** + **`lib_image_previewer`** | `flymby/lib_imageknife`、`flymby/lib_image_previewer` → 自定义归一化缓存 Key + 签名过期 Bearer 兜底加载，以及双指缩放高清原图灯箱 |
| **网络请求** | `@kit.RemoteCommunicationKit` (`rcp`) 为主，`@kit.NetworkKit` (`http` / `connection`) 为辅 | `rcp` 原生支持拦截器链（动态 BaseUrl、Token 注入、401 处理）、`MultipartForm` 上传与流式读取（用于 SSE） |
| **本地数据库与凭据安全** | `@kit.ArkData` (`relationalStore` RDB + `preferences`) + `@kit.AssetStoreKit` (`asset`) | RDB 存储业务缓存与离线草稿表（与 Android Room 表结构一致）；AssetStore 硬件级加密存 Opaque Token |
| **本地到期提醒** | `@kit.BackgroundTasksKit` (`reminderAgentManager`) + `@kit.NotificationKit` | 系统级后台代理提醒：App 被冻结或终止仍准点弹出并通过 `wantAgent` 拉起对应待办 |
| **拍照、相册多选与录音** | `@kit.CameraKit` (`cameraPicker.pick`) + `@kit.MediaLibraryKit` (`PhotoViewPicker`) + `@kit.MediaKit` (`AVRecorder` / `AVPlayer`) | Picker 模式零敏感图库权限过审快；`AVRecorder` 录 `.m4a`（AAC-LC）直传后端 |
| **系统分享接收** | `@kit.ShareKit` (`systemShare.getSharedData`) + `@kit.ArkData` (`uniformTypeDescriptor` UTD) | 遵循鸿蒙 UTD 规范接收微信、图库、文件管理的 1~9 张图片、音频与文本 |
| **Markdown 渲染** | ArkUI 块级组件 + `Text`/`Span` 结构化渲染器 (`FlyMarkdownView`) | 统一渲染 AI 结构化总结与关键信息（时间/地点/账号/邮箱等键值列表、等宽代码胶囊、表格）及手动 Markdown 笔记 |

### 6.2 工程目录划分（Stage 模型多模块 HAP / HSP / HAR）

```text
harmonyos/
├── AppScope/
│   ├── app.json5                       # bundleName、图标、版本号
│   └── resources/
│       ├── base/element/color.json     # 浅色主题全量语义 Token
│       └── dark/element/color.json     # 深色主题全量语义 Token（系统深浅自动切换）
├── entry/                              # 主 HAP 模块（EntryAbility + ShareReceiveAbility + 悬浮毛玻璃 MainShell）
│   └── src/main/
│       ├── module.json5                # 权限、EntryAbility、ShareReceiveAbility 及 skills 配置
│       └── ets/
│           ├── entryability/           # EntryAbility.ets（全屏沉浸窗口初始化、DeepLink 与 reminderAgent 跳转）
│           ├── shareability/           # ShareReceiveAbility.ets（轻量半屏毛玻璃分享接收载体）
│           └── pages/                  # Index.ets (NavPathStack 根宿主 + 悬浮毛玻璃 3-Tab 胶囊 + 独立光感 + 按钮)
├── common/                             # 公共基础层 HAR 模块
│   ├── model/                          # 领域接口与 DTO（严格对齐 schemas.py）
│   ├── designsystem/                   # ThemeManager（三态切换）、光感修饰器（GlassSurface、AmbientGlowHeader、SpecularBorder）、FloatingCapsuleTabBar、EventCard、AudioBar、TagPill
│   ├── network/                        # RcpClientFactory、AuthInterceptor、SseStreamClient、MediaAuthLoader
│   ├── database/                       # RdbManager、BookRepo、EventRepo、TodoRepo、DraftRepo、AssetTokenStore
│   └── media/                          # SandboxCopyUtil、M4aRecorderService、AudioPlayerService
└── features/                           # 业务特性层 HAR 模块
    ├── auth/                           # ServerConnectPage、AuthPage、多服务器切换
    ├── todos/                          # TodoTabView、TodoEditorSheet、HarmonyReminderManager
    ├── books/                          # BookTabView、BookWallPage、TagManageSheet
    ├── events/                         # EventDetailNotePage、ImageLightboxSheet
    ├── composer/                       # UnifiedComposerSheet、DraftUploadScheduler
    ├── share/                          # ShareBottomSheetContent（半屏接收 UI 与 UTD 附件解析）
    └── settings/                       # MeTabView、DraftBoxPage、SettingsPage
```

### 6.3 核心原生能力实现要点

1. **系统级代理提醒 (`HarmonyReminderManager`)**：
   - 调用 `reminderAgentManager.publishReminder(reminderRequest)` 注册 `ReminderRequestCalendar`（精确到年/月/日/时/分）：
     ```ts
     const req: reminderAgentManager.ReminderRequestCalendar = {
       reminderType: reminderAgentManager.ReminderType.REMINDER_TYPE_CALENDAR,
       dateTime: { year, month, day, hour, minute },
       title: todo.title,
       content: todo.eventTitle ? `来自事件：${todo.eventTitle}` : 'FlyTodo 待办到期提醒',
       slotType: notificationManager.SlotType.SOCIAL_COMMUNICATION,
       wantAgent: {
         pkgName: 'com.flytodo.harmony',
         abilityName: 'EntryAbility',
         parameters: { route: `flytodo://todo/${todo.id}` }
       },
       actionButton: [
         { title: '标记完成', type: reminderAgentManager.ActionButtonType.ACTION_BUTTON_TYPE_CLOSE },
         { title: '延后 15 分钟', type: reminderAgentManager.ActionButtonType.ACTION_BUTTON_TYPE_SNOOZE }
       ],
       snoozeTimes: 3,
       timeInterval: 15 * 60
     };
     ```
   - 鸿蒙系统对单个应用存在有效代理提醒数量配额（通常 30~50 条上限），因此 `HarmonyReminderManager` 按 `remind_at ASC` **滚动调度最近 30 条未完成提醒**，并在 RDB 表 `harmony_reminders(todo_id PK, reminder_id INT, remind_at_ms INT)` 中保存系统返回的 `reminderId`，每次待办完成/删除/改期时精准调用 `cancelReminder(reminderId)` 释放配额。
2. **系统分享接收 (`ShareReceiveAbility` + `systemShare.getSharedData`)**：
   - 在 `ShareReceiveAbility.onCreate(want)` / `onNewWant(want)` 中调用 `systemShare.getSharedData(want)` 遍历 `SharedRecord[]`：
     - 通过 `utd`（如 `general.image`、`general.audio`、`general.plain-text`）分类提取图片、音频与文本；
     - 对每条 `record.uri` 立即使用 `fileIo.openSync(uri, fileIo.OpenMode.READ_ONLY)` + `fileIo.copyFileSync(fd, sandboxTargetPath)` 转存至 `context.filesDir + '/drafts/' + draftId`（拷贝完立即 `closeSync` 释放句柄）；
   - 页面采用透明窗口背景 + 顶部 `24vp` 连续圆角实时毛玻璃半屏卡片（`.backgroundBlurStyle(BlurStyle.COMPONENT_THICK)` + 1px 顶部折射高光边）渲染，用户点击「保存」后写入 RDB 并触发 `DraftUploadScheduler` 后台上传，随后调用 `context.terminateSelf()` 平滑回到微信/图库。
3. **录音（M4A/AAC）**：
   - 使用 `media.createAVRecorder()`，配置 `audioSourceType: AUDIO_SOURCE_TYPE_MIC`、`audioCodec: MIME_AUDIO_AAC`、`fileFormat: CFT_MPEG_4A`（输出 `.m4a`）、`audioSampleRate: 44100`、`audioChannels: 1`、`audioBitrate: 64000`，写入沙箱文件 FD；同时开启定时器读取 `getAudioCapturerMaxAmplitude()` 驱动 UI 实时声波动画。
4. **真实鸿蒙 HDS 沉浸光感与 `+` 三项快记菜单实现（直接复用 Flymby 模式）**：
   - **① 顶部沉浸式渐进模糊导航 (`HdsNavigationUtil` + `ImmersiveNavPage`)**：
     - 根容器使用 `HdsNavigation` + `HdsNavigationUtil.buildImmersiveTitleBarOptions(...)`，二级页（笔记详情、草稿箱、设置）直接复用 `ImmersiveNavPage`；系统自动提供 `ScrollEffectType.IMMERSIVE_GRADIENT_BLUR`（`0vp -> 56vp`）、透明标题栏底色与圆形 `comp_background_tertiary` 菜单图标，内容列表用 `.ignoreLayoutSafeArea([LayoutSafeAreaType.SYSTEM], [LayoutSafeAreaEdge.TOP, LayoutSafeAreaEdge.BOTTOM])` 完整穿透安全区。
   - **② 底部原生 `HdsTabs` 悬浮胶囊 3-Tab + 复用 `lib_hds_button` (`HdsMiniBarButton`) 独立圆形 `+` 与三项快记菜单**：
     ```ts
     import { HdsTabs, HdsTabsController } from '@kit.UIDesignKit'
     import { HdsMiniBarButton, HdsButtonMaterialType, HdsButtonMaterialLevel } from 'hds_button'
     import { HdsMaterialCompat } from '../utils/HdsMaterialCompat'

     // 1. 主内容与 HdsTabs 悬浮胶囊（对齐 Flymby Index.ets buildMainTabs）
     Stack({ alignContent: Alignment.BottomEnd }) {
       HdsTabs({ index: this.currentTab, controller: this.tabsController }) {
         TabContent() { BookTabView() }.tabBar(this.tabItem(0, '事件簿', $r('sys.symbol.book')))
         TabContent() { TodoTabView() }.tabBar(this.tabItem(1, '待办', $r('sys.symbol.checkmark_circle')))
         TabContent() { MeTabView() }.tabBar(this.tabItem(2, '我的', $r('sys.symbol.person')))
       }
       .barPosition(BarPosition.End)
       .barOverlap(true) // 关键：让实色内容卡片滚经悬浮胶囊下方呈现真实光学折射
       .barFloatingStyle({
         barWidth: {
           smallWidth: this.currentTab === 2 ? 268 : 256,
           mediumWidth: 288,
           largeWidth: 320
         },
         barSideMargin: this.currentTab === 2 ? 0 : 16, // 「我的」页隐去 + 后自然居中
         barBottomMargin: this.bottomAvoidHeight + 12,
         systemMaterialEffect: HdsMaterialCompat.buildImmersiveSystemMaterialEffect()
       })
       .backgroundColor($r('app.color.color_page_bg')) // 浅 #F3F3F3 / 深 #000000

       // 2. 右侧独立光学玻璃圆形「+」按钮（直接复用 Flymby lib_hds_button，在「我的」页隐去）
       if (this.currentTab !== 2) {
         HdsMiniBarButton({
           barWidth: 52,
           barHeight: 52,
           iconResource: this.fabMenuOpen ? $r('sys.symbol.xmark') : $r('sys.symbol.plus'),
           iconSize: 24,
           iconColor: [this.fabMenuOpen ? $r('app.color.color_text_primary') : $r('app.color.color_brand')],
           materialType: HdsButtonMaterialType.IMMERSIVE,
           materialLevel: HdsButtonMaterialLevel.ADAPTIVE,
           onButtonClick: () => {
             this.getUIContext().animateTo({ duration: 220, curve: Curve.EaseOut }, () => {
               this.fabMenuOpen = !this.fabMenuOpen
             })
           }
         })
         .margin({ right: 8, bottom: this.bottomAvoidHeight + 4 })
       }

       // 3. 点击「+」向上弹出 3 项快记（✏️ 新建完整事件 / 📷 拍照或上传多图 / 🎙️ 录制音频）
       if (this.fabMenuOpen) {
         QuickCaptureMenuOverlay({
           onNewEvent: () => this.openComposer('note'),        // 笔：新建完整事件
           onPickOrShootPhotos: () => this.openComposer('camera'), // 相机：拍照/多图上传（最多 9 张）
           onRecordAudio: () => this.openComposer('audio'),    // 麦克风：立即录制 M4A 音频
           onDismiss: () => { this.fabMenuOpen = false }
         })
       }
     }
     ```
   - **③ 半模态分享面板与通用弹窗 (`DetailBottomSheetController` & `FlyImmersiveGlassPanel`)**：
     - 系统分享半屏接收与事件簿/模型选择 Sheet 直接复用 Flymby `DetailBottomSheetController`（API 26+ 自动注入 `new uiMaterial.ImmersiveMaterial()`，低于 API 26 由系统提供原生磨砂半模态，并自动测量内容高度自适应至 `66.66%` 上限）。
   - **④ 实色内容卡片规范**：
     - 事件卡片、待办分组卡片、设置分组卡片严格采用实色 `$r('app.color.color_bg')`（浅 `#FFFFFF` / 深 `#1A1A1A`）+ `borderRadius(20)`，**不叠加半透明模糊**，既保证华为手机原生高级感，又避免长列表滚动时多层离屏模糊导致的 GPU 发热掉帧。

### 6.4 `module.json5` 关键配置片段

```json5
{
  "module": {
    "name": "entry",
    "type": "entry",
    "requestPermissions": [
      { "name": "ohos.permission.INTERNET" },
      { "name": "ohos.permission.GET_NETWORK_INFO" },
      {
        "name": "ohos.permission.MICROPHONE",
        "reason": "$string:perm_microphone_reason",
        "usedScene": { "abilities": ["EntryAbility"], "when": "inuse" }
      },
      {
        "name": "ohos.permission.PUBLISH_AGENT_REMINDER",
        "reason": "$string:perm_reminder_reason",
        "usedScene": { "abilities": ["EntryAbility"], "when": "always" }
      }
    ],
    "abilities": [
      {
        "name": "EntryAbility",
        "srcEntry": "./ets/entryability/EntryAbility.ets",
        "exported": true,
        "launchType": "singleton",
        "skills": [
          {
            "entities": ["entity.system.home"],
            "actions": ["action.system.home"]
          },
          {
            "actions": ["ohos.want.action.viewData"],
            "uris": [{ "scheme": "flytodo" }]
          }
        ]
      },
      {
        "name": "ShareReceiveAbility",
        "srcEntry": "./ets/shareability/ShareReceiveAbility.ets",
        "exported": true,
        "launchType": "multiton",
        "removeMissionAfterTerminate": true,
        "label": "$string:share_to_flytodo_label",
        "icon": "$media:app_icon",
        "skills": [
          {
            "actions": [
              "ohos.want.action.sendData",
              "ohos.want.action.sendMultipleData"
            ],
            "uris": [
              { "scheme": "file", "utd": "general.image", "maxFileSupported": 9 },
              { "scheme": "file", "utd": "general.audio", "maxFileSupported": 5 },
              { "utd": "general.plain-text", "maxFileSupported": 1 }
            ]
          }
        ]
      }
    ]
  }
}
```

---

## 7. 媒体安全加载、缓存与后台同步策略

### 7.1 短期签名 URL 过期自动静默刷新与缓存归一化

后端 `GET /api/v1/images/{kind}/{target_id}/{variant}`（`kind ∈ {event, book, audio}`）具备**双轨鉴权特性**（详见 `docker/backend/app/routers/images.py`）：
- **路径 A**：短期 HMAC-SHA256 签名（`?exp={ts}&sig={hmac}`，默认 TTL `7200` 秒 = 2 小时）；
- **路径 B**：当签名缺失或已过期时，后端自动回退校验 `Authorization: Bearer <token>`（或 `?token=`）及事件簿访问权限！

基于后端这一精巧设计，双端统一采用**“稳定缓存 Key + 预检/401 自动 Bearer 兜底 + 后台静默续签”**三层策略：

1. **缓存 Key 归一化（防止签名刷新导致本地缓存全部击穿）**：
   - Coil 3（自定义 `Keyer`）与鸿蒙自定义图片缓存器在计算磁盘/内存缓存 Key 时，**剔除 `exp` 和 `sig` 查询参数**，统一归一化为 `{profileId}:{kind}:{target_id}:{variant}`（例如 `prof1:event:9f8a...:thumb`）。
   - 如此一来，即使 2 小时后重新拉取事件列表拿到了新的 `exp/sig`，已缓存到本地磁盘的缩略图和原图依然 100% 命中磁盘缓存，零流量重复下载。
2. **401/403 与预过期静默兜底（零白屏/裂图）**：
   - 当用户将 App 挂在后台超过 2 小时后再切回前台浏览原图或播放音频：
     - **前置预检**：媒体加载拦截器解析 URL 中的 `exp` 参数，若 `exp - now < 120s`，直接去除失效的 `exp` & `sig` 参数并附加 `Authorization: Bearer <token>` 请求后端；
     - **响应拦截兜底**：若因时钟偏差仍收到 `HTTP 401/403`，拦截器单次剥离 `exp/sig` 并携带 `Authorization: Bearer <token>` 立即重试（同时标记一个防抖事件，静默刷新该事件详情以更新签名 URL）；
     - 若带有效 Token 重试仍返回 `401`，则判定会话被远程吊销或过期，上抛 `SessionExpired` 引导用户重登。
3. **缓存配额与原图保护**：
   - 图片磁盘缓存上限 `250MB`（LRU 淘汰），缩略图与原图分离目录，用户可在「我的 → 存储与缓存」一键清理缩略图/媒体缓存（**清理缓存绝不触碰 `drafts/` 离线草稿目录**）。

### 7.2 SSE 前台订阅与退后台断开策略

后端 `GET /api/v1/events/stream` 提供轻量级 SSE 实时推送（每 25 秒发 `: keepalive` 注释心跳），事件类型已固化在 `ai_worker.py`：
- `connected`：建连确认
- `event.ai_processing`：`{ event_id, book_id, ai_status, provider_id, provider_name }`
- `event.ai_completed`：`{ event_id, book_id, ai_status, title, todo_count, tokens_used, duration_ms }`
- `event.ai_failed`：`{ event_id, book_id, ai_status, ai_error }`

#### 移动端省电与防丢消息生命周期策略

1. **前台建立，退后台 30 秒主动断开**：
   - App 进入前台（Android `ProcessLifecycleOwner.ON_START` / 鸿蒙 `onForeground`）且已登录时，建立单一全局 SSE 长连接（优先使用 Header `Authorization: Bearer <token>`，避免 Token 出现在代理日志 URL 中）。
   - App 退入后台（`ON_STOP` / `onBackground`）时启动 **30 秒延迟关闭计时器**：若 30 秒内切回前台则不断连；超过 30 秒则主动优雅断开 SSE，避免在后台无谓消耗电量与触发系统省电查杀。
2. **心跳看门狗与指数退避重连**：
   - 客户端维护 `45s` 读超时看门狗（大于服务端 25s keepalive）；超时或断网触发指数退避重连（`2s -> 4s -> 8s -> 16s -> 30s` 封顶），网络切换（Wi-Fi ↔ 5G）时立即重置退避并重连。
3. **重连补偿机制（防断线期间漏事件）**：
   - 每次切回前台或 SSE 重连成功后，自动检查本地缓存中是否存在 `ai_status IN ('pending', 'processing')` 的事件；若有，主动并发调用 `GET /api/v1/events/{id}` 拉取最新状态；若发现有新完成的 AI 事件，同步触发一次 `GET /api/v1/todos?updated_since=...` 将 AI 新拆解的待办纳入本地列表与提醒调度。

### 7.3 音频播放焦点与互斥管理

- **全局单一播放控制器 (`AudioPlaybackController`)**：
  - 全 App 同一时刻仅允许播放一条音频（无论是记录器内的录音试听、事件流卡片内的内联播放，还是事件详情页的附件播放）。播放音频 B 时自动停止音频 A 并归零其播放状态。
  - 状态统一暴露为响应式流：`PlaybackState(activeAudioId, isPlaying, isBuffering, positionMs, durationMs, error)`。
- **系统音频焦点协同**：
  - **Android**：播放前向 `AudioManager` 申请 `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` / `AUDIOFOCUS_GAIN`；监听 `AUDIOFOCUS_LOSS` 停止、`AUDIOFOCUS_LOSS_TRANSIENT`（如来电/微信语音）暂停并在 `AUDIOFOCUS_GAIN` 恢复；注册 `ACTION_AUDIO_BECOMING_NOISY` 广播，拔出耳机/断开蓝牙时自动暂停，防止公放社死。
  - **HarmonyOS NEXT**：向 `AVPlayer` 注册 `audioInterrupt` 事件监听；收到 `InterruptForceType.INTERRUPT_FORCE` + `INTERRUPT_HINT_PAUSE`（来电/闹钟/其他媒体抢占）时立即 `pause()` 并更新 UI 按钮状态；收到 `INTERRUPT_HINT_RESUME` 视场景恢复。
- **边播边存优化**：短音频（≤10MB）支持下载到应用临时缓存目录后本地播放，避免反复拖拽进度条消耗移动流量与触发签名过期。

---

## 8. 后端接口核对与零改动确认

### 8.1 现有 `/api/v1/*` 接口全量覆盖核对表

经逐行核对 `docker/backend/app/schemas.py`、`routers/system.py`、`routers/auth.py`、`routers/books.py`、`routers/events.py`、`routers/todos.py`、`routers/images.py`，**一期后端已 100% 覆盖二期移动端所有核心与扩展场景，无需改动任何现有后端接口即可立即启动双端开发**：

| 移动端业务场景 | 对应现有后端接口 | 关键契约字段核对（已落地确认） | 后端改动需求 |
| :--- | :--- | :--- | :--- |
| 服务器连通性与能力探测 | `GET /api/v1/system/info`<br>`GET /api/v1/system/health` | 返回 `app_name`, `version`, `initialized`, `has_default_llm`, `registration_mode`, `max_images_per_event`, `max_image_size_mb` | **零改动** |
| 移动端登录与邀请注册 | `POST /api/v1/auth/login`<br>`POST /api/v1/auth/register` | 已支持 `device_type: "android" \| "harmonyos"` 与 `device_name`，后端已自动按 `session_ttl_days_app = 90` 签发长会话 | **零改动** |
| 个人资料与多端设备管理 | `GET/PATCH /api/v1/auth/me`<br>`GET/DELETE /api/v1/auth/sessions[/{id}]`<br>`POST /api/v1/auth/logout` | 支持修改昵称/时区/密码、查看多端设备并远程吊销会话 | **零改动** |
| 事件簿列表、封面与删除策略 | `GET/POST /api/v1/books`<br>`GET/PATCH/DELETE /api/v1/books/{id}`<br>`POST/DELETE /api/v1/books/{id}/cover` | 返回 `is_default`, `cover_thumb_url`, `event_count`, **`note_count`**, `pending_todo_count`；删除支持 `move_to_default` / `cascade_delete` | **零改动** |
| 事件簿标签管理 | `GET/POST /api/v1/books/{id}/tags`<br>`PATCH/DELETE /api/v1/books/{id}/tags/{tag_id}` | 支持标签 CRUD、`is_ai_created` 标识与 `event_count` | **零改动** |
| 可用大模型下拉列表 | `GET /api/v1/system/llm-options` | 面向普通登录用户返回精简 `LlmProviderOption[]`（不含敏感 Key） | **零改动** |
| 一体化记录器 / 系统分享 / 离线幂等续传 | `POST /api/v1/events` (`multipart/form-data`) | 已支持 `book_id`, `title`, `note`, `save_mode`, **`entry_type` (`event\|note`)**, `provider_id`, `tag_ids`, `new_tags`, `source`, **`client_request_id` 幂等防重**, `images[]`(≤9), `audios[]`(≤5, 含 `.m4a`!) | **零改动** |
| 事件流 / 笔记汇总筛选与搜索 | `GET /api/v1/events` | 已支持 `book_id`, `tag_ids`(AND 筛选), `ai_status`, `save_mode`, **`entry_type=event\|note`**（默认 `event` 隔离笔记）, **`archived=active\|archived`**, `q`（已覆盖 `title`/`note`/`ai_brief`/`ai_summary`）, `page`, `page_size`；响应已含 **`ai_brief`、`entry_type`、`converted_to_note_at`** | **零改动** |
| 笔记式事件详情、全量编辑、一键转笔记与删除 | `GET/PATCH/DELETE /api/v1/events/{id}`<br>**`POST /api/v1/events/{id}/convert-to-note`** | `PATCH` 支持 `title`, `note`, **`ai_brief`**, `ai_summary`, `book_id`, `tag_ids`, `new_tags`, **`is_archived`**, **`archive_todos`**；**`convert-to-note`** 原子把待办写入正文 Markdown 并软删原待办；`DELETE` 支持 `delete_todos` 且自动清理 `event_tags` | **零改动** |
| 事件图片/音频增删与拖拽重排 | `POST /api/v1/events/{id}/images`<br>`PATCH /api/v1/events/{id}/images/reorder`<br>`DELETE /api/v1/events/{id}/images/{img_id}`<br>`POST/DELETE /api/v1/events/{id}/audios[/{aud_id}]` | 完整支持单图/单音频追加、删除与图片重排并返回最新 `EventItem` | **零改动** |
| 触发/重跑 AI 解析与 SSE 推送 | `POST /api/v1/events/{id}/analyze`<br>`GET /api/v1/events/stream` | 支持 `provider_id` + `strategy=append\|replace_uncompleted`；SSE 支持 Header Bearer 与 `?token=` | **零改动** |
| 图片与音频安全加载及兜底鉴权 | `GET /api/v1/images/{kind}/{target_id}/{variant}` | 已支持 `kind ∈ {event, book, audio}`，`variant ∈ {thumb, original}`，且签名失效时**原生支持 Bearer Token 自动兜底** | **零改动** |
| 待办多视图、增量同步与本地提醒窗口 | `GET/POST /api/v1/todos`<br>`GET/PATCH/DELETE /api/v1/todos/{id}`<br>`GET /api/v1/todos/reminders?within_hours=...` | `GET /todos` 已支持 `view`, `updated_since`(含软删记录), `server_time`；`PATCH` 支持 `clear_due_at`, `clear_remind_at`；`/reminders` 专供移动端提醒调度 | **零改动** |

### 8.2 二期可选的“锦上添花”轻量增量接口（非阻塞、向后兼容）

以下 2 个小接口**不阻塞二期首版发布**，可在双端核心功能上线后按需平滑追加至后端：

1. **远程推送设备 Token 注册与注销（`POST / DELETE /api/v1/auth/push-token`）**：
   - 请求体：`{ "provider": "fcm" | "hms" | "apns" | "unifiedpush", "push_token": "...", "session_id": "..." }`。
   - 价值：当用户提交耗时的多图 AI 分析后立刻切离 App，或未来开启事件簿共享协作（他人指派待办）时，即使 App 进程完全不在前台，也可通过服务器下发远程推送提醒。
2. **事件增量同步游标参数（`GET /api/v1/events?updated_since={iso}`）**：
   - 现状 `GET /api/v1/todos` 已支持 `updated_since` 增量拉取；为 `GET /api/v1/events` 同样补上可选 `updated_since`（返回变更与软删事件 ID），可让移动端在事件簿积累上千条事件后，前台刷新流量降低 90% 以上，同时实现近乎瞬时的本地全文检索缓存更新。

---

## 9. 二期双端开发里程碑建议

建议采用 **“架构与视觉双端同源、核心主干并行推进（或 Android 先行 1 周验证交互细节，鸿蒙紧随对齐）”** 的敏捷节奏，总周期约 **8~10 周**（假设 Android 1 人 + HarmonyOS 1 人并行；若单人串行则先完成 Android M1~M4，再复用领域状态机与契约落地鸿蒙）。

| 阶段 | 周期建议 | Android (`android/`) 交付物 | HarmonyOS NEXT (`harmonyos/`) 交付物 | 端到端验收标准（Parity Checklist） |
| :--- | :--- | :--- | :--- | :--- |
| **M1：工程底座、主题与连接登录** | 第 1~2 周 | Multi-Module 骨架、`FlyTodoTheme` 极简清晰三态主题、Dynamic BaseUrl + Keystore Token、服务器连接探测、多 Profile 切换、登录/邀请注册页 | Stage 多模块骨架、`base`/`dark` 语义色 + 沉浸光感扩展 Token（全屏安全区、弥散光、毛玻璃、高光边）、`rcp` 客户端 + `AssetStore`、服务器连接探测、多 Profile 切换、登录/注册页 | 输入自建局域网/公网 URL 正确识别服务；登录后在 Web「已登录设备」可见 `android` / `harmonyos` 及真实机型名；双端浅/深/跟随系统色值准确且符合各自平台视觉风格 |
| **M2：待办中心、事件簿与笔记详情** | 第 3~4 周 | 底部对称 3-Tab `NavigationBar` + 右下 `56dp` 圆角方 `FAB`、待办 5 视图与行内操作、事件簿封面墙与标签多选筛选、极简实色事件流卡片（多图+音频播放+搞定归档）、笔记式事件详情全量编辑、高清原图查看器、签名过期 Bearer 兜底 | 底部悬浮毛玻璃胶囊 3-Tab 栏（~76%）+ 独立光感圆形 `+` 按钮、顶部环境弥散柔光、待办 5 视图、事件簿切换与封面墙、连续大圆角光感卡片（多图+`AVPlayer` 音频+搞定归档）、笔记式事件详情全量编辑、原图查看器、缓存 Key 归一化与 Bearer 兜底 | Web 与双端互改事件、待办、标签、移动事件簿、图片排序、搞定归档均实时一致；鸿蒙底栏滚经透色与微光交互顺滑无掉帧；挂后台超 2 小时切回看图/播音频零裂图零报错 |
| **M3：一体化记录器、录音与离线草稿** | 第 5~6 周 | 一体化大输入框、CameraX 拍照、Photo Picker 多选、`MediaRecorder` M4A 录音试听、剪贴板粘贴图片、Room 草稿表 + 沙箱拷贝 + `WorkManager` 幂等续传、离线草稿箱、SSE 前后台生命周期 | 一体化记录器 `bindSheet`、`cameraPicker`/`PhotoViewPicker`、`AVRecorder` M4A 录音试听、剪贴板读图、RDB 草稿表 + 沙箱拷贝 + 联网续传、离线草稿箱、SSE 实时刷新 | 飞行模式下拍照+录音+写字提交进入草稿箱，恢复网络后静默自动上传且仅生成 1 条事件；SSE 在前台无刷新呈现 AI 分析完成结果 |
| **M4：系统分享直传与原生本地提醒** | 第 7~8 周 | `ShareReceiveActivity` 透明半屏接收（单/多图、音频、文本）、`TodoReminderScheduler` + `AlarmManager` 精准提醒、通知栏快捷完成/延后、开机重启闹钟重建 | `ShareReceiveAbility`（`systemShare` + UTD）半屏接收、`HarmonyReminderManager`（`reminderAgentManager` 后台代理提醒 + 30 条滚动窗口 + `wantAgent` 跳转） | 微信选 9 张图分享到 FlyTodo，1 次点击保存并在 <1 秒收起回微信；杀掉 App 进程后，设定时间准点弹出系统通知且点击直达对应待办与原事件 |
| **M5：真机弱网压测与双端打磨发布** | 第 9~10 周 | 弱网/断网/大文件上传压测、Android 12~15 权限兼容性回归（精准闹钟/通知/照片选择器）、骨架屏与触觉反馈打磨、签名 APK/AAB 构建 | 弱网/后台冻结提醒回归、HarmonyOS NEXT API 12+ 真机折叠屏/深浅色适配、隐私合规自查（Picker 零多余权限）、签名 HAP/APP 打包 | 双端核心链路（分享→AI 解析→提醒→溯源→搞定归档）零阻塞缺陷；冷启动、列表滑动帧率与内存占用达标 |

---

> **附：双端研发启动检查清单**
> 1. 启动开发前，建议用一期 `docker compose up -d` 在局域网启动一套测试后端，配置好至少 1 个视觉大模型（供联调 `save_mode=ai` 与 SSE 推送）。
> 2. 双端接口 DTO 字段命名严格对齐 [schemas.py](../docker/backend/app/schemas.py)（snake_case JSON），日期时间统一使用 ISO-8601 带时区字符串解析，杜绝客户端写死 `+08:00`。
> 3. 双端开发期间如发现后端偶发边界问题，须确保任何微调对一期 Web 端保持 100% 向后兼容。
