<script setup lang="ts">
import type {
  ApiTokenCreateRequest,
  ApiTokenCreateResponse,
  ApiTokenItem,
  SessionItem,
  UpdateProfileRequest,
  UserProfile,
} from '~/types/api'
import { useApi } from '~/composables/useApi'
import { useAuth } from '~/composables/useAuth'
import { useTheme } from '~/composables/useTheme'
import { useToast } from '~/composables/useToast'

const { apiFetch } = useApi()
const { user, logout } = useAuth()
const { mode, resolvedTheme, setTheme } = useTheme()
const toast = useToast()

const COMMON_TIMEZONES = [
  'Asia/Shanghai',
  'Asia/Hong_Kong',
  'Asia/Taipei',
  'Asia/Tokyo',
  'Asia/Singapore',
  'UTC',
  'Europe/London',
  'America/New_York',
  'America/Los_Angeles',
]

const profileForm = reactive({
  display_name: '',
  timezone: 'Asia/Shanghai',
})
const savingProfile = ref(false)

const passwordForm = reactive({
  current_password: '',
  new_password: '',
  confirm_password: '',
})
const savingPassword = ref(false)

const sessions = ref<SessionItem[]>([])
const loadingSessions = ref(false)
const revokingId = ref<string | null>(null)
const loggingOut = ref(false)

const apiTokens = ref<ApiTokenItem[]>([])
const loadingTokens = ref(false)
const creatingToken = ref(false)
const revokingTokenId = ref<string | null>(null)
const newlyCreatedToken = ref<ApiTokenCreateResponse | null>(null)
const showApiGuide = ref(false)
const apiOrigin = ref('http://localhost:8080')
const tokenForm = reactive({
  name: '',
  expires_days: '' as '' | '30' | '90' | '365',
})

const curlExampleText = computed(() => {
  const key = newlyCreatedToken.value?.token || '<YOUR_TOKEN_KEY>'
  const base = apiOrigin.value
  return [
    `# 1. 获取当前账号的所有事件簿`,
    `curl -s "${base}/api/v1/books" \\`,
    `  -H "Authorization: Bearer ${key}"`,
    ``,
    `# 2. 获取全部待办（也支持 X-API-Key 请求头）`,
    `curl -s "${base}/api/v1/todos?view=all" \\`,
    `  -H "X-API-Key: ${key}"`,
    ``,
    `# 3. 新增一条待办（默认无截止日期）`,
    `curl -s -X POST "${base}/api/v1/todos" \\`,
    `  -H "Authorization: Bearer ${key}" \\`,
    `  -H "Content-Type: application/json" \\`,
    `  -d '{"title":"整理周报","priority":"medium"}'`,
    ``,
    `# 4. 编辑事件或待办（PATCH /api/v1/events/{id} 或 /api/v1/todos/{id}）`,
    `curl -s -X PATCH "${base}/api/v1/todos/<TODO_ID>" \\`,
    `  -H "Authorization: Bearer ${key}" \\`,
    `  -H "Content-Type: application/json" \\`,
    `  -d '{"status":"done"}'`,
  ].join('\n')
})

function getErrMsg(err: unknown, fallback: string): string {
  if (err && typeof err === 'object') {
    const e = err as { data?: { detail?: unknown }; message?: string }
    if (typeof e.data?.detail === 'string') return e.data.detail
    if (Array.isArray(e.data?.detail) && e.data.detail[0]?.msg) {
      return String(e.data.detail[0].msg)
    }
    if (e.message) return e.message
  }
  return fallback
}

function formatDateTime(value?: string | null): string {
  if (!value) return '-'
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return value
  return new Intl.DateTimeFormat('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  }).format(d)
}

function deviceTypeLabel(type: string): string {
  if (type === 'web') return 'Web 浏览器'
  if (type === 'android') return 'Android 客户端'
  if (type === 'harmonyos') return '鸿蒙客户端'
  return type || '未知设备'
}

function syncProfileForm(profile: UserProfile | null) {
  if (!profile) return
  profileForm.display_name = profile.display_name
  profileForm.timezone = profile.timezone || 'Asia/Shanghai'
}

watch(
  () => user.value,
  (val) => {
    syncProfileForm(val)
  },
  { immediate: true },
)

async function loadSessions() {
  loadingSessions.value = true
  try {
    sessions.value = await apiFetch<SessionItem[]>('/api/v1/auth/sessions')
  }
  catch (err) {
    toast.error(getErrMsg(err, '获取已登录设备失败'))
  }
  finally {
    loadingSessions.value = false
  }
}

async function loadApiTokens() {
  loadingTokens.value = true
  try {
    apiTokens.value = await apiFetch<ApiTokenItem[]>('/api/v1/auth/api-tokens')
  }
  catch (err) {
    toast.error(getErrMsg(err, '获取 API Token 列表失败'))
  }
  finally {
    loadingTokens.value = false
  }
}

async function copyText(text: string, successMessage: string) {
  try {
    if (navigator.clipboard && window.isSecureContext) {
      await navigator.clipboard.writeText(text)
    }
    else {
      const textarea = document.createElement('textarea')
      textarea.value = text
      textarea.style.position = 'fixed'
      textarea.style.opacity = '0'
      document.body.appendChild(textarea)
      textarea.select()
      document.execCommand('copy')
      document.body.removeChild(textarea)
    }
    toast.success(successMessage)
  }
  catch {
    toast.error('复制失败，请手动选中复制')
  }
}

async function createApiToken() {
  const name = tokenForm.name.trim()
  if (!name) {
    toast.error('请填写 Token Key 名称')
    return
  }
  creatingToken.value = true
  try {
    const payload: ApiTokenCreateRequest = {
      name,
      expires_days: tokenForm.expires_days ? Number(tokenForm.expires_days) : null,
    }
    const created = await apiFetch<ApiTokenCreateResponse>('/api/v1/auth/api-tokens', {
      method: 'POST',
      body: payload,
    })
    newlyCreatedToken.value = created
    apiTokens.value = [
      {
        id: created.id,
        name: created.name,
        token_prefix: created.token_prefix,
        expires_at: created.expires_at,
        last_used_at: created.last_used_at,
        is_expired: created.is_expired,
        created_at: created.created_at,
      },
      ...apiTokens.value,
    ]
    tokenForm.name = ''
    tokenForm.expires_days = ''
    toast.success('API Token Key 已生成，请及时复制保存')
  }
  catch (err) {
    toast.error(getErrMsg(err, '生成 API Token Key 失败'))
  }
  finally {
    creatingToken.value = false
  }
}

async function revokeApiToken(item: ApiTokenItem) {
  if (!window.confirm(`确定要吊销「${item.name}」(${item.token_prefix}) 吗？吊销后使用该密钥的接口请求将立即失效。`)) {
    return
  }
  revokingTokenId.value = item.id
  try {
    await apiFetch(`/api/v1/auth/api-tokens/${item.id}`, {
      method: 'DELETE',
    })
    apiTokens.value = apiTokens.value.filter(t => t.id !== item.id)
    if (newlyCreatedToken.value?.id === item.id) {
      newlyCreatedToken.value = null
    }
    toast.success('API Token Key 已吊销')
  }
  catch (err) {
    toast.error(getErrMsg(err, '吊销 API Token Key 失败'))
  }
  finally {
    revokingTokenId.value = null
  }
}

async function ensureProfile() {
  if (user.value) {
    syncProfileForm(user.value)
    return
  }
  try {
    const me = await apiFetch<UserProfile>('/api/v1/auth/me')
    user.value = me
    syncProfileForm(me)
  }
  catch {
    // 鉴权拦截由全局处理
  }
}

async function saveProfile() {
  const displayName = profileForm.display_name.trim()
  const timezone = profileForm.timezone.trim()
  if (!displayName) {
    toast.error('显示昵称不能为空')
    return
  }
  if (!timezone) {
    toast.error('时区不能为空')
    return
  }
  savingProfile.value = true
  try {
    const payload: UpdateProfileRequest = {
      display_name: displayName,
      timezone,
    }
    const updated = await apiFetch<UserProfile>('/api/v1/auth/me', {
      method: 'PATCH',
      body: payload,
    })
    user.value = updated
    syncProfileForm(updated)
    toast.success('个人资料已保存')
  }
  catch (err) {
    toast.error(getErrMsg(err, '保存个人资料失败'))
  }
  finally {
    savingProfile.value = false
  }
}

async function updatePassword() {
  if (!passwordForm.current_password) {
    toast.error('请输入当前密码')
    return
  }
  if (passwordForm.new_password.length < 6) {
    toast.error('新密码长度至少为 6 位')
    return
  }
  if (passwordForm.new_password !== passwordForm.confirm_password) {
    toast.error('两次输入的新密码不一致')
    return
  }
  savingPassword.value = true
  try {
    const payload: UpdateProfileRequest = {
      current_password: passwordForm.current_password,
      new_password: passwordForm.new_password,
    }
    await apiFetch<UserProfile>('/api/v1/auth/me', {
      method: 'PATCH',
      body: payload,
    })
    passwordForm.current_password = ''
    passwordForm.new_password = ''
    passwordForm.confirm_password = ''
    toast.success('密码修改成功')
  }
  catch (err) {
    toast.error(getErrMsg(err, '修改密码失败'))
  }
  finally {
    savingPassword.value = false
  }
}

async function revokeSession(session: SessionItem) {
  if (session.is_current) return
  revokingId.value = session.id
  try {
    await apiFetch(`/api/v1/auth/sessions/${session.id}`, {
      method: 'DELETE',
    })
    sessions.value = sessions.value.filter(s => s.id !== session.id)
    toast.success('已远程下线该设备')
  }
  catch (err) {
    toast.error(getErrMsg(err, '下线设备失败'))
  }
  finally {
    revokingId.value = null
  }
}

async function handleLogout() {
  loggingOut.value = true
  try {
    await logout()
  }
  finally {
    loggingOut.value = false
  }
}

const themeOptions = [
  {
    value: 'light' as const,
    title: '浅色模式',
    desc: '通透明亮，适合白天高专注阅读与梳理',
    icon: '☀',
  },
  {
    value: 'dark' as const,
    title: '深色模式',
    desc: '沉静护眼，降低夜间屏幕视觉疲劳',
    icon: '☾',
  },
  {
    value: 'system' as const,
    title: '跟随系统',
    desc: '自动匹配操作系统当前的浅色或深色偏好',
    icon: '◐',
  },
]

onMounted(async () => {
  if (typeof window !== 'undefined' && window.location?.origin) {
    apiOrigin.value = window.location.origin
  }
  await Promise.all([ensureProfile(), loadApiTokens(), loadSessions()])
})
</script>

<template>
  <AppShell>
    <div class="settings-page">
      <header class="page-head">
        <div>
          <h1 class="page-title">个人设置</h1>
          <p class="page-subtitle">管理外观主题、个人资料、API Token Key 与已登录设备</p>
        </div>
        <button class="btn-secondary" :disabled="loggingOut" @click="handleLogout">
          {{ loggingOut ? '退出中...' : '退出当前登录' }}
        </button>
      </header>

      <!-- 1. 外观主题 -->
      <section class="card">
        <div class="card-head">
          <div>
            <h2 class="card-title">外观主题</h2>
            <p class="card-desc">
              当前实际生效：<span class="mono-val">{{ resolvedTheme === 'dark' ? '深色 (Dark)' : '浅色 (Light)' }}</span>
            </p>
          </div>
        </div>

        <div class="theme-grid">
          <button
            v-for="opt in themeOptions"
            :key="opt.value"
            type="button"
            class="theme-card"
            :class="{ selected: mode === opt.value }"
            @click="setTheme(opt.value)"
          >
            <div class="theme-card-top">
              <span class="theme-icon">{{ opt.icon }}</span>
              <span v-if="mode === opt.value" class="pill-active">当前使用</span>
            </div>
            <div class="theme-card-title">{{ opt.title }}</div>
            <div class="theme-card-desc">{{ opt.desc }}</div>
          </button>
        </div>
      </section>

      <!-- 2. 个人资料 & 修改密码 -->
      <div class="two-col">
        <section class="card">
          <div class="card-head">
            <div>
              <h2 class="card-title">个人资料</h2>
              <p class="card-desc">时区用于大模型解析图片中的相对日期（如“明天下午 3 点”）</p>
            </div>
          </div>

          <form class="form-stack" @submit.prevent="saveProfile">
            <div class="field">
              <label class="field-label">
                <span>登录用户名</span>
                <span v-if="user" class="role-badge" :class="{ admin: user.role === 'admin' }">
                  {{ user.role === 'admin' ? '管理员' : '团队成员' }}
                </span>
              </label>
              <input
                class="input input-readonly"
                :value="user?.username || ''"
                readonly
                disabled
              >
            </div>

            <div class="field">
              <label class="field-label" for="displayNameInput">显示昵称</label>
              <input
                id="displayNameInput"
                v-model="profileForm.display_name"
                class="input"
                type="text"
                maxlength="64"
                placeholder="输入显示昵称"
                required
              >
            </div>

            <div class="field">
              <label class="field-label" for="timezoneInput">默认时区</label>
              <div class="tz-row">
                <select
                  class="select"
                  :value="COMMON_TIMEZONES.includes(profileForm.timezone) ? profileForm.timezone : '__custom__'"
                  @change="(e) => {
                    const v = (e.target as HTMLSelectElement).value
                    if (v !== '__custom__') profileForm.timezone = v
                  }"
                >
                  <option v-for="tz in COMMON_TIMEZONES" :key="tz" :value="tz">
                    {{ tz }}
                  </option>
                  <option value="__custom__">自定义时区...</option>
                </select>
                <input
                  id="timezoneInput"
                  v-model="profileForm.timezone"
                  class="input"
                  type="text"
                  maxlength="64"
                  placeholder="例如 Asia/Shanghai"
                  required
                >
              </div>
            </div>

            <div class="form-actions">
              <button class="btn-primary" type="submit" :disabled="savingProfile">
                {{ savingProfile ? '保存中...' : '保存资料' }}
              </button>
            </div>
          </form>
        </section>

        <section class="card">
          <div class="card-head">
            <div>
              <h2 class="card-title">修改密码</h2>
              <p class="card-desc">建议定期更新密码，至少 6 位字符</p>
            </div>
          </div>

          <form class="form-stack" @submit.prevent="updatePassword">
            <div class="field">
              <label class="field-label" for="currentPwd">当前密码</label>
              <input
                id="currentPwd"
                v-model="passwordForm.current_password"
                class="input"
                type="password"
                autocomplete="current-password"
                placeholder="请输入当前登录密码"
                required
              >
            </div>

            <div class="field">
              <label class="field-label" for="newPwd">新密码</label>
              <input
                id="newPwd"
                v-model="passwordForm.new_password"
                class="input"
                type="password"
                autocomplete="new-password"
                minlength="6"
                maxlength="128"
                placeholder="至少 6 位字符"
                required
              >
            </div>

            <div class="field">
              <label class="field-label" for="confirmPwd">确认新密码</label>
              <input
                id="confirmPwd"
                v-model="passwordForm.confirm_password"
                class="input"
                type="password"
                autocomplete="new-password"
                minlength="6"
                maxlength="128"
                placeholder="请再次输入新密码"
                required
              >
            </div>

            <div class="form-actions">
              <button class="btn-primary" type="submit" :disabled="savingPassword">
                {{ savingPassword ? '更新中...' : '更新密码' }}
              </button>
            </div>
          </form>
        </section>
      </div>

      <!-- 3. 个人 API Token Key -->
      <section class="card">
        <div class="card-head">
          <div>
            <h2 class="card-title">API Token Key ({{ apiTokens.length }})</h2>
            <p class="card-desc">
              用于外部脚本、快捷指令或自动化工具通过 HTTP 接口获取和编辑当前账号的数据，支持 <span class="mono-val">Authorization: Bearer</span> 或 <span class="mono-val">X-API-Key</span> 请求头
            </p>
          </div>
          <button class="btn-secondary" type="button" @click="showApiGuide = !showApiGuide">
            {{ showApiGuide ? '收起调用示例' : '查看调用示例' }}
          </button>
        </div>

        <form class="token-create-row" @submit.prevent="createApiToken">
          <input
            v-model="tokenForm.name"
            class="input"
            type="text"
            maxlength="64"
            placeholder="输入密钥名称（如：iOS 快捷指令、Python 脚本）"
            required
          >
          <select v-model="tokenForm.expires_days" class="select token-expire-select" aria-label="有效期">
            <option value="">永久有效</option>
            <option value="30">30 天</option>
            <option value="90">90 天</option>
            <option value="365">365 天</option>
          </select>
          <button class="btn-primary" type="submit" :disabled="creatingToken">
            {{ creatingToken ? '生成中...' : '+ 生成 Token Key' }}
          </button>
        </form>

        <!-- 新建成功一次性明文展示区 -->
        <div v-if="newlyCreatedToken" class="token-reveal-box">
          <div class="token-reveal-head">
            <span class="token-reveal-title">密钥「{{ newlyCreatedToken.name }}」已创建 — 请立即复制保存</span>
            <span class="token-reveal-warn">出于安全考虑，完整明文仅展示这一次</span>
          </div>
          <div class="token-reveal-value-row">
            <code class="token-reveal-code">{{ newlyCreatedToken.token }}</code>
            <div class="token-reveal-actions">
              <button
                type="button"
                class="btn-primary"
                @click="copyText(newlyCreatedToken.token, '已复制完整 Token Key')"
              >
                复制 Key
              </button>
              <button
                type="button"
                class="btn-secondary"
                @click="newlyCreatedToken = null"
              >
                我已保存
              </button>
            </div>
          </div>
        </div>

        <!-- 接口调用示例 -->
        <div v-if="showApiGuide || newlyCreatedToken" class="api-guide-box">
          <div class="api-guide-head">
            <span class="api-guide-title">常用接口调用示例（所有接口与 Web 端保持一致，自动限定在当前账号权限内）</span>
            <button
              type="button"
              class="btn-secondary"
              @click="copyText(curlExampleText, '已复制 curl 调用示例')"
            >
              复制示例
            </button>
          </div>
          <pre class="api-guide-pre"><code>{{ curlExampleText }}</code></pre>
        </div>

        <div v-if="loadingTokens && !apiTokens.length" class="empty-hint">
          正在加载 API Token 列表...
        </div>

        <div v-else-if="!apiTokens.length" class="empty-hint">
          尚未创建个人 API Token Key，可在上方输入名称一键生成
        </div>

        <div v-else class="session-list">
          <div
            v-for="item in apiTokens"
            :key="item.id"
            class="session-row"
            :class="{ expired: item.is_expired }"
          >
            <div class="session-main">
              <div class="session-top">
                <span class="device-name">{{ item.name }}</span>
                <code class="token-prefix-pill">{{ item.token_prefix }}</code>
                <span v-if="item.is_expired" class="expired-pill">已过期</span>
              </div>
              <div class="session-meta">
                <span>创建时间：{{ formatDateTime(item.created_at) }}</span>
                <span>·</span>
                <span>最近使用：{{ item.last_used_at ? formatDateTime(item.last_used_at) : '尚未使用' }}</span>
                <span>·</span>
                <span>到期时间：{{ item.expires_at ? formatDateTime(item.expires_at) : '永久有效' }}</span>
              </div>
            </div>

            <div class="session-actions">
              <button
                class="btn-danger-text"
                type="button"
                :disabled="revokingTokenId === item.id"
                @click="revokeApiToken(item)"
              >
                {{ revokingTokenId === item.id ? '吊销中...' : '吊销' }}
              </button>
            </div>
          </div>
        </div>
      </section>

      <!-- 4. 已登录设备会话 -->
      <section class="card">
        <div class="card-head">
          <div>
            <h2 class="card-title">已登录设备 ({{ sessions.length }})</h2>
            <p class="card-desc">查看当前账号在各端（Web / Android / 鸿蒙）的活跃会话，可随时远程下线异常设备</p>
          </div>
          <button class="btn-secondary" :disabled="loadingSessions" @click="loadSessions">
            {{ loadingSessions ? '刷新中...' : '刷新列表' }}
          </button>
        </div>

        <div v-if="loadingSessions && !sessions.length" class="empty-hint">
          正在加载设备会话...
        </div>

        <div v-else-if="!sessions.length" class="empty-hint">
          暂无活跃会话记录
        </div>

        <div v-else class="session-list">
          <div
            v-for="session in sessions"
            :key="session.id"
            class="session-row"
            :class="{ current: session.is_current }"
          >
            <div class="session-main">
              <div class="session-top">
                <span class="device-tag">{{ deviceTypeLabel(session.device_type) }}</span>
                <span class="device-name">{{ session.device_name || '未命名设备' }}</span>
                <span v-if="session.is_current" class="current-pill">当前设备</span>
              </div>
              <div class="session-meta">
                <span>最近活跃：{{ formatDateTime(session.last_used_at) }}</span>
                <span>·</span>
                <span>登录时间：{{ formatDateTime(session.created_at) }}</span>
                <span>·</span>
                <span>过期时间：{{ formatDateTime(session.expires_at) }}</span>
              </div>
            </div>

            <div class="session-actions">
              <span v-if="session.is_current" class="current-tip">在线</span>
              <button
                v-else
                class="btn-danger-text"
                :disabled="revokingId === session.id"
                @click="revokeSession(session)"
              >
                {{ revokingId === session.id ? '下线中...' : '远程下线' }}
              </button>
            </div>
          </div>
        </div>
      </section>
    </div>
  </AppShell>
</template>

<style scoped>
.settings-page {
  padding: 24px 28px 36px;
  max-width: 980px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--line);
}

.page-title {
  font-size: 20px;
  font-weight: 600;
  letter-spacing: -0.02em;
  color: var(--ink-1);
  margin: 0;
}

.page-subtitle {
  font-size: 12.5px;
  color: var(--ink-3);
  margin: 4px 0 0;
}

.card {
  background: var(--bg-surface);
  border: 1px solid var(--line);
  border-radius: 12px;
  padding: 18px 20px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.card-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ink-1);
  margin: 0;
}

.card-desc {
  font-size: 12px;
  color: var(--ink-3);
  margin: 3px 0 0;
}

.mono-val {
  font-family: var(--mono, ui-monospace, monospace);
  color: var(--ink-2);
}

.theme-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.theme-card {
  appearance: none;
  text-align: left;
  padding: 14px;
  border-radius: 10px;
  border: 1.5px solid var(--line);
  background: var(--bg-subtle);
  cursor: pointer;
  transition: border-color 0.15s ease, background 0.15s ease;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.theme-card:hover {
  background: var(--bg-hover);
  border-color: var(--line-strong);
}

.theme-card.selected {
  border-color: var(--accent-blue);
  background: var(--accent-blue-soft);
}

.theme-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.theme-icon {
  font-size: 16px;
  color: var(--ink-1);
}

.theme-card.selected .theme-icon,
.theme-card.selected .theme-card-title {
  color: var(--accent-blue);
}

.theme-card-title {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink-1);
}

.theme-card-desc {
  font-size: 11.5px;
  color: var(--ink-3);
  line-height: 1.5;
}

.pill-active {
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--bg-surface);
  color: var(--accent-blue);
  font-weight: 500;
}

.two-col {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.form-stack {
  display: flex;
  flex-direction: column;
  gap: 13px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.field-label {
  font-size: 12px;
  font-weight: 500;
  color: var(--ink-2);
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.role-badge {
  font-size: 11px;
  padding: 1px 8px;
  border-radius: 999px;
  background: var(--bg-hover);
  color: var(--ink-2);
}

.role-badge.admin {
  background: var(--accent-blue-soft);
  color: var(--accent-blue);
}

.input,
.select {
  width: 100%;
  border: 1px solid var(--line-strong);
  border-radius: 8px;
  padding: 8px 11px;
  font-size: 12.5px;
  color: var(--ink-1);
  background: var(--bg-subtle);
  outline: none;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.input:focus,
.select:focus {
  border-color: var(--accent-blue);
  box-shadow: 0 0 0 3px var(--accent-blue-soft);
}

.input-readonly {
  color: var(--ink-3);
  cursor: not-allowed;
}

.tz-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.form-actions {
  display: flex;
  justify-content: flex-end;
  padding-top: 4px;
}

.session-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.session-row {
  padding: 12px 14px;
  border-radius: 10px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.session-row.current {
  background: var(--accent-blue-soft);
  border-color: var(--accent-blue);
}

.session-row.expired {
  opacity: 0.72;
}

.token-create-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 136px auto;
  gap: 8px;
  align-items: center;
}

.token-expire-select {
  min-width: 120px;
}

.token-reveal-box {
  padding: 13px 14px;
  border-radius: 10px;
  background: color-mix(in srgb, var(--accent-blue) 8%, var(--bg-subtle));
  border: 1px solid color-mix(in srgb, var(--accent-blue) 35%, transparent);
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.token-reveal-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}

.token-reveal-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-1);
}

.token-reveal-warn {
  font-size: 11.5px;
  color: var(--accent-blue);
  font-weight: 500;
}

.token-reveal-value-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}

.token-reveal-code {
  flex: 1 1 260px;
  min-width: 0;
  padding: 8px 11px;
  border-radius: 8px;
  background: var(--bg-surface);
  border: 1px solid var(--line-strong);
  font-family: var(--mono, ui-monospace, monospace);
  font-size: 12.5px;
  color: var(--ink-1);
  word-break: break-all;
  user-select: all;
}

.token-reveal-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.api-guide-box {
  padding: 12px 14px;
  border-radius: 10px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.api-guide-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}

.api-guide-title {
  font-size: 12px;
  font-weight: 500;
  color: var(--ink-2);
}

.api-guide-pre {
  margin: 0;
  padding: 10px 12px;
  border-radius: 8px;
  background: var(--bg-surface);
  border: 1px solid var(--line);
  font-family: var(--mono, ui-monospace, monospace);
  font-size: 11.5px;
  line-height: 1.55;
  color: var(--ink-2);
  overflow-x: auto;
  white-space: pre;
}

.token-prefix-pill {
  font-family: var(--mono, ui-monospace, monospace);
  font-size: 11.5px;
  padding: 1px 8px;
  border-radius: 999px;
  background: var(--bg-surface);
  border: 1px solid var(--line);
  color: var(--ink-2);
}

.expired-pill {
  font-size: 11px;
  padding: 1px 8px;
  border-radius: 999px;
  background: color-mix(in srgb, var(--red) 12%, transparent);
  color: var(--red);
  font-weight: 500;
}

.session-main {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.session-top {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.device-tag {
  font-size: 11px;
  font-weight: 500;
  padding: 1px 8px;
  border-radius: 999px;
  background: var(--bg-surface);
  border: 1px solid var(--line);
  color: var(--ink-2);
}

.device-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-1);
  word-break: break-all;
}

.current-pill {
  font-size: 11px;
  padding: 1px 8px;
  border-radius: 999px;
  background: var(--accent-blue);
  color: #ffffff;
  font-weight: 500;
}

.session-meta {
  font-size: 11.5px;
  color: var(--ink-3);
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.session-actions {
  flex-shrink: 0;
}

.current-tip {
  font-size: 12px;
  font-weight: 500;
  color: var(--green);
}

.empty-hint {
  padding: 24px 12px;
  text-align: center;
  font-size: 12.5px;
  color: var(--ink-3);
}

.btn-primary {
  appearance: none;
  border: none;
  background: var(--btn-bg);
  color: var(--btn-ink);
  padding: 7px 14px;
  border-radius: 8px;
  font-size: 12.5px;
  font-weight: 500;
  cursor: pointer;
  white-space: nowrap;
  transition: opacity 0.15s ease;
}

.btn-primary:hover:not(:disabled) {
  opacity: 0.88;
}

.btn-primary:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.btn-secondary {
  appearance: none;
  background: var(--bg-surface);
  color: var(--ink-2);
  border: 1px solid var(--line-strong);
  padding: 6px 12px;
  border-radius: 8px;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  white-space: nowrap;
  transition: background 0.15s ease, color 0.15s ease;
}

.btn-secondary:hover:not(:disabled) {
  background: var(--bg-hover);
  color: var(--ink-1);
}

.btn-danger-text {
  appearance: none;
  border: 1px solid color-mix(in srgb, var(--red) 30%, transparent);
  background: color-mix(in srgb, var(--red) 8%, transparent);
  color: var(--red);
  padding: 5px 11px;
  border-radius: 8px;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  white-space: nowrap;
}

.btn-danger-text:hover:not(:disabled) {
  background: color-mix(in srgb, var(--red) 16%, transparent);
}

@media (max-width: 768px) {
  .settings-page {
    padding: 2px 0 16px;
    gap: 14px;
  }

  .theme-grid,
  .two-col,
  .tz-row,
  .token-create-row {
    grid-template-columns: 1fr;
  }

  .card-head {
    flex-direction: column;
    align-items: flex-start;
  }

  .session-row {
    flex-direction: column;
    align-items: flex-start;
    gap: 8px;
  }
}
</style>
