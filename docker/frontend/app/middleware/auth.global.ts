export default defineNuxtRouteMiddleware(async (to) => {
  const { systemInfo, user, token, fetchSystemInfo, initAuth } = useAuth()

  try {
    if (!systemInfo.value) {
      await fetchSystemInfo()
    }
  } catch {
    // 后端暂不可达时避免死循环，保留当前路由
    return
  }

  if (!systemInfo.value?.initialized) {
    if (to.path !== '/setup') {
      return navigateTo('/setup')
    }
    return
  }

  if (to.path === '/setup') {
    return navigateTo('/')
  }

  if (token.value && !user.value) {
    await initAuth()
  }

  const isPublicRoute = to.path === '/login' || to.path === '/setup'

  if (!user.value && !isPublicRoute) {
    return navigateTo('/login')
  }

  if (user.value && to.path === '/login') {
    return navigateTo('/')
  }

  if (to.path.startsWith('/admin') && user.value?.role !== 'admin') {
    return navigateTo('/')
  }
})
