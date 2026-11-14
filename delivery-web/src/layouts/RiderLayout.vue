<script setup>
import { ref, watch, onMounted, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import MobileShell from '@/components/MobileShell.vue'
import { useRiderStore } from '@/stores/rider'

const route = useRoute()
const router = useRouter()
const riderStore = useRiderStore()

const tabs = [
  { path: '/rider/hall', title: '大厅', icon: 'Bell' },
  { path: '/rider/orders', title: '订单', icon: 'Tickets' },
  { path: '/rider/me', title: '我的', icon: 'User' }
]

const loading = ref(true)

onMounted(async () => {
  try {
    await riderStore.fetchProfile()
    // 要等跳转完成再结束 loading，否则大厅页会先挂载、用没有档案的身份发请求
    if (riderStore.notCreated && route.path !== '/rider/me') {
      await router.replace('/rider/me')
    }
  } finally {
    loading.value = false
  }
})

// 还没建档时，点别的 tab 也要拦回来
watch(
  () => [riderStore.notCreated, route.path],
  ([notCreated, path]) => {
    if (notCreated && path !== '/rider/me') router.replace('/rider/me')
  }
)

/**
 * 心跳（接口文档 4.5）：在线期间每 15 秒上报一次。
 * 放在布局里而不是大厅页：切到"订单"页时也要继续上报，否则 60 秒后就不再被派单。
 */
const HEARTBEAT_MS = 15000
let timer = null

function stopHeartbeat() {
  clearInterval(timer)
  timer = null
}

// immediate：刷新页面时如果已经在线，马上开始；不用等状态再变化一次
watch(
  () => riderStore.isOnline,
  (online) => {
    stopHeartbeat()
    if (online) timer = setInterval(riderStore.report, HEARTBEAT_MS)
  },
  { immediate: true }
)
onBeforeUnmount(() => {
  stopHeartbeat()
  // 离开骑手端（退出、token 过期）时清掉，下一个登录的骑手不会看到上一个人的档案
  riderStore.reset()
})

/** 和商家端的营业开关一样：接口成功才切换，失败保持原样 */
async function beforeToggle() {
  try {
    if (riderStore.isOnline) {
      await ElMessageBox.confirm('下线后不再接新单，手上的单还能继续取货、送达。确定下线？', '提示', { type: 'warning' })
      await riderStore.goOffline()
      ElMessage.success('已下线')
    } else {
      await riderStore.goOnline()
      ElMessage.success('已上线，开始接单')
    }
    return true
  } catch {
    return false
  }
}
</script>

<template>
  <MobileShell :tabs="tabs">
    <template #header-extra>
      <el-switch
        v-if="riderStore.profile"
        :model-value="riderStore.isOnline"
        :before-change="beforeToggle"
        inline-prompt
        active-text="在线"
        inactive-text="离线"
        style="--el-switch-on-color: #67c23a"
      />
    </template>

    <div v-if="loading" v-loading="true" style="min-height: 200px" />
    <router-view v-else />
  </MobileShell>
</template>
