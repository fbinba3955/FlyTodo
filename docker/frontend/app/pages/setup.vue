<template>
  <div class="setup-page center-stage">
    <div class="top-theme-bar">
      <div class="theme-switch" role="group" aria-label="主题切换">
        <button
          type="button"
          class="theme-btn"
          :class="{ active: mode === 'light' }"
          @click="setTheme('light')"
        >
          ☀ 浅色
        </button>
        <button
          type="button"
          class="theme-btn"
          :class="{ active: mode === 'dark' }"
          @click="setTheme('dark')"
        >
          ☾ 深色
        </button>
        <button
          type="button"
          class="theme-btn"
          :class="{ active: mode === 'system' }"
          @click="setTheme('system')"
        >
          系统
        </button>
      </div>
    </div>

    <!-- Step 1: 创建首个管理员 -->
    <form
      v-if="step === 1"
      class="clean-panel setup-card"
      @submit.prevent="handleBootstrap"
    >
      <div class="setup-head">
        <BrandLogo :size="48" style="margin: 0 auto 12px;" />
        <h1 class="setup-title">欢迎使用 FlyTodo</h1>
        <p class="setup-sub">创建首个管理员账户以完成私有化实例初始化</p>
        <div class="step-dots">
          <span class="step-pill active">1. 创建管理员</span>
          <span class="step-sep">→</span>
          <span class="step-pill">2. 配置视觉模型（可选）</span>
        </div>
      </div>

      <div class="form-stack">
        <div class="field">
          <label class="field-label" for="setup-username">管理员用户名</label>
          <input
            id="setup-username"
            v-model="adminForm.username"
            type="text"
            minlength="2"
            maxlength="64"
            autocomplete="username"
            class="input"
            placeholder="例如：admin"
            required
          />
        </div>

        <div class="field">
          <label class="field-label" for="setup-display-name">显示名称</label>
          <input
            id="setup-display-name"
            v-model="adminForm.display_name"
            type="text"
            minlength="1"
            maxlength="64"
            class="input"
            placeholder="例如：系统管理员"
            required
          />
        </div>

        <div class="field">
          <label class="field-label" for="setup-password">
            <span>登录密码</span>
            <span class="field-hint">至少 6 位</span>
          </label>
          <input
            id="setup-password"
            v-model="adminForm.password"
            type="password"
            minlength="6"
            maxlength="128"
            autocomplete="new-password"
            class="input"
            placeholder="请输入安全密码"
            required
          />
        </div>

        <div class="field">
          <label class="field-label" for="setup-confirm">确认密码</label>
          <input
            id="setup-confirm"
            v-model="adminForm.confirmPassword"
            type="password"
            minlength="6"
            maxlength="128"
            autocomplete="new-password"
            class="input"
            placeholder="再次输入密码"
            required
          />
        </div>
      </div>

      <p v-if="errorMsg" class="error-banner">{{ errorMsg }}</p>

      <button type="submit" class="btn-primary submit-btn" :disabled="submitting">
        <span v-if="submitting" class="spinner" />
        <span>创建管理员并继续</span>
      </button>

      <p class="setup-footnote">
        初始化完成后将自动生成默认事件簿，并永久锁定此初始化页面
      </p>
    </form>

    <!-- Step 2: 可选配置首个多模态大模型 -->
    <form
      v-else
      class="clean-panel setup-card wide"
      @submit.prevent="handleSaveAndTestLlm"
    >
      <div class="setup-head">
        <BrandLogo :size="48" style="margin: 0 auto 12px;" />
        <h1 class="setup-title">配置首个多模态大模型</h1>
        <p class="setup-sub">
          接入 OpenAI 兼容视觉模型后，上传图片将自动总结内容、提取待办并匹配标签
        </p>
        <div class="step-dots">
          <span class="step-pill done">✓ 1. 管理员已就绪</span>
          <span class="step-sep">→</span>
          <span class="step-pill active">2. 配置视觉模型（可选）</span>
        </div>
      </div>

      <div class="form-stack">
        <div class="form-two-col">
          <div class="field">
            <label class="field-label" for="llm-name">显示名称</label>
            <input
              id="llm-name"
              v-model="llmForm.name"
              type="text"
              maxlength="64"
              class="input"
              placeholder="例如：通义千问 Qwen2.5-VL"
              required
            />
          </div>

          <div class="field">
            <label class="field-label" for="llm-model">模型标识</label>
            <input
              id="llm-model"
              v-model="llmForm.model_name"
              type="text"
              maxlength="128"
              class="input mono"
              placeholder="例如：qwen-vl-max / gpt-4o-mini"
              required
            />
          </div>
        </div>

        <div class="field">
          <label class="field-label" for="llm-url">
            <span>API Base URL</span>
            <span class="field-hint">OpenAI 兼容接口根地址</span>
          </label>
          <input
            id="llm-url"
            v-model="llmForm.base_url"
            type="url"
            maxlength="500"
            class="input mono"
            placeholder="https://api.openai.com/v1"
            required
          />
        </div>

        <div class="field">
          <label class="field-label" for="llm-key">
            <span>API Key</span>
            <span class="field-hint">将使用 Fernet 加密存储；本地 Ollama 可留空</span>
          </label>
          <input
            id="llm-key"
            v-model="llmForm.api_key"
            type="password"
            maxlength="500"
            autocomplete="off"
            class="input mono"
            placeholder="sk-..."
          />
        </div>
      </div>

      <div v-if="testResult" class="test-result" :class="testResult.ok ? 'ok' : 'fail'">
        <div class="test-result-head">
          <span>{{ testResult.ok ? '✓ 视觉模型连通性测试通过' : '✕ 连通性测试失败' }}</span>
          <span class="mono">{{ testResult.duration_ms }} ms</span>
        </div>
        <p class="test-result-msg">{{ testResult.message }}</p>
      </div>

      <p v-if="errorMsg" class="error-banner">{{ errorMsg }}</p>

      <div class="setup-actions">
        <button type="button" class="btn-secondary" :disabled="submitting" @click="enterWorkspace">
          跳过，先进入工作台
        </button>

        <div class="setup-actions-right">
          <button type="submit" class="btn-secondary" :disabled="submitting">
            <span v-if="submitting" class="spinner" />
            <span>{{ createdProviderId ? '更新并重新测试' : '保存并测试连接' }}</span>
          </button>

          <button
            v-if="createdProviderId"
            type="button"
            class="btn-primary"
            :disabled="submitting"
            @click="enterWorkspace"
          >
            进入工作台
          </button>
        </div>
      </div>
    </form>
  </div>
</template>

<script setup lang="ts">
import type { LlmProviderItem, LlmTestResponse } from '~/types/api'

const router = useRouter()
const { apiFetch } = useApi()
const { bootstrap, fetchSystemInfo, refreshLlmOptions } = useAuth()
const { mode, setTheme } = useTheme()
const toast = useToast()

const step = ref<1 | 2>(1)
const submitting = ref(false)
const errorMsg = ref('')

const adminForm = reactive({
  username: 'admin',
  display_name: '系统管理员',
  password: '',
  confirmPassword: '',
})

const llmForm = reactive({
  name: '',
  base_url: '',
  api_key: '',
  model_name: '',
})

const createdProviderId = ref<string | null>(null)
const testResult = ref<LlmTestResponse | null>(null)

const handleBootstrap = async () => {
  errorMsg.value = ''
  const username = adminForm.username.trim()
  const displayName = adminForm.display_name.trim()

  if (username.length < 2) {
    errorMsg.value = '用户名至少需要 2 个字符'
    return
  }
  if (!displayName) {
    errorMsg.value = '请填写显示名称'
    return
  }
  if (adminForm.password.length < 6) {
    errorMsg.value = '密码长度至少为 6 位'
    return
  }
  if (adminForm.password !== adminForm.confirmPassword) {
    errorMsg.value = '两次输入的密码不一致'
    return
  }

  submitting.value = true
  try {
    await bootstrap({
      username,
      display_name: displayName,
      password: adminForm.password,
    })
    toast.success('管理员初始化成功')
    step.value = 2
  } catch (err) {
    errorMsg.value = err instanceof Error ? err.message : '初始化失败，请重试'
  } finally {
    submitting.value = false
  }
}

const handleSaveAndTestLlm = async () => {
  errorMsg.value = ''
  testResult.value = null

  if (!llmForm.name.trim() || !llmForm.base_url.trim() || !llmForm.model_name.trim()) {
    errorMsg.value = '请完整填写模型名称、API 地址与模型标识'
    return
  }

  submitting.value = true
  try {
    let provider: LlmProviderItem
    if (!createdProviderId.value) {
      provider = await apiFetch<LlmProviderItem>('/api/v1/admin/llm-providers', {
        method: 'POST',
        body: {
          name: llmForm.name.trim(),
          protocol: 'openai_compatible',
          base_url: llmForm.base_url.trim(),
          api_key: llmForm.api_key.trim(),
          model_name: llmForm.model_name.trim(),
          is_default: true,
          is_enabled: true,
        },
      })
      createdProviderId.value = provider.id
    } else {
      provider = await apiFetch<LlmProviderItem>(
        `/api/v1/admin/llm-providers/${createdProviderId.value}`,
        {
          method: 'PATCH',
          body: {
            name: llmForm.name.trim(),
            base_url: llmForm.base_url.trim(),
            api_key: llmForm.api_key.trim() || undefined,
            model_name: llmForm.model_name.trim(),
            is_default: true,
            is_enabled: true,
          },
        },
      )
    }

    await Promise.allSettled([fetchSystemInfo(true), refreshLlmOptions()])

    const res = await apiFetch<LlmTestResponse>(
      `/api/v1/admin/llm-providers/${provider.id}/test`,
      { method: 'POST' },
    )
    testResult.value = res
    if (res.ok) {
      toast.success('大模型配置成功并通过测试')
    } else {
      toast.error(res.message || '模型测试未通过')
    }
  } catch (err) {
    errorMsg.value = err instanceof Error ? err.message : '保存或测试模型失败'
  } finally {
    submitting.value = false
  }
}

const enterWorkspace = async () => {
  await Promise.allSettled([fetchSystemInfo(true), refreshLlmOptions()])
  await router.replace('/')
}
</script>

<style scoped>
.setup-page {
  position: relative;
}

.top-theme-bar {
  position: fixed;
  top: 18px;
  right: 20px;
  z-index: 20;
}

.setup-card {
  max-width: 420px;
  padding: 28px 30px;
}

.setup-card.wide {
  max-width: 520px;
}

.setup-head {
  text-align: center;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
}

.setup-logo {
  width: 38px;
  height: 38px;
  border-radius: 10px;
  font-size: 18px;
  margin-bottom: 6px;
}

.setup-title {
  font-size: 20px;
  font-weight: 600;
  letter-spacing: -0.02em;
  color: var(--ink-1);
}

.setup-sub {
  font-size: 12.5px;
  color: var(--ink-3);
  max-width: 380px;
}

.step-dots {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-top: 8px;
  font-size: 11px;
  color: var(--ink-3);
}

.step-pill {
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
}

.step-pill.active {
  background: var(--accent-blue-soft);
  border-color: var(--accent-blue-border);
  color: var(--accent-blue);
  font-weight: 500;
}

.step-pill.done {
  background: var(--green-soft);
  color: var(--green);
  border-color: transparent;
}

.step-sep {
  color: var(--ink-3);
}

.form-stack {
  display: flex;
  flex-direction: column;
  gap: 13px;
}

.form-two-col {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.submit-btn {
  width: 100%;
  padding: 9px 14px;
}

.error-banner {
  padding: 9px 12px;
  border-radius: 8px;
  background: var(--red-soft);
  color: var(--red);
  font-size: 12px;
}

.test-result {
  padding: 10px 12px;
  border-radius: 9px;
  font-size: 12px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.test-result.ok {
  background: var(--green-soft);
  color: var(--green);
}

.test-result.fail {
  background: var(--red-soft);
  color: var(--red);
}

.test-result-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-weight: 600;
}

.test-result-msg {
  color: var(--ink-2);
}

.setup-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}

.setup-actions-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.setup-footnote {
  text-align: center;
  font-size: 11px;
  color: var(--ink-3);
}

@media (max-width: 560px) {
  .form-two-col {
    grid-template-columns: 1fr;
  }

  .setup-card {
    padding: 22px 20px;
  }
}
</style>
