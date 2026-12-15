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
        <h1 class="login-title">登录 FlyTodo</h1>
        <p class="login-sub">多模态图片与音频驱动的事件簿与待办工作台</p>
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

        <div class="field">
          <label class="field-label" for="auth-password">密码</label>
          <input
            id="auth-password"
            v-model="form.password"
            type="password"
            minlength="1"
            maxlength="128"
            autocomplete="current-password"
            class="input"
            placeholder="请输入密码"
            required
          />
        </div>
      </div>

      <p v-if="errorMsg" class="error-banner">{{ errorMsg }}</p>

      <button type="submit" class="btn-primary submit-btn" :disabled="submitting">
        <span v-if="submitting" class="spinner" />
        <span>登录</span>
      </button>

      <p class="login-footnote">
        账号由管理员在管理后台统一创建与分配
      </p>
    </form>
  </div>
</template>

<script setup lang="ts">
const router = useRouter()
const { login } = useAuth()
const { mode, setTheme } = useTheme()
const toast = useToast()

const submitting = ref(false)
const errorMsg = ref('')

const form = reactive({
  username: '',
  password: '',
})

const handleSubmit = async () => {
  errorMsg.value = ''
  const username = form.username.trim()
  if (!username || !form.password) {
    errorMsg.value = '请输入用户名和密码'
    return
  }

  submitting.value = true
  try {
    await login({
      username,
      password: form.password,
    })
    toast.success('登录成功')
    await router.replace('/')
  } catch (err) {
    errorMsg.value = err instanceof Error ? err.message : '登录失败'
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
