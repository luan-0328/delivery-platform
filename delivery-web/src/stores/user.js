import { defineStore } from 'pinia'
import { ref, computed } from 'vue'

const STORAGE_KEY = 'delivery-login'

/** 从 localStorage 读上次的登录信息，刷新页面后不用重新登录 */
function load() {
  try {
    return JSON.parse(localStorage.getItem(STORAGE_KEY)) || {}
  } catch {
    return {}
  }
}

/**
 * 登录状态（Pinia setup 写法：ref 就是 state，computed 就是 getter，普通函数就是 action）
 */
export const useUserStore = defineStore('user', () => {
  const saved = load()

  const token = ref(saved.token || '')
  // 登录返回的 LoginVO 里除 token 外的部分：userId、username、nickname、role、expireTime
  const user = ref(saved.user || null)

  const isLoggedIn = computed(() => !!token.value)
  const role = computed(() => user.value?.role || '')

  /** 登录成功后调用，参数就是接口返回的 LoginVO */
  function setLogin(loginVO) {
    const { token: t, ...rest } = loginVO
    token.value = t
    user.value = rest
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ token: t, user: rest }))
  }

  /** 改了昵称之类的信息后，同步更新本地保存的副本 */
  function patchUser(partial) {
    user.value = { ...user.value, ...partial }
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ token: token.value, user: user.value }))
  }

  function clear() {
    token.value = ''
    user.value = null
    localStorage.removeItem(STORAGE_KEY)
  }

  return { token, user, isLoggedIn, role, setLogin, patchUser, clear }
})
