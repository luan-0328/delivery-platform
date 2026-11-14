<script setup>
import { ref, reactive, onMounted, onBeforeUnmount } from 'vue'
import { ElMessage } from 'element-plus'
import { getAvailableOrders, grabOrder } from '@/api/dispatch'
import { useRiderStore } from '@/stores/rider'
import { money, distance } from '@/utils/format'

const riderStore = useRiderStore()

const list = ref([])
const firstLoading = ref(true)

// ---------------- 轮询可抢订单（接口文档 5.1：骑手端每 5 秒一次） ----------------
const POLL_MS = 5000
let timer = null
let loadingNow = false

async function load() {
  if (loadingNow) return
  loadingNow = true
  try {
    list.value = await getAvailableOrders({ silent: true })
  } catch {
    // 轮询失败静默，下一轮再试
  } finally {
    loadingNow = false
    firstLoading.value = false
  }
}

onMounted(() => {
  load()
  timer = setInterval(load, POLL_MS)
})
onBeforeUnmount(() => clearInterval(timer))

// ---------------- 抢单 ----------------
const grabbing = reactive({})

async function onGrab(task) {
  grabbing[task.orderId] = true
  try {
    await grabOrder(task.orderId)
    ElMessage.success('抢单成功，去"订单"页取货')
    // 马上从列表拿掉，不用等下一轮轮询
    list.value = list.value.filter((t) => t.orderId !== task.orderId)
  } catch (e) {
    // 50001 被别人抢了、50002 任务没了、30002 订单状态变了：这一单已经不能抢，刷新列表
    if ([50001, 50002, 30002].includes(e.code)) load()
  } finally {
    grabbing[task.orderId] = false
  }
}

// 在线时改了位置马上上报，不用等下一次心跳
function onPositionChange() {
  if (riderStore.isOnline) riderStore.report()
}
</script>

<template>
  <el-alert
    v-if="!riderStore.isOnline"
    type="warning"
    :closable="false"
    show-icon
    title="当前离线"
    description="打开右上角的开关上线后，才会收到派单、才能抢单。"
    class="block"
  />

  <el-card class="block" shadow="never">
    <div class="position">
      <span class="label">模拟位置</span>
      <el-input-number v-model="riderStore.position.lng" :min="-180" :max="180" :precision="6" :step="0.001" size="small" controls-position="right" @change="onPositionChange" />
      <el-input-number v-model="riderStore.position.lat" :min="-85" :max="85" :precision="6" :step="0.001" size="small" controls-position="right" @change="onPositionChange" />
    </div>
    <div class="sub">经度、纬度。第一轮只推送给商家 3km 内的在线骑手。</div>
  </el-card>

  <div v-loading="firstLoading" class="list">
    <el-empty v-if="!firstLoading && list.length === 0" description="暂时没有可抢的订单" />
    <el-card v-for="t in list" :key="t.orderId" class="task" shadow="hover">
      <div class="row">
        <span class="name">{{ t.merchantName }}</span>
        <span class="money">配送费 {{ money(t.deliveryFee) }}</span>
      </div>
      <div class="sub">取货：{{ t.merchantAddress }}（距你 {{ distance(t.distanceToMerchant) }}）</div>
      <div class="sub">送至：{{ t.receiverAddress }}</div>
      <div class="row foot">
        <span class="sub">{{ t.createTime }}</span>
        <el-button type="primary" size="small" :loading="grabbing[t.orderId]" :disabled="!riderStore.isOnline" @click="onGrab(t)">抢单</el-button>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.block {
  margin-bottom: 12px;
}
.position {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.label {
  font-size: 14px;
}
.list {
  min-height: 120px;
}
.task {
  margin-bottom: 10px;
}
.row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.name {
  font-weight: 600;
  font-size: 16px;
}
.sub {
  margin-top: 4px;
  font-size: 13px;
  color: #909399;
}
.foot {
  margin-top: 8px;
}
</style>
