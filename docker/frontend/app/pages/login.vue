<template>
  <div class="login-page center-stage">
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

    <form class="clean-panel login-card" @submit.prevent="handleSubmit">
      <div class="login-head">
        <BrandLogo :size="48" style="margin: 0 auto 12px;" />
        <h1 class="login-title">{{ isRegister ? '创建 FlyTodo 账户' : '登录 FlyTodo' }}</h1>
        <p class="login-sub">
          {{ isRegister ? '加入团队空间，图片与待办私有化管理' : '多模态图片驱动的事件簿与待办工作台' }}
        </p>
      </div>

      <div v-if="canRegister" class="seg mode-tabs">
        <button
          type="button"
          :class="{ active: !isRegister }"
          @click="switchMode(false)"
        >
          账号登录
        </button>
        <button
          type="button"
          :class="{ active: isRegister }"
          @click="switchMode(true)"
        >
          {{ needInviteCode ? '邀请码注册' : '注册新账户' }}
        </button>
      </div>

      <div class="form-stack">
        <div class="field">
          <label class="field-label" for="auth-username">用户名</label>
          <input
            id="auth-username"
            v-model="form.username"
            type="text"
            minlength="1"
            maxlength="64"
            autocomplete="username"
            class="input"
            placeholder="请输入用户名"
            required
          />
        </div>

        <div v-if="isRegister" class="field">
          <label class="field-label" for="auth-display-name">显示名称</label>
          <input
            id="auth-display-name"
            v-model="form.display_name"
            type="text"
            minlength="1"
            maxlength="64"
            class="input"
            placeholder="在界面中展示的昵称"
            required
          />
        </div>

        <div class="field">
          <label class="field-label" for="auth-password">
            <span>密码</span>
            <span v-if="isRegister" class="field-hint">至少 6 位</span>
          </label>
          <input
            id="auth-password"
            v-model="form.password"
            type="password"
            :minlength="isRegister ? 6 : 1"
            maxlength="128"
            :autocomplete="isRegister ? 'new-password' : 'current-password'"
            class="input"
            placeholder="请输入密码"
            required
          />
        </div>

        <div v-if="isRegister" class="field">
          <label class="field-label" for="auth-confirm">确认密码</label>
          <input
            id="auth-confirm"
            v-model="form.confirmPassword"
            type="password"
            minlength="6"
            maxlength="128"
            autocomplete="new-password"
            class="input"
            placeholder="再次输入密码"
            required
          />
        </div>

        <div v-if="isRegister && needInviteCode" class="field">
          <label class="field-label" for="auth-invite">
            <span>团队邀请码</span>
            <span class="field-hint">请联系管理员获取</span>
          </label>
          <input
            id="auth-invite"
            v-model="form.invite_code"
            type="text"
            maxlength="32"
            class="input mono"
            placeholder="例如：FLY-XXXX"
            required
          />
        </div>
      </div>

      <p v-if="errorMsg" class="error-banner">{{ errorMsg }}</p>

      <button type="submit" class="btn-primary submit-btn" :disabled="submitting">
        <span v-if="submitting" class="spinner" />
        <span>{{ isRegister ? '注册并进入工作台' : '登录' }}</span>
      </button>

      <p v-if="!canRegister" class="login-footnote">
        当前实例仅允许管理员在后台创建成员账号
      </p>
    </form>
  </div>
</template>

<script setup lang="ts">
const router = useRouter()
const { systemInfo, login, register } = useAuth()
const { mode, setTheme } = useTheme()
const toast = useToast()

const isRegister = ref(false)
const submitting = ref(false)
const errorMsg = ref('')

const form = reactive({
  username: '',
  display_name: '',
  password: '',
  confirmPassword: '',
  invite_code: '',
})

const canRegister = computed(
  () => systemInfo.value?.registration_mode && systemInfo.value.registration_mode !== 'admin_only',
)

const needInviteCode = computed(
  () => systemInfo.value?.registration_mode === 'invite_only',
)

const switchMode = (nextRegister: boolean) => {
  isRegister.value = nextRegister
  errorMsg.value = ''
}

const handleSubmit = async () => {
  errorMsg.value = ''
  const username = form.username.trim()
  if (!username || !form.password) {
    errorMsg.value = '请输入用户名和密码'
    return
  }

  if (isRegister.value) {
    if (username.length < 2) {
      errorMsg.value = '用户名至少需要 2 个字符'
      return
    }
    if (!form.display_name.trim()) {
      errorMsg.value = '请填写显示名称'
      return
    }
    if (form.password.length < 6) {
      errorMsg.value = '密码长度至少为 6 位'
      return
    }
    if (form.password !== form.confirmPassword) {
      errorMsg.value = '两次输入的密码不一致'
      return
    }
    if (needInviteCode.value && !form.invite_code.trim()) {
      errorMsg.value = '请输入有效的团队邀请码'
      return
    }
  }

  submitting.value = true
  try {
    if (isRegister.value) {
      await register({
        username,
        display_name: form.display_name.trim(),
        password: form.password,
        invite_code: form.invite_code.trim(),
      })
      toast.success('注册成功，欢迎使用 FlyTodo')
    } else {
      await login({
        username,
        password: form.password,
      })
      toast.success('登录成功')
    }
    await router.replace('/')
  } catch (err) {
    errorMsg.value = err instanceof Error ? err.message : isRegister.value ? '注册失败' : '登录失败'
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.login-page {
  position: relative;
}

.top-theme-bar {
  position: fixed;
  top: 18px;
  right: 20px;
  z-index: 20;
}

.login-card {
  max-width: 396px;
  padding: 28px 28px 26px;
}

.login-head {
  text-align: center;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 5px;
}

.login-logo {
  width: 38px;
  height: 38px;
  border-radius: 10px;
  font-size: 18px;
  margin-bottom: 6px;
}

.login-title {
  font-size: 19px;
  font-weight: 600;
  letter-spacing: -0.02em;
  color: var(--ink-1);
}

.login-sub {
  font-size: 12.5px;
  color: var(--ink-3);
}

.mode-tabs {
  display: grid;
  grid-template-columns: 1fr 1fr;
  width: 100%;
}

.mode-tabs button {
  padding: 6px 10px;
}

.form-stack {
  display: flex;
  flex-direction: column;
  gap: 13px;
}

.error-banner {
  padding: 9px 12px;
  border-radius: 8px;
  background: var(--red-soft);
  color: var(--red);
  font-size: 12px;
}

.submit-btn {
  width: 100%;
  padding: 9px 14px;
}

.login-footnote {
  text-align: center;
  font-size: 11.5px;
  color: var(--ink-3);
}
</style>
