<script setup lang="ts">
import type {
  AdminStats,
  AdminUserCreateRequest,
  AdminUserItem,
  AdminUserUpdateRequest,
  InviteCodeCreateRequest,
  InviteCodeItem,
  LlmProviderCreateRequest,
  LlmProviderItem,
  LlmProviderUpdateRequest,
  LlmTestResponse,
  SystemSettings,
  SystemSettingsUpdateRequest,
} from '~/types/api'
import { useApi } from '~/composables/useApi'
import { useAuth } from '~/composables/useAuth'
import { useToast } from '~/composables/useToast'

const { apiFetch } = useApi()
const { user, fetchSystemInfo, refreshLlmOptions } = useAuth()
const toast = useToast()

const isAdmin = computed(() => user.value?.role === 'admin')
const activeTab = ref<'llm' | 'members' | 'settings'>('llm')

// KPI 统计
const stats = ref<AdminStats | null>(null)
const loadingStats = ref(false)

// 大模型服务配置
const providers = ref<LlmProviderItem[]>([])
const loadingProviders = ref(false)
const testingId = ref<string | null>(null)
const testResults = ref<Record<string, LlmTestResponse>>({})

const showProviderModal = ref(false)
const editingProviderId = ref<string | null>(null)
const savingProvider = ref(false)
const providerForm = reactive({
  name: '',
  base_url: '',
  api_key: '',
  model_name: '',
  max_image_edge: 1536,
  timeout_seconds: 60,
  system_prompt: '',
  is_default: false,
  is_enabled: true,
})

const LLM_PRESETS = [
  {
    label: '通义千问 全模态（推荐）',
    name: '通义千问 Qwen3.8-Omni-Flash',
    base_url: 'https://dashscope.aliyuncs.com/compatible-mode/v1',
    model_name: 'qwen3.8-omni-flash',
    max_image_edge: 1536,
  },
  {
    label: 'OpenAI',
    name: 'OpenAI GPT-4o',
    base_url: 'https://api.openai.com/v1',
    model_name: 'gpt-4o-mini',
    max_image_edge: 1536,
  },
  {
    label: '智谱 GLM',
    name: '智谱 GLM-4V-Flash',
    base_url: 'https://open.bigmodel.cn/api/paas/v4',
    model_name: 'glm-4v-flash',
    max_image_edge: 1536,
  },
  {
    label: '本地 Ollama',
    name: '本地 Ollama Qwen2.5-VL',
    base_url: 'http://host.docker.internal:11434/v1',
    model_name: 'qwen2.5vl:7b',
    max_image_edge: 1280,
  },
]

// 成员与邀请码
const users = ref<AdminUserItem[]>([])
const loadingUsers = ref(false)
const invites = ref<InviteCodeItem[]>([])
const loadingInvites = ref(false)

const showUserModal = ref(false)
const savingUser = ref(false)
const userForm = reactive<AdminUserCreateRequest>({
  username: '',
  display_name: '',
  password: '',
  role: 'member',
  timezone: 'Asia/Shanghai',
})

const showResetPwdModal = ref(false)
const resetTargetUser = ref<AdminUserItem | null>(null)
const resetNewPassword = ref('')
const resettingPwd = ref(false)

const inviteForm = reactive<InviteCodeCreateRequest>({
  max_uses: 10,
  expires_days: 30,
})
const creatingInvite = ref(false)

// 系统参数
const systemSettings = reactive<SystemSettings>({
  registration_mode: 'admin_only',
  max_images_per_event: 9,
  max_image_size_mb: 15,
})
const loadingSettings = ref(false)
const savingSettings = ref(false)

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

function formatBytes(bytes?: number): string {
  if (!bytes || bytes <= 0) return '0 B'
  const units = ['B', 'KB', 'MB', 'GB', 'TB']
  let val = bytes
  let idx = 0
  while (val >= 1024 && idx < units.length - 1) {
    val /= 1024
    idx += 1
  }
  return `${val >= 100 || idx === 0 ? val.toFixed(0) : val.toFixed(1)} ${units[idx]}`
}

function formatNumber(n?: number): string {
  if (!n) return '0'
  if (n >= 1_000_000) return `${(n / 1_000_000).toFixed(2)}M`
  if (n >= 1_000) return `${(n / 1_000).toFixed(1)}K`
  return String(n)
}

function formatDate(value?: string | null): string {
  if (!value) return '永久有效'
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

const aiSuccessRate = computed(() => {
  if (!stats.value) return '-'
  const total = stats.value.ai_completed + stats.value.ai_failed
  if (total === 0) return '暂无调用'
  return `${((stats.value.ai_completed / total) * 100).toFixed(1)}%`
})

async function loadStats() {
  loadingStats.value = true
  try {
    stats.value = await apiFetch<AdminStats>('/api/v1/admin/stats')
  }
  catch (err) {
    toast.error(getErrMsg(err, '加载系统统计失败'))
  }
  finally {
    loadingStats.value = false
  }
}

async function loadProviders() {
  loadingProviders.value = true
  try {
    providers.value = await apiFetch<LlmProviderItem[]>('/api/v1/admin/llm-providers')
  }
  catch (err) {
    toast.error(getErrMsg(err, '加载大模型配置失败'))
  }
  finally {
    loadingProviders.value = false
  }
}

async function loadUsers() {
  loadingUsers.value = true
  try {
    users.value = await apiFetch<AdminUserItem[]>('/api/v1/admin/users')
  }
  catch (err) {
    toast.error(getErrMsg(err, '加载成员列表失败'))
  }
  finally {
    loadingUsers.value = false
  }
}

async function loadInvites() {
  loadingInvites.value = true
  try {
    invites.value = await apiFetch<InviteCodeItem[]>('/api/v1/admin/invites')
  }
  catch (err) {
    toast.error(getErrMsg(err, '加载邀请码失败'))
  }
  finally {
    loadingInvites.value = false
  }
}

async function loadSettings() {
  loadingSettings.value = true
  try {
    const data = await apiFetch<SystemSettings>('/api/v1/admin/settings')
    systemSettings.registration_mode = data.registration_mode
    systemSettings.max_images_per_event = data.max_images_per_event
    systemSettings.max_image_size_mb = data.max_image_size_mb
  }
  catch (err) {
    toast.error(getErrMsg(err, '加载系统参数失败'))
  }
  finally {
    loadingSettings.value = false
  }
}

async function loadAll() {
  if (!isAdmin.value) return
  await Promise.all([
    loadStats(),
    loadProviders(),
    loadUsers(),
    loadInvites(),
    loadSettings(),
  ])
}

// 大模型弹窗
function openCreateProvider() {
  editingProviderId.value = null
  providerForm.name = ''
  providerForm.base_url = ''
  providerForm.api_key = ''
  providerForm.model_name = ''
  providerForm.max_image_edge = 1536
  providerForm.timeout_seconds = 60
  providerForm.system_prompt = ''
  providerForm.is_default = providers.value.length === 0
  providerForm.is_enabled = true
  showProviderModal.value = true
}

function openEditProvider(item: LlmProviderItem) {
  editingProviderId.value = item.id
  providerForm.name = item.name
  providerForm.base_url = item.base_url
  providerForm.api_key = ''
  providerForm.model_name = item.model_name
  providerForm.max_image_edge = item.max_image_edge
  providerForm.timeout_seconds = item.timeout_seconds
  providerForm.system_prompt = item.system_prompt || ''
  providerForm.is_default = item.is_default
  providerForm.is_enabled = item.is_enabled
  showProviderModal.value = true
}

function applyPreset(preset: (typeof LLM_PRESETS)[number]) {
  providerForm.name = preset.name
  providerForm.base_url = preset.base_url
  providerForm.model_name = preset.model_name
  providerForm.max_image_edge = preset.max_image_edge
}

async function saveProvider() {
  if (!providerForm.name.trim() || !providerForm.base_url.trim() || !providerForm.model_name.trim()) {
    toast.error('请填写展示名称、Base URL 与模型标识')
    return
  }
  savingProvider.value = true
  try {
    if (editingProviderId.value) {
      const payload: LlmProviderUpdateRequest = {
        name: providerForm.name.trim(),
        base_url: providerForm.base_url.trim(),
        model_name: providerForm.model_name.trim(),
        max_image_edge: Number(providerForm.max_image_edge) || 1536,
        timeout_seconds: Number(providerForm.timeout_seconds) || 60,
        system_prompt: providerForm.system_prompt,
        is_default: providerForm.is_default,
        is_enabled: providerForm.is_enabled,
      }
      if (providerForm.api_key.trim()) {
        payload.api_key = providerForm.api_key.trim()
      }
      await apiFetch<LlmProviderItem>(`/api/v1/admin/llm-providers/${editingProviderId.value}`, {
        method: 'PATCH',
        body: payload,
      })
      toast.success('模型配置已更新')
    }
    else {
      const payload: LlmProviderCreateRequest = {
        name: providerForm.name.trim(),
        protocol: 'openai_compatible',
        base_url: providerForm.base_url.trim(),
        api_key: providerForm.api_key.trim(),
        model_name: providerForm.model_name.trim(),
        max_image_edge: Number(providerForm.max_image_edge) || 1536,
        timeout_seconds: Number(providerForm.timeout_seconds) || 60,
        system_prompt: providerForm.system_prompt,
        is_default: providerForm.is_default,
        is_enabled: providerForm.is_enabled,
      }
      await apiFetch<LlmProviderItem>('/api/v1/admin/llm-providers', {
        method: 'POST',
        body: payload,
      })
      toast.success('已新增大模型服务')
    }
    showProviderModal.value = false
    await Promise.all([loadProviders(), refreshLlmOptions(), fetchSystemInfo(true)])
  }
  catch (err) {
    toast.error(getErrMsg(err, '保存大模型配置失败'))
  }
  finally {
    savingProvider.value = false
  }
}

async function setDefaultProvider(item: LlmProviderItem) {
  try {
    await apiFetch(`/api/v1/admin/llm-providers/${item.id}`, {
      method: 'PATCH',
      body: { is_default: true, is_enabled: true } as LlmProviderUpdateRequest,
    })
    toast.success(`已将「${item.name}」设为默认模型`)
    await Promise.all([loadProviders(), refreshLlmOptions(), fetchSystemInfo(true)])
  }
  catch (err) {
    toast.error(getErrMsg(err, '设置默认模型失败'))
  }
}

async function toggleProviderEnabled(item: LlmProviderItem) {
  try {
    await apiFetch(`/api/v1/admin/llm-providers/${item.id}`, {
      method: 'PATCH',
      body: { is_enabled: !item.is_enabled } as LlmProviderUpdateRequest,
    })
    toast.success(item.is_enabled ? '已停用该模型' : '已启用该模型')
    await Promise.all([loadProviders(), refreshLlmOptions(), fetchSystemInfo(true)])
  }
  catch (err) {
    toast.error(getErrMsg(err, '切换模型状态失败'))
  }
}

async function deleteProvider(item: LlmProviderItem) {
  if (!window.confirm(`确定删除大模型配置「${item.name}」吗？`)) return
  try {
    await apiFetch(`/api/v1/admin/llm-providers/${item.id}`, {
      method: 'DELETE',
    })
    toast.success('已删除大模型配置')
    await Promise.all([loadProviders(), refreshLlmOptions(), fetchSystemInfo(true)])
  }
  catch (err) {
    toast.error(getErrMsg(err, '删除模型配置失败'))
  }
}

async function testProvider(item: LlmProviderItem) {
  testingId.value = item.id
  try {
    const res = await apiFetch<LlmTestResponse>(`/api/v1/admin/llm-providers/${item.id}/test`, {
      method: 'POST',
    })
    testResults.value = {
      ...testResults.value,
      [item.id]: res,
    }
    if (res.ok) {
      toast.success(`视觉连通性测试通过（${res.duration_ms} ms）`)
    }
    else {
      toast.error(`测试未通过：${res.message}`)
    }
  }
  catch (err) {
    const msg = getErrMsg(err, '视觉连通性测试请求失败')
    testResults.value = {
      ...testResults.value,
      [item.id]: {
        ok: false,
        duration_ms: 0,
        message: msg,
        sample_output: '',
      },
    }
    toast.error(msg)
  }
  finally {
    testingId.value = null
  }
}

// 成员操作
function openCreateUser() {
  userForm.username = ''
  userForm.display_name = ''
  userForm.password = ''
  userForm.role = 'member'
  userForm.timezone = 'Asia/Shanghai'
  showUserModal.value = true
}

async function createUser() {
  if (!userForm.username.trim() || !userForm.display_name.trim() || userForm.password.length < 6) {
    toast.error('请完整填写成员信息（密码至少 6 位）')
    return
  }
  savingUser.value = true
  try {
    await apiFetch<AdminUserItem>('/api/v1/admin/users', {
      method: 'POST',
      body: {
        ...userForm,
        username: userForm.username.trim(),
        display_name: userForm.display_name.trim(),
      },
    })
    showUserModal.value = false
    toast.success('成员已创建并自动初始化默认事件簿')
    await Promise.all([loadUsers(), loadStats()])
  }
  catch (err) {
    toast.error(getErrMsg(err, '创建成员失败'))
  }
  finally {
    savingUser.value = false
  }
}

async function toggleUserActive(member: AdminUserItem) {
  if (member.id === user.value?.id) {
    toast.info('不能停用当前登录的管理员账号')
    return
  }
  const next = !member.is_active
  try {
    const updated = await apiFetch<AdminUserItem>(`/api/v1/admin/users/${member.id}`, {
      method: 'PATCH',
      body: { is_active: next } as AdminUserUpdateRequest,
    })
    users.value = users.value.map(u => (u.id === updated.id ? updated : u))
    toast.success(next ? `已启用成员「${member.display_name}」` : `已停用成员「${member.display_name}」`)
  }
  catch (err) {
    toast.error(getErrMsg(err, '更新成员状态失败'))
  }
}

async function changeUserRole(member: AdminUserItem, role: 'admin' | 'member') {
  if (member.role === role) return
  if (member.id === user.value?.id && role !== 'admin') {
    toast.info('不能取消自己的管理员权限')
    return
  }
  try {
    const updated = await apiFetch<AdminUserItem>(`/api/v1/admin/users/${member.id}`, {
      method: 'PATCH',
      body: { role } as AdminUserUpdateRequest,
    })
    users.value = users.value.map(u => (u.id === updated.id ? updated : u))
    toast.success(`已调整「${member.display_name}」角色为${role === 'admin' ? '管理员' : '成员'}`)
  }
  catch (err) {
    toast.error(getErrMsg(err, '调整成员角色失败'))
  }
}

function openResetPassword(member: AdminUserItem) {
  resetTargetUser.value = member
  resetNewPassword.value = ''
  showResetPwdModal.value = true
}

async function confirmResetPassword() {
  if (!resetTargetUser.value) return
  if (resetNewPassword.value.length < 6) {
    toast.error('新密码至少需要 6 位字符')
    return
  }
  resettingPwd.value = true
  try {
    await apiFetch(`/api/v1/admin/users/${resetTargetUser.value.id}`, {
      method: 'PATCH',
      body: { new_password: resetNewPassword.value } as AdminUserUpdateRequest,
    })
    showResetPwdModal.value = false
    toast.success(`已重置「${resetTargetUser.value.display_name}」的登录密码`)
  }
  catch (err) {
    toast.error(getErrMsg(err, '重置密码失败'))
  }
  finally {
    resettingPwd.value = false
  }
}

// 邀请码操作
async function createInvite() {
  creatingInvite.value = true
  try {
    const payload: InviteCodeCreateRequest = {
      max_uses: Math.max(1, Number(inviteForm.max_uses) || 10),
      expires_days: inviteForm.expires_days ? Number(inviteForm.expires_days) : null,
    }
    const created = await apiFetch<InviteCodeItem>('/api/v1/admin/invites', {
      method: 'POST',
      body: payload,
    })
    invites.value = [created, ...invites.value]
    toast.success(`已生成邀请码：${created.code}`)
  }
  catch (err) {
    toast.error(getErrMsg(err, '生成邀请码失败'))
  }
  finally {
    creatingInvite.value = false
  }
}

async function copyInvite(code: string) {
  try {
    await navigator.clipboard.writeText(code)
    toast.success(`已复制邀请码 ${code}`)
  }
  catch {
    toast.info(`邀请码：${code}`)
  }
}

async function deleteInvite(code: string) {
  if (!window.confirm(`确定作废并删除邀请码 ${code} 吗？`)) return
  try {
    await apiFetch(`/api/v1/admin/invites/${encodeURIComponent(code)}`, {
      method: 'DELETE',
    })
    invites.value = invites.value.filter(i => i.code !== code)
    toast.success('邀请码已作废')
  }
  catch (err) {
    toast.error(getErrMsg(err, '作废邀请码失败'))
  }
}

// 系统参数保存
async function saveSystemSettings() {
  savingSettings.value = true
  try {
    const payload: SystemSettingsUpdateRequest = {
      registration_mode: systemSettings.registration_mode,
      max_images_per_event: Math.min(20, Math.max(1, Number(systemSettings.max_images_per_event) || 9)),
      max_image_size_mb: Math.min(50, Math.max(1, Number(systemSettings.max_image_size_mb) || 15)),
    }
    const updated = await apiFetch<SystemSettings>('/api/v1/admin/settings', {
      method: 'PATCH',
      body: payload,
    })
    systemSettings.registration_mode = updated.registration_mode
    systemSettings.max_images_per_event = updated.max_images_per_event
    systemSettings.max_image_size_mb = updated.max_image_size_mb
    await fetchSystemInfo(true)
    toast.success('系统参数已更新')
  }
  catch (err) {
    toast.error(getErrMsg(err, '保存系统参数失败'))
  }
  finally {
    savingSettings.value = false
  }
}

watch(
  () => isAdmin.value,
  (ok) => {
    if (ok) loadAll()
  },
  { immediate: true },
)
</script>

<template>
  <AppShell>
    <div v-if="!isAdmin" class="denied-box">
      <h2 class="denied-title">仅管理员可访问管理后台</h2>
      <p class="denied-desc">当前账户权限不足，如需配置大模型服务或成员权限请联系团队管理员。</p>
      <NuxtLink to="/" class="btn-primary">返回工作台</NuxtLink>
    </div>

    <div v-else class="admin-page">
      <header class="admin-head">
        <div>
          <h1 class="page-title">管理员控制台</h1>
          <p class="page-subtitle">配置多模态视觉大模型、小团队成员与邀请码、系统安全参数</p>
        </div>
        <div class="head-actions">
          <button class="btn-secondary" :disabled="loadingStats" @click="loadAll">
            刷新数据
          </button>
          <button v-if="activeTab === 'llm'" class="btn-primary" @click="openCreateProvider">
            + 新增模型
          </button>
          <button v-else-if="activeTab === 'members'" class="btn-primary" @click="openCreateUser">
            + 新建成员
          </button>
        </div>
      </header>

      <!-- KPI 概览 -->
      <section class="stat-row">
        <div class="stat-box">
          <div class="stat-label">团队成员</div>
          <div class="stat-val">{{ stats?.user_count ?? '-' }}</div>
          <div class="stat-sub">已初始化独立默认事件簿</div>
        </div>
        <div class="stat-box">
          <div class="stat-label">事件簿 / 事件</div>
          <div class="stat-val">
            {{ stats ? `${stats.book_count} / ${stats.event_count}` : '-' }}
          </div>
          <div class="stat-sub">
            待办完成 {{ stats ? `${stats.todo_done} / ${stats.todo_total}` : '-' }}
          </div>
        </div>
        <div class="stat-box">
          <div class="stat-label">留存原图与占用</div>
          <div class="stat-val">{{ stats ? formatBytes(stats.storage_bytes) : '-' }}</div>
          <div class="stat-sub">共 {{ stats?.image_count ?? 0 }} 张原图留存</div>
        </div>
        <div class="stat-box">
          <div class="stat-label">AI 成功率 / Token</div>
          <div class="stat-val stat-val-green">{{ aiSuccessRate }}</div>
          <div class="stat-sub">
            累计消耗 {{ formatNumber(stats?.ai_tokens_total) }} Tokens（成功 {{ stats?.ai_completed ?? 0 }} / 失败 {{ stats?.ai_failed ?? 0 }}）
          </div>
        </div>
      </section>

      <!-- 导航 Tab -->
      <div class="tab-bar">
        <div class="seg">
          <button :class="{ active: activeTab === 'llm' }" @click="activeTab = 'llm'">
            大模型服务配置 ({{ providers.length }})
          </button>
          <button :class="{ active: activeTab === 'members' }" @click="activeTab = 'members'">
            成员与邀请码 ({{ users.length }})
          </button>
          <button :class="{ active: activeTab === 'settings' }" @click="activeTab = 'settings'">
            系统参数
          </button>
        </div>
      </div>

      <!-- Tab 1: 大模型服务配置 -->
      <section v-if="activeTab === 'llm'" class="section-box">
        <div class="section-head">
          <div>
            <h2 class="section-title">OpenAI 兼容全模态大模型服务</h2>
            <p class="section-desc">
              推荐接入支持「文字 + 图片 + 音频」的全模态模型（如阿里云百炼 <code>qwen3.8-omni-flash</code>），API Key 经 Fernet 加密存储；启用默认模型后，成员记录事件时默认自动提取总结、关键信息与待办。
            </p>
          </div>
          <button class="btn-primary" @click="openCreateProvider">+ 新增模型</button>
        </div>

        <div v-if="loadingProviders && !providers.length" class="empty-hint">正在加载模型配置...</div>
        <div v-else-if="!providers.length" class="empty-hint">
          尚未配置大模型服务。点击右上角「+ 新增模型」，推荐使用支持图片与音频的全模态模型（例如 <code>qwen3.8-omni-flash</code>）。
        </div>

        <div v-else class="provider-list">
          <article
            v-for="item in providers"
            :key="item.id"
            class="model-row"
            :class="{ 'is-default': item.is_default, disabled: !item.is_enabled }"
          >
            <div class="model-top">
              <div class="model-title-wrap">
                <span class="model-name">{{ item.name }}</span>
                <span v-if="item.is_default" class="mode-pill ai">默认模型</span>
                <span v-if="!item.is_enabled" class="mode-pill muted">已停用</span>
                <span class="mono-chip">{{ item.model_name }}</span>
              </div>
              <div class="model-actions">
                <button
                  class="btn-secondary btn-sm"
                  :disabled="testingId === item.id"
                  @click="testProvider(item)"
                >
                  {{ testingId === item.id ? '测试中...' : '测试模型连通性' }}
                </button>
                <button
                  v-if="!item.is_default"
                  class="btn-secondary btn-sm"
                  @click="setDefaultProvider(item)"
                >
                  设为默认
                </button>
                <button class="btn-text" @click="toggleProviderEnabled(item)">
                  {{ item.is_enabled ? '停用' : '启用' }}
                </button>
                <button class="btn-text" @click="openEditProvider(item)">编辑</button>
                <button class="btn-text danger" @click="deleteProvider(item)">删除</button>
              </div>
            </div>

            <div class="model-meta">
              <span class="mono-text">{{ item.base_url }}</span>
              <span>·</span>
              <span>Key: <code class="mono-text">{{ item.api_key_masked || '(无)' }}</code></span>
              <span>·</span>
              <span>最长边 {{ item.max_image_edge }}px</span>
              <span>·</span>
              <span>超时 {{ item.timeout_seconds }}s</span>
            </div>

            <!-- 连通性测试结果 -->
            <div
              v-if="testResults[item.id]"
              class="test-result"
              :class="testResults[item.id]?.ok ? 'ok' : 'fail'"
            >
              <div class="test-result-head">
                <strong>{{ testResults[item.id]?.ok ? '✓ 连通性测试成功' : '✕ 连通性测试失败' }}</strong>
                <span v-if="testResults[item.id]?.duration_ms" class="mono-text">
                  耗时 {{ testResults[item.id]?.duration_ms }} ms
                </span>
              </div>
              <div class="test-result-msg">{{ testResults[item.id]?.message }}</div>
              <pre v-if="testResults[item.id]?.sample_output" class="test-sample">{{ testResults[item.id]?.sample_output }}</pre>
            </div>
          </article>
        </div>
      </section>

      <!-- Tab 2: 成员与邀请码 -->
      <section v-if="activeTab === 'members'" class="members-grid">
        <!-- 成员列表 -->
        <div class="section-box">
          <div class="section-head">
            <div>
              <h2 class="section-title">成员账号管理 ({{ users.length }})</h2>
              <p class="section-desc">管理员可在此创建其他成员或管理员账号，每个账号独立拥有个人空间与默认事件簿</p>
            </div>
            <button class="btn-primary btn-sm" @click="openCreateUser">+ 创建账号</button>
          </div>

          <div v-if="loadingUsers && !users.length" class="empty-hint">加载成员列表...</div>
          <div v-else class="user-list">
            <div v-for="member in users" :key="member.id" class="user-row" :class="{ inactive: !member.is_active }">
              <div class="user-left">
                <div class="avatar">{{ (member.display_name || member.username).slice(0, 1).toUpperCase() }}</div>
                <div class="user-info">
                  <div class="user-name-line">
                    <span class="user-display">{{ member.display_name }}</span>
                    <span class="mono-sub">@{{ member.username }}</span>
                    <span class="mode-pill" :class="{ ai: member.role === 'admin' }">
                      {{ member.role === 'admin' ? '管理员' : '成员' }}
                    </span>
                    <span v-if="!member.is_active" class="mode-pill danger">已停用</span>
                  </div>
                  <div class="user-stats">
                    <span>事件簿 {{ member.book_count }}</span>
                    <span>·</span>
                    <span>事件 {{ member.event_count }}</span>
                    <span>·</span>
                    <span>待办 {{ member.todo_count }}</span>
                    <span>·</span>
                    <span>加入于 {{ formatDate(member.created_at) }}</span>
                  </div>
                </div>
              </div>

              <div class="user-actions">
                <select
                  class="select select-sm"
                  :value="member.role"
                  :disabled="member.id === user?.id"
                  @change="changeUserRole(member, ($event.target as HTMLSelectElement).value as 'admin' | 'member')"
                >
                  <option value="member">成员</option>
                  <option value="admin">管理员</option>
                </select>
                <button class="btn-text" @click="openResetPassword(member)">重置密码</button>
                <button
                  class="btn-text"
                  :class="member.is_active ? 'danger' : 'ok'"
                  :disabled="member.id === user?.id"
                  @click="toggleUserActive(member)"
                >
                  {{ member.is_active ? '停用' : '启用' }}
                </button>
              </div>
            </div>
          </div>
        </div>

        <!-- 团队邀请码 -->
        <div class="section-box">
          <div class="section-head">
            <div>
              <h2 class="section-title">团队邀请码</h2>
              <p class="section-desc">当注册模式为“邀请码注册”时，新成员可凭有效邀请码自助注册</p>
            </div>
          </div>

          <form class="invite-creator" @submit.prevent="createInvite">
            <div class="invite-field">
              <label class="field-label">可用次数</label>
              <input v-model.number="inviteForm.max_uses" class="input" type="number" min="1" max="1000">
            </div>
            <div class="invite-field">
              <label class="field-label">有效天数（留空永久）</label>
              <input v-model.number="inviteForm.expires_days" class="input" type="number" min="1" max="3650" placeholder="30">
            </div>
            <button class="btn-primary btn-sm" type="submit" :disabled="creatingInvite">
              {{ creatingInvite ? '生成中...' : '生成邀请码' }}
            </button>
          </form>

          <div v-if="loadingInvites && !invites.length" class="empty-hint">加载邀请码...</div>
          <div v-else-if="!invites.length" class="empty-hint">暂无邀请码，点击上方按钮生成</div>

          <div v-else class="invite-list">
            <div v-for="inv in invites" :key="inv.code" class="invite-row">
              <div class="invite-info">
                <div class="invite-code">{{ inv.code }}</div>
                <div class="invite-meta">
                  <span>已用 {{ inv.used_count }} / {{ inv.max_uses }}</span>
                  <span>·</span>
                  <span>到期：{{ formatDate(inv.expires_at) }}</span>
                </div>
              </div>
              <div class="invite-actions">
                <button class="btn-secondary btn-sm" @click="copyInvite(inv.code)">复制</button>
                <button class="btn-text danger" @click="deleteInvite(inv.code)">作废</button>
              </div>
            </div>
          </div>
        </div>
      </section>

      <!-- Tab 3: 系统参数 -->
      <section v-if="activeTab === 'settings'" class="section-box settings-box">
        <div class="section-head">
          <div>
            <h2 class="section-title">系统参数配置</h2>
            <p class="section-desc">控制团队注册入口策略以及单次事件图片上传配额</p>
          </div>
        </div>

        <div v-if="loadingSettings" class="empty-hint">加载系统参数...</div>

        <form v-else class="form-stack" @submit.prevent="saveSystemSettings">
          <div class="field">
            <label class="field-label">成员注册策略</label>
            <div class="reg-grid">
              <button
                type="button"
                class="mode-option"
                :class="{ selected: systemSettings.registration_mode === 'admin_only' }"
                @click="systemSettings.registration_mode = 'admin_only'"
              >
                <div class="mode-title">仅管理员创建（推荐）</div>
                <div class="mode-desc">关闭前台注册入口，仅管理员在后台创建其他账号</div>
              </button>
              <button
                type="button"
                class="mode-option"
                :class="{ selected: systemSettings.registration_mode === 'invite_only' }"
                @click="systemSettings.registration_mode = 'invite_only'"
              >
                <div class="mode-title">邀请码注册</div>
                <div class="mode-desc">小团队凭有效邀请码自助注册账号</div>
              </button>
              <button
                type="button"
                class="mode-option"
                :class="{ selected: systemSettings.registration_mode === 'open' }"
                @click="systemSettings.registration_mode = 'open'"
              >
                <div class="mode-title">开放注册</div>
                <div class="mode-desc">任何访问者均可直接注册使用</div>
              </button>
            </div>
          </div>

          <div class="two-field-row">
            <div class="field">
              <label class="field-label" for="maxImagesInput">单次事件最大上传图片数（1 ~ 20 张）</label>
              <input
                id="maxImagesInput"
                v-model.number="systemSettings.max_images_per_event"
                class="input"
                type="number"
                min="1"
                max="20"
                required
              >
            </div>
            <div class="field">
              <label class="field-label" for="maxSizeInput">单张图片体积上限（1 ~ 50 MB）</label>
              <input
                id="maxSizeInput"
                v-model.number="systemSettings.max_image_size_mb"
                class="input"
                type="number"
                min="1"
                max="50"
                required
              >
            </div>
          </div>

          <div class="form-actions">
            <button class="btn-primary" type="submit" :disabled="savingSettings">
              {{ savingSettings ? '保存中...' : '保存系统参数' }}
            </button>
          </div>
        </form>
      </section>
    </div>

    <!-- 弹窗：新增 / 编辑大模型服务 -->
    <div v-if="showProviderModal" class="modal-mask" @click.self="showProviderModal = false">
      <div class="modal-panel modal-lg">
        <div class="modal-head">
          <h3 class="modal-title">{{ editingProviderId ? '编辑大模型服务' : '新增大模型服务' }}</h3>
          <button class="btn-text" @click="showProviderModal = false">关闭</button>
        </div>

        <div class="omni-tip-box">
          <div class="omni-tip-title">✦ 推荐使用全模态模型（支持文字 + 图片 + 音频）</div>
          <p class="omni-tip-desc">
            FlyTodo 会将事件中的文字、图片与音频附件一并送入大模型分析，请优先配置<strong>全模态模型</strong>，例如阿里云百炼 <code>qwen3.8-omni-flash</code>（Base URL：<code>https://dashscope.aliyuncs.com/compatible-mode/v1</code>）。若仅配置纯视觉模型，将无法解析音频语音内容。
          </p>
        </div>

        <div class="preset-bar">
          <span class="preset-label">快捷预设：</span>
          <button
            v-for="preset in LLM_PRESETS"
            :key="preset.label"
            type="button"
            class="tag-btn"
            @click="applyPreset(preset)"
          >
            {{ preset.label }}
          </button>
        </div>

        <form class="form-stack" @submit.prevent="saveProvider">
          <div class="two-field-row">
            <div class="field">
              <label class="field-label">展示名称 *</label>
              <input v-model="providerForm.name" class="input" placeholder="如：通义千问 Qwen3.8-Omni-Flash" required>
            </div>
            <div class="field">
              <label class="field-label">模型标识 (Model) *</label>
              <input v-model="providerForm.model_name" class="input" placeholder="如：qwen3.8-omni-flash" required>
            </div>
          </div>

          <div class="field">
            <label class="field-label">接口根地址 (Base URL) *</label>
            <input
              v-model="providerForm.base_url"
              class="input"
              placeholder="如：https://dashscope.aliyuncs.com/compatible-mode/v1"
              required
            >
          </div>

          <div class="field">
            <label class="field-label">
              <span>API Key {{ editingProviderId ? '（留空则保持原有密钥不变）' : '（本地 Ollama 可留空）' }}</span>
            </label>
            <input
              v-model="providerForm.api_key"
              class="input"
              type="password"
              autocomplete="off"
              :placeholder="editingProviderId ? '如需更换请输入新的 API Key' : 'sk-...'"
            >
          </div>

          <div class="two-field-row">
            <div class="field">
              <label class="field-label">推理图片最大边长（512 ~ 4096 px）</label>
              <input v-model.number="providerForm.max_image_edge" class="input" type="number" min="512" max="4096">
            </div>
            <div class="field">
              <label class="field-label">单次超时秒数（10 ~ 300 s）</label>
              <input v-model.number="providerForm.timeout_seconds" class="input" type="number" min="10" max="300">
            </div>
          </div>

          <div class="field">
            <label class="field-label">自定义系统 Prompt（可选，留空使用内置全模态结构化模板）</label>
            <textarea
              v-model="providerForm.system_prompt"
              class="textarea"
              rows="3"
              placeholder="可补充团队特定术语、关键信息提取字段或待办偏好..."
            />
          </div>

          <div class="checkbox-row">
            <label class="check-label">
              <input v-model="providerForm.is_default" type="checkbox">
              <span>设为系统默认全模态模型</span>
            </label>
            <label class="check-label">
              <input v-model="providerForm.is_enabled" type="checkbox">
              <span>启用此模型</span>
            </label>
          </div>

          <div class="modal-foot">
            <button type="button" class="btn-secondary" @click="showProviderModal = false">取消</button>
            <button type="submit" class="btn-primary" :disabled="savingProvider">
              {{ savingProvider ? '保存中...' : '保存配置' }}
            </button>
          </div>
        </form>
      </div>
    </div>

    <!-- 弹窗：新建成员 -->
    <div v-if="showUserModal" class="modal-mask" @click.self="showUserModal = false">
      <div class="modal-panel">
        <div class="modal-head">
          <h3 class="modal-title">创建新账号</h3>
          <button class="btn-text" @click="showUserModal = false">关闭</button>
        </div>

        <form class="form-stack" @submit.prevent="createUser">
          <div class="field">
            <label class="field-label">登录用户名 *</label>
            <input v-model="userForm.username" class="input" minlength="2" maxlength="64" placeholder="如：linwei" required>
          </div>
          <div class="field">
            <label class="field-label">显示昵称 *</label>
            <input v-model="userForm.display_name" class="input" maxlength="64" placeholder="如：林伟" required>
          </div>
          <div class="field">
            <label class="field-label">初始密码 *</label>
            <input v-model="userForm.password" class="input" type="password" minlength="6" placeholder="至少 6 位" required>
          </div>
          <div class="two-field-row">
            <div class="field">
              <label class="field-label">角色</label>
              <select v-model="userForm.role" class="select">
                <option value="member">普通成员</option>
                <option value="admin">管理员</option>
              </select>
            </div>
            <div class="field">
              <label class="field-label">默认时区</label>
              <input v-model="userForm.timezone" class="input" placeholder="Asia/Shanghai">
            </div>
          </div>

          <div class="modal-foot">
            <button type="button" class="btn-secondary" @click="showUserModal = false">取消</button>
            <button type="submit" class="btn-primary" :disabled="savingUser">
              {{ savingUser ? '创建中...' : '创建成员' }}
            </button>
          </div>
        </form>
      </div>
    </div>

    <!-- 弹窗：重置成员密码 -->
    <div v-if="showResetPwdModal && resetTargetUser" class="modal-mask" @click.self="showResetPwdModal = false">
      <div class="modal-panel">
        <div class="modal-head">
          <h3 class="modal-title">重置成员密码</h3>
          <button class="btn-text" @click="showResetPwdModal = false">关闭</button>
        </div>
        <p class="modal-desc">
          正在为 <strong>{{ resetTargetUser.display_name }}</strong> (@{{ resetTargetUser.username }}) 设置新密码。
        </p>
        <form class="form-stack" @submit.prevent="confirmResetPassword">
          <div class="field">
            <label class="field-label">新密码（至少 6 位）</label>
            <input v-model="resetNewPassword" class="input" type="password" minlength="6" placeholder="输入新密码" required>
          </div>
          <div class="modal-foot">
            <button type="button" class="btn-secondary" @click="showResetPwdModal = false">取消</button>
            <button type="submit" class="btn-primary" :disabled="resettingPwd">
              {{ resettingPwd ? '重置中...' : '确认重置' }}
            </button>
          </div>
        </form>
      </div>
    </div>
  </AppShell>
</template>

<style scoped>
.denied-box {
  max-width: 460px;
  margin: 80px auto;
  padding: 28px;
  text-align: center;
  background: var(--bg-surface);
  border: 1px solid var(--line);
  border-radius: 14px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
}

.denied-title {
  font-size: 17px;
  font-weight: 600;
  color: var(--ink-1);
  margin: 0;
}

.denied-desc {
  font-size: 12.5px;
  color: var(--ink-3);
  margin: 0 0 8px;
}

.omni-tip-box {
  padding: 10px 13px;
  border-radius: 10px;
  background: var(--accent-blue-soft);
  border: 1px solid var(--accent-blue-border);
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.omni-tip-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--accent-blue);
}

.omni-tip-desc {
  margin: 0;
  font-size: 12px;
  line-height: 1.6;
  color: var(--ink-2);
}

.omni-tip-desc code,
.section-desc code,
.empty-hint code {
  font-family: var(--mono);
  font-size: 11.5px;
  padding: 1px 5px;
  border-radius: 5px;
  background: var(--bg-surface);
  color: var(--ink-1);
}

.admin-page {
  padding: 24px 28px 36px;
  display: flex;
  flex-direction: column;
  gap: 18px;
  max-width: 1180px;
  margin: 0 auto;
}

.admin-head {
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

.head-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.stat-row {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.stat-box {
  padding: 14px 16px;
  border-radius: 10px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.stat-label {
  font-size: 11.5px;
  color: var(--ink-3);
}

.stat-val {
  font-size: 22px;
  font-weight: 600;
  color: var(--ink-1);
  letter-spacing: -0.02em;
}

.stat-val-green {
  color: var(--green);
}

.stat-sub {
  font-size: 11px;
  color: var(--ink-3);
}

.tab-bar {
  display: flex;
  align-items: center;
}

.seg {
  display: inline-flex;
  background: var(--bg-subtle);
  padding: 3px;
  border-radius: 9px;
  border: 1px solid var(--line);
  gap: 2px;
}

.seg button {
  appearance: none;
  border: none;
  background: transparent;
  color: var(--ink-3);
  padding: 6px 13px;
  border-radius: 7px;
  font-size: 12.5px;
  font-weight: 500;
  cursor: pointer;
  white-space: nowrap;
  transition: background 0.15s ease, color 0.15s ease;
}

.seg button:hover {
  color: var(--ink-1);
}

.seg button.active {
  background: var(--bg-surface);
  color: var(--ink-1);
  box-shadow: var(--shadow-pill, 0 1px 3px rgba(0, 0, 0, 0.12));
}

.section-box {
  background: var(--bg-surface);
  border: 1px solid var(--line);
  border-radius: 12px;
  padding: 18px 20px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.section-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.section-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ink-1);
  margin: 0;
}

.section-desc {
  font-size: 12px;
  color: var(--ink-3);
  margin: 3px 0 0;
}

.provider-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.model-row {
  padding: 14px 16px;
  border-radius: 10px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.model-row.is-default {
  background: var(--accent-blue-soft);
  border-color: var(--accent-blue);
}

.model-row.disabled {
  opacity: 0.72;
}

.model-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.model-title-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.model-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--ink-1);
}

.mono-chip {
  font-family: var(--mono, ui-monospace, monospace);
  font-size: 11px;
  padding: 2px 7px;
  border-radius: 6px;
  background: var(--bg-surface);
  border: 1px solid var(--line);
  color: var(--ink-2);
}

.model-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.model-meta {
  font-size: 11.5px;
  color: var(--ink-2);
  display: flex;
  align-items: center;
  gap: 7px;
  flex-wrap: wrap;
}

.mono-text {
  font-family: var(--mono, ui-monospace, monospace);
}

.test-result {
  padding: 10px 12px;
  border-radius: 8px;
  font-size: 12px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  border: 1px solid var(--line);
  background: var(--bg-surface);
}

.test-result.ok {
  border-color: color-mix(in srgb, var(--green) 45%, transparent);
}

.test-result.fail {
  border-color: color-mix(in srgb, var(--red) 45%, transparent);
}

.test-result-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.test-result.ok .test-result-head strong {
  color: var(--green);
}

.test-result.fail .test-result-head strong {
  color: var(--red);
}

.test-result-msg {
  color: var(--ink-2);
}

.test-sample {
  margin: 4px 0 0;
  padding: 8px 10px;
  border-radius: 6px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
  color: var(--ink-2);
  font-family: var(--mono, ui-monospace, monospace);
  font-size: 11px;
  white-space: pre-wrap;
  word-break: break-word;
  max-height: 150px;
  overflow: auto;
}

.members-grid {
  display: grid;
  grid-template-columns: 1.45fr 1fr;
  gap: 16px;
  align-items: start;
}

.user-list,
.invite-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.user-row {
  padding: 11px 13px;
  border-radius: 10px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.user-row.inactive {
  opacity: 0.65;
}

.user-left {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.avatar {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background: var(--bg-hover);
  border: 1px solid var(--line);
  color: var(--ink-1);
  font-size: 12px;
  font-weight: 600;
  display: grid;
  place-items: center;
  flex-shrink: 0;
}

.user-info {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.user-name-line {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.user-display {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-1);
}

.mono-sub {
  font-family: var(--mono, ui-monospace, monospace);
  font-size: 11.5px;
  color: var(--ink-3);
}

.user-stats {
  font-size: 11px;
  color: var(--ink-3);
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.user-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.invite-creator {
  display: grid;
  grid-template-columns: 1fr 1fr auto;
  gap: 8px;
  align-items: end;
  padding: 12px;
  border-radius: 10px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
}

.invite-field {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.invite-row {
  padding: 10px 12px;
  border-radius: 9px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.invite-code {
  font-family: var(--mono, ui-monospace, monospace);
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-1);
}

.invite-meta {
  font-size: 11px;
  color: var(--ink-3);
  display: flex;
  gap: 6px;
  margin-top: 2px;
}

.invite-actions {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
}

.settings-box {
  max-width: 780px;
}

.reg-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}

.mode-option {
  appearance: none;
  text-align: left;
  padding: 12px 13px;
  border-radius: 10px;
  border: 1.5px solid var(--line);
  background: var(--bg-subtle);
  cursor: pointer;
  transition: border-color 0.15s ease, background 0.15s ease;
}

.mode-option:hover {
  background: var(--bg-hover);
}

.mode-option.selected {
  border-color: var(--accent-blue);
  background: var(--accent-blue-soft);
}

.mode-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-1);
}

.mode-option.selected .mode-title {
  color: var(--accent-blue);
}

.mode-desc {
  font-size: 11.5px;
  color: var(--ink-3);
  margin-top: 4px;
  line-height: 1.45;
}

.mode-pill {
  font-size: 11px;
  padding: 1px 7px;
  border-radius: 999px;
  background: var(--bg-hover);
  color: var(--ink-2);
}

.mode-pill.ai {
  background: var(--accent-blue-soft);
  color: var(--accent-blue);
}

.mode-pill.muted {
  color: var(--ink-3);
}

.mode-pill.danger {
  background: color-mix(in srgb, var(--red) 12%, transparent);
  color: var(--red);
}

.form-stack {
  display: flex;
  flex-direction: column;
  gap: 13px;
}

.two-field-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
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
}

.input,
.textarea,
.select {
  width: 100%;
  border: 1px solid var(--line-strong);
  border-radius: 8px;
  padding: 8px 11px;
  font-size: 12.5px;
  color: var(--ink-1);
  background: var(--bg-subtle);
  outline: none;
  font-family: inherit;
}

.input:focus,
.textarea:focus,
.select:focus {
  border-color: var(--accent-blue);
  box-shadow: 0 0 0 3px var(--accent-blue-soft);
}

.select-sm {
  width: auto;
  padding: 4px 8px;
  font-size: 11.5px;
}

.preset-bar {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.preset-label {
  font-size: 12px;
  color: var(--ink-3);
}

.tag-btn {
  appearance: none;
  border: 1px solid var(--line-strong);
  background: var(--bg-subtle);
  color: var(--ink-2);
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 11.5px;
  cursor: pointer;
}

.tag-btn:hover {
  background: var(--accent-blue-soft);
  border-color: var(--accent-blue);
  color: var(--accent-blue);
}

.checkbox-row {
  display: flex;
  align-items: center;
  gap: 18px;
  flex-wrap: wrap;
}

.check-label {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  font-size: 12.5px;
  color: var(--ink-2);
  cursor: pointer;
}

.form-actions {
  display: flex;
  justify-content: flex-end;
  padding-top: 4px;
}

.empty-hint {
  padding: 24px 12px;
  text-align: center;
  font-size: 12.5px;
  color: var(--ink-3);
}

/* 弹窗 */
.modal-mask {
  position: fixed;
  inset: 0;
  z-index: 60;
  background: rgba(0, 0, 0, 0.48);
  display: grid;
  place-items: center;
  padding: 16px;
}

.modal-panel {
  width: 100%;
  max-width: 460px;
  max-height: 90vh;
  overflow-y: auto;
  background: var(--bg-surface);
  border: 1px solid var(--line);
  border-radius: 14px;
  padding: 20px 22px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.modal-lg {
  max-width: 600px;
}

.modal-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.modal-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ink-1);
  margin: 0;
}

.modal-desc {
  font-size: 12.5px;
  color: var(--ink-2);
  margin: 0;
}

.modal-foot {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 6px;
}

/* 按钮 */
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
  text-decoration: none;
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
}

.btn-secondary:hover:not(:disabled) {
  background: var(--bg-hover);
  color: var(--ink-1);
}

.btn-sm {
  padding: 5px 10px;
  font-size: 11.5px;
}

.btn-text {
  appearance: none;
  border: none;
  background: transparent;
  color: var(--ink-3);
  font-size: 12px;
  cursor: pointer;
  padding: 4px 7px;
  border-radius: 6px;
  white-space: nowrap;
}

.btn-text:hover:not(:disabled) {
  background: var(--bg-hover);
  color: var(--ink-1);
}

.btn-text.danger {
  color: var(--red);
}

.btn-text.ok {
  color: var(--green);
}

.btn-text:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

@media (max-width: 900px) {
  .stat-row {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .members-grid,
  .reg-grid,
  .two-field-row {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 768px) {
  .admin-page {
    padding: 2px 0 16px;
    gap: 14px;
  }

  .tab-bar {
    overflow-x: auto;
    -webkit-overflow-scrolling: touch;
    scrollbar-width: none;
  }

  .tab-bar::-webkit-scrollbar {
    display: none;
  }

  .section-head {
    flex-direction: column;
    align-items: stretch;
    gap: 10px;
  }

  .model-top {
    flex-direction: column;
    align-items: stretch;
    gap: 10px;
  }

  .model-actions {
    justify-content: flex-start;
    flex-wrap: wrap;
  }

  .user-row,
  .invite-row {
    flex-direction: column;
    align-items: flex-start;
    gap: 10px;
  }

  .user-actions,
  .invite-actions {
    width: 100%;
    justify-content: flex-end;
    flex-wrap: wrap;
  }

  .invite-creator {
    grid-template-columns: 1fr;
  }

  .modal-mask {
    padding: 0;
    align-items: flex-end;
  }

  .modal-panel,
  .modal-lg {
    max-width: 100%;
    max-height: 92dvh;
    border-radius: 18px 18px 0 0;
    border-bottom: none;
    padding: 18px 16px calc(18px + env(safe-area-inset-bottom, 0px));
  }
}
</style>
