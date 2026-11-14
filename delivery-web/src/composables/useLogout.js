import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { logout } from '@/api/auth'

/**
 * 退出登录。三个端的退出按钮共用。
 *
 * 组合式函数（composable）：名字以 use 开头，把一段逻辑抽出来给多个组件用。
 * useRouter 这类函数只能在 setup 期间调用，所以放在外层，不放进 onLogout 里。
 */
export function useLogout() {
  const router = useRouter()
  const userStore = useUserStore()

  return async function onLogout() {
    // 接口失败也要退出：本地状态清掉，用户看到的就是已退出
    await logout().catch(() => {})
    userStore.clear()
    router.replace('/login')
  }
}
