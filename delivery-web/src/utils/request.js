import axios from 'axios'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import router from '@/router'

/**
 * 业务错误：HTTP 是 200，但 Result.code != 0（接口文档 0.3）。
 * 调用方可以 catch 之后看 e.code 决定怎么处理，比如 20001 跳去建店。
 */
export class BizError extends Error {
  constructor(code, message) {
    super(message)
    this.code = code
  }
}

const service = axios.create({
  // 对应 vite.config.js 里的代理前缀，实际地址是 http://localhost:8080/{服务名}/...
  baseURL: '/api',
  timeout: 10000
})

// ---------- 请求拦截器：每个请求发出去之前自动带上 token ----------
service.interceptors.request.use((config) => {
  const userStore = useUserStore()
  if (userStore.token) {
    config.headers.Authorization = `Bearer ${userStore.token}`
  }
  return config
})

// ---------- 响应拦截器：统一拆 Result，统一弹错 ----------
service.interceptors.response.use(
  (response) => {
    const { code, message, data } = response.data
    if (code === 0) {
      // 后端把所有 Long 都序列化成字符串（防雪花 ID 丢精度），分页的 total 也跟着变成了 "13"。
      // 字符串的 total 会让 el-pagination 不渲染，"10" > "9" 也是 false，所以这里统一转成数字。
      if (Array.isArray(data?.records)) data.total = Number(data.total)
      // 成功时直接返回 data，页面里 const list = await getXxx() 拿到的就是业务数据
      return data
    }

    // 401：没登录 / token 过期 / 已退出（网关返回）→ 清掉本地登录状态，回登录页
    if (code === 401) {
      useUserStore().clear()
      if (router.currentRoute.value.path !== '/login') {
        ElMessage.warning('登录已过期，请重新登录')
        router.replace({ path: '/login', query: { redirect: router.currentRoute.value.fullPath } })
      }
      return Promise.reject(new BizError(code, message))
    }

    // 调用时传 { silent: true } 表示"这个错误我自己处理，别弹提示"
    if (!response.config.silent) {
      ElMessage.error(message || '请求失败')
    }
    return Promise.reject(new BizError(code, message))
  },
  (error) => {
    // 走到这里说明 HTTP 层就失败了：网关没启动（Vite 代理返回 500/502）、超时、断网
    const msg = error.code === 'ECONNABORTED' ? '请求超时' : '网络错误，请确认网关已启动'
    if (!error.config?.silent) {
      ElMessage.error(msg)
    }
    return Promise.reject(new BizError(-1, msg))
  }
)

export default service
