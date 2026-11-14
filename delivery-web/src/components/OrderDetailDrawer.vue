<script setup>
import { ref, watch } from 'vue'
import { getOrderDetail, getOrderStatusLog } from '@/api/order'
import OrderInfo from '@/components/OrderInfo.vue'

/**
 * 订单详情抽屉。用法：<OrderDetailDrawer v-model="visible" :order-id="id" />
 *
 * defineModel()：Vue 3.4+ 的写法，等于 props.modelValue + emit('update:modelValue')，
 * 父组件写 v-model="visible" 就能双向绑定。
 */
const visible = defineModel({ type: Boolean, default: false })
const props = defineProps({
  orderId: { type: String, default: '' },
  showMerchant: { type: Boolean, default: false }
})

const detail = ref(null)
const logs = ref([])
const loading = ref(false)

// 每次打开抽屉都重新查：订单状态会变（骑手接单、送达），不能用旧数据
watch(visible, async (open) => {
  if (!open || !props.orderId) return
  loading.value = true
  detail.value = null
  try {
    // 两个请求互不依赖，Promise.all 并发发出，比一个一个 await 快
    const [d, l] = await Promise.all([getOrderDetail(props.orderId), getOrderStatusLog(props.orderId)])
    detail.value = d
    logs.value = l
  } catch {
    visible.value = false
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <!-- min(520px, 100%)：宽屏 520px，手机上占满屏幕 -->
  <el-drawer v-model="visible" title="订单详情" size="min(520px, 100%)">
    <div v-loading="loading" class="body">
      <OrderInfo v-if="detail" :detail="detail" :logs="logs" :show-merchant="showMerchant" />
    </div>
  </el-drawer>
</template>

<style scoped>
.body {
  min-height: 200px;
}
</style>
