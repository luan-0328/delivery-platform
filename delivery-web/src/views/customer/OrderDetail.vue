<script setup>
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getOrderDetail, getOrderStatusLog, payOrder, cancelOrder } from '@/api/order'
import { toTimestamp } from '@/utils/format'
import OrderInfo from '@/components/OrderInfo.vue'

const route = useRoute()
const router = useRouter()
const orderId = route.params.id

const detail = ref(null)
const logs = ref([])
const acting = ref(false)

/** @param silent 轮询时为 true：失败不弹错 */
async function load(silent = false) {
  const config = { silent }
  const [d, l] = await Promise.all([getOrderDetail(orderId, config), getOrderStatusLog(orderId, config)])
  detail.value = d
  logs.value = l
}

const isFinished = computed(() => [60, 90].includes(detail.value?.status))
const canPay = computed(() => detail.value?.status === 10)
// 只有待支付、待商户接单能取消（订单状态速查表）
const canCancel = computed(() => [10, 20].includes(detail.value?.status))
const expireAt = computed(() => (detail.value?.payExpireTime ? toTimestamp(detail.value.payExpireTime) : 0))

// 商户接单、骑手抢单、送达都发生在别人那边，这里轮询才能看到进度；结束的订单不用再查
const POLL_MS = 5000
let timer = null
let polling = false

async function poll() {
  // 上一次还没回来就跳过，避免请求越堆越多
  if (polling || isFinished.value) return
  polling = true
  try {
    await load(true)
  } catch {
    // 轮询失败静默，下一轮再试
  } finally {
    polling = false
  }
}

onMounted(async () => {
  try {
    await load()
    timer = setInterval(poll, POLL_MS)
  } catch {
    router.replace('/customer/orders')
  }
})
onBeforeUnmount(() => clearInterval(timer))

/** 接口失败后的共同处理：30002 状态已变、30005 已超时，都说明页面上的数据旧了 */
async function refreshIfStale(e) {
  if (e.code === 30002 || e.code === 30005) await load(true).catch(() => {})
}

async function onPay() {
  acting.value = true
  try {
    await payOrder(orderId)
    ElMessage.success('支付成功（模拟）')
    await load()
  } catch (e) {
    await refreshIfStale(e)
  } finally {
    acting.value = false
  }
}

async function onCancel() {
  const paid = detail.value.status === 20
  let reason
  try {
    const res = await ElMessageBox.prompt(paid ? '订单已支付，取消后会自动退款。' : '确定取消这个订单？', '取消订单', {
      inputPlaceholder: '取消原因（选填）',
      inputValidator: (v) => !v || v.length <= 100 || '最多 100 字',
      confirmButtonText: '确定取消',
      cancelButtonText: '再想想',
      type: 'warning'
    })
    reason = res.value?.trim() || undefined
  } catch {
    return // 点了"再想想"
  }

  acting.value = true
  try {
    await cancelOrder(orderId, reason)
    ElMessage.success('订单已取消')
    await load()
  } catch (e) {
    await refreshIfStale(e)
  } finally {
    acting.value = false
  }
}
</script>

<template>
  <div v-if="detail">
    <el-card v-if="canPay || canCancel" class="actions">
      <!-- 倒计时结束时刷新一次，等后端的超时消息把订单改成已取消 -->
      <el-countdown v-if="canPay && expireAt" title="剩余支付时间" format="mm:ss" :value="expireAt" @finish="load(true)" />
      <div class="buttons">
        <el-button v-if="canCancel" :disabled="acting" @click="onCancel">取消订单</el-button>
        <el-button v-if="canPay" type="primary" :loading="acting" @click="onPay">立即支付（模拟）</el-button>
      </div>
    </el-card>

    <el-card>
      <OrderInfo :detail="detail" :logs="logs" show-merchant />
    </el-card>
  </div>
  <div v-else v-loading="true" style="min-height: 200px" />
</template>

<style scoped>
.actions {
  margin-bottom: 12px;
}
.buttons {
  display: flex;
  justify-content: flex-end;
  margin-top: 8px;
}
</style>
