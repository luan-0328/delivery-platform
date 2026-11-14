<script setup>
import { ref, computed, watch, onMounted, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { useMerchantStore } from '@/stores/merchant'
import { updateBusinessStatus } from '@/api/merchant'
import { logout } from '@/api/auth'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const merchantStore = useMerchantStore()

const loading = ref(true)

// 窄屏（手机）时把侧边栏收起成只有图标
const narrow = ref(false)
const mql = window.matchMedia('(max-width: 768px)')
const onMediaChange = () => (narrow.value = mql.matches)

onMounted(async () => {
  onMediaChange()
  mql.addEventListener('change', onMediaChange)
  try {
    await merchantStore.fetchProfile()
    // 要等跳转完成再结束 loading，否则订单页会先挂载、发请求，弹出一个 20001 的错误
    if (merchantStore.notCreated && route.path !== '/merchant/profile') {
      await router.replace('/merchant/profile')
    }
  } finally {
    loading.value = false
  }
})
onBeforeUnmount(() => mql.removeEventListener('change', onMediaChange))

/**
 * 还没建店时，订单、商品页都调不通（后端返回 20001），所以强制留在"店铺信息"页。
 * watch 两个来源：建店状态变化、路由变化，任何一个变了都检查一次。
 */
watch(
  () => [merchantStore.notCreated, route.path],
  ([notCreated, path]) => {
    if (notCreated && path !== '/merchant/profile') {
      router.replace('/merchant/profile')
    }
  }
)

const isOpen = computed(() => merchantStore.profile?.businessStatus === 1)

/**
 * el-switch 的 before-change：返回 Promise，resolve(true) 开关才会真的切换。
 * 这样接口失败时开关保持原样，不会出现"界面显示营业、实际还是打烊"。
 */
async function beforeToggle() {
  const next = isOpen.value ? 0 : 1
  try {
    if (next === 0) {
      // 点"取消"时 confirm 会 reject，走到下面的 catch
      await ElMessageBox.confirm('打烊后顾客不能下单，已下的订单不受影响。确定打烊？', '提示', { type: 'warning' })
    }
    await updateBusinessStatus(next)
  } catch {
    return false
  }
  // 开关绑定的是 :model-value="isOpen"（单向），真正的数据源是 store，改 store 开关才会变
  merchantStore.profile.businessStatus = next
  ElMessage.success(next === 1 ? '已开始营业' : '已打烊')
  return true
}

async function onLogout() {
  await logout().catch(() => {})
  userStore.clear()
  merchantStore.reset()
  router.replace('/login')
}

const menus = [
  { path: '/merchant/orders', title: '订单管理', icon: 'Tickets' },
  { path: '/merchant/goods', title: '商品管理', icon: 'Goods' },
  { path: '/merchant/seckill', title: '秒杀管理', icon: 'Lightning' },
  { path: '/merchant/profile', title: '店铺信息', icon: 'Shop' }
]
</script>

<template>
  <el-container class="layout">
    <el-aside :width="narrow ? '64px' : '200px'" class="aside">
      <div class="logo">{{ narrow ? '商' : '商家工作台' }}</div>
      <!-- router 模式：点菜单项直接跳到 index 指定的路径；default-active 让当前页高亮 -->
      <el-menu router :default-active="route.path" :collapse="narrow" class="menu">
        <el-menu-item
          v-for="m in menus"
          :key="m.path"
          :index="m.path"
          :disabled="merchantStore.notCreated && m.path !== '/merchant/profile'"
        >
          <!-- component :is 动态渲染组件，这里用来按名字渲染图标 -->
          <el-icon><component :is="m.icon" /></el-icon>
          <template #title>{{ m.title }}</template>
        </el-menu-item>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="header">
        <div class="shop">
          <template v-if="merchantStore.profile">
            <span class="shop-name">{{ merchantStore.profile.name }}</span>
            <el-switch
              :model-value="isOpen"
              :before-change="beforeToggle"
              inline-prompt
              active-text="营业中"
              inactive-text="已打烊"
              style="--el-switch-on-color: #67c23a"
            />
          </template>
          <span v-else-if="!loading" class="hint">还没有店铺，请先填写店铺信息</span>
        </div>

        <el-dropdown>
          <span class="user">
            <el-icon><User /></el-icon>
            {{ userStore.user?.nickname || userStore.user?.username }}
            <el-icon><ArrowDown /></el-icon>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item @click="onLogout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </el-header>

      <el-main v-loading="loading" class="main">
        <!-- 子路由（订单 / 商品 / 店铺）显示在这里。等档案查完再渲染，避免子页面先发请求拿到 20001 -->
        <router-view v-if="!loading" />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.layout {
  height: 100%;
}
.aside {
  background: #fff;
  border-right: 1px solid #ebeef5;
  transition: width 0.2s;
  overflow: hidden;
}
.logo {
  height: 60px;
  line-height: 60px;
  text-align: center;
  font-weight: 600;
  font-size: 18px;
  color: #409eff;
  white-space: nowrap;
}
.menu {
  border-right: none;
}
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #fff;
  border-bottom: 1px solid #ebeef5;
  gap: 12px;
}
.shop {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}
.shop-name {
  font-weight: 600;
  font-size: 16px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.hint {
  color: #e6a23c;
}
.user {
  display: flex;
  align-items: center;
  gap: 4px;
  cursor: pointer;
  outline: none;
  white-space: nowrap;
}
.main {
  padding: 16px;
}
</style>
