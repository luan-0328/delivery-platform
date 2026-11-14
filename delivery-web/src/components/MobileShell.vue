<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

/**
 * 手机样式的页面外壳：顶栏 + 可滚动内容 + 底部导航。顾客端、骑手端共用。
 * 宽屏时内容居中，最宽 640px。
 *
 * 路由 meta：title 是顶栏标题；back: true 的页面显示返回按钮。
 */
defineProps({
  // [{ path, title, icon }]
  tabs: { type: Array, required: true }
})

const route = useRoute()
const router = useRouter()

const title = computed(() => route.meta.title || '')

// 用 startsWith：/customer/orders/123 也要高亮"订单"这个 tab
const isActive = (path) => route.path === path || route.path.startsWith(`${path}/`)
</script>

<template>
  <div class="shell">
    <header class="top">
      <el-icon v-if="route.meta.back" class="back" @click="router.back()"><ArrowLeft /></el-icon>
      <span class="title">{{ title }}</span>
      <!-- 具名插槽：骑手端在这里放上下线开关 -->
      <div class="extra"><slot name="header-extra" /></div>
    </header>

    <main class="content">
      <!-- 默认插槽：放 <router-view /> -->
      <slot />
    </main>

    <nav class="tabs">
      <router-link v-for="t in tabs" :key="t.path" :to="t.path" class="tab" :class="{ active: isActive(t.path) }">
        <el-icon :size="20"><component :is="t.icon" /></el-icon>
        <span>{{ t.title }}</span>
      </router-link>
    </nav>
  </div>
</template>

<style scoped>
.shell {
  display: flex;
  flex-direction: column;
  height: 100%;
  max-width: 640px;
  margin: 0 auto;
  background: #f5f7fa;
  box-shadow: 0 0 12px rgba(0, 0, 0, 0.06);
}
.top {
  flex: none;
  display: flex;
  align-items: center;
  gap: 8px;
  height: 52px;
  padding: 0 16px;
  background: #fff;
  border-bottom: 1px solid #ebeef5;
}
.back {
  cursor: pointer;
  font-size: 18px;
}
.title {
  font-size: 17px;
  font-weight: 600;
}
.extra {
  margin-left: auto;
}
.content {
  flex: 1;
  /* min-height: 0 让 flex 子元素能比内容矮，overflow 才会生效 */
  min-height: 0;
  overflow-y: auto;
  padding: 12px;
}
.tabs {
  flex: none;
  display: flex;
  background: #fff;
  border-top: 1px solid #ebeef5;
}
.tab {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  padding: 6px 0;
  font-size: 12px;
  color: #909399;
  text-decoration: none;
}
.tab.active {
  color: #409eff;
}
</style>
