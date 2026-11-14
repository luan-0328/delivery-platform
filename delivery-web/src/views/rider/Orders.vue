<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getRiderOrders, pickupOrder, completeOrder } from '@/api/order'
import { ORDER_STATUS } from '@/utils/enums'
import { money } from '@/utils/format'
import OrderDetailDrawer from '@/components/OrderDetailDrawer.vue'

const tabs = [
  { name: '40', label: '待取货' },
  { name: '50', label: '配送中' },
  { name: '60', label: '已完成' },
  { name: 'all', label: '全部' }
]

const activeTab = ref('40')
const query = reactive({ pageNum: 1, pageSize: 10 })
const list = ref([])
const total = ref(0)
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    const params = { ...query }
    if (activeTab.value !== 'all') params.status = Number(activeTab.value)
    const page = await getRiderOrders(params)
    list.value = page.records
    total.value = page.total
  } catch {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
}
onMounted(load)

function onTabChange() {
  query.pageNum = 1
  load()
}

// ---------------- 取货 / 送达 ----------------
const acting = reactive({})

/** action 是接口函数，tip 是确认文案。两个按钮只有这两处不同，所以共用一个方法 */
async function act(row, action, tip, successMsg) {
  try {
    await ElMessageBox.confirm(tip, '确认', { type: 'info' })
  } catch {
    return
  }
  acting[row.orderId] = true
  try {
    await action(row.orderId)
    ElMessage.success(successMsg)
    load()
  } catch (e) {
    // 30002：状态已经变了（比如重复点击），刷新列表看最新状态
    if (e.code === 30002) load()
  } finally {
    acting[row.orderId] = false
  }
}

const onPickup = (row) => act(row, pickupOrder, '确认已经从商家取到货？', '已取货，开始配送')
const onComplete = (row) => act(row, completeOrder, '确认已经送达？', '已送达')

// ---------------- 详情 ----------------
const detailVisible = ref(false)
const detailId = ref('')
function openDetail(row) {
  detailId.value = row.orderId
  detailVisible.value = true
}

const statusOf = (s) => ORDER_STATUS[s] || { label: s, type: 'info' }
</script>

<template>
  <div class="head">
    <el-tabs v-model="activeTab" class="tabs" @tab-change="onTabChange">
      <el-tab-pane v-for="t in tabs" :key="t.name" :name="t.name" :label="t.label" />
    </el-tabs>
    <el-button icon="Refresh" circle size="small" @click="load" />
  </div>

  <div v-loading="loading" class="list">
    <el-empty v-if="!loading && list.length === 0" description="暂无订单" />
    <el-card v-for="o in list" :key="o.orderId" class="order" shadow="never">
      <div class="row">
        <span class="name">{{ o.merchantName }}</span>
        <el-tag :type="statusOf(o.status).type" size="small">{{ o.statusDesc }}</el-tag>
      </div>
      <div class="sub">{{ o.itemSummary }}</div>
      <div class="row foot">
        <span class="money">{{ money(o.totalAmount) }}</span>
        <div>
          <el-button size="small" @click="openDetail(o)">详情</el-button>
          <el-button v-if="o.status === 40" size="small" type="primary" :loading="acting[o.orderId]" @click="onPickup(o)">确认取货</el-button>
          <el-button v-if="o.status === 50" size="small" type="success" :loading="acting[o.orderId]" @click="onComplete(o)">确认送达</el-button>
        </div>
      </div>
    </el-card>
  </div>

  <div v-if="total > query.pageSize" class="pagination">
    <el-pagination v-model:current-page="query.pageNum" :page-size="query.pageSize" :total="total" layout="prev, pager, next" size="small" @current-change="load" />
  </div>

  <!-- 骑手要知道去哪取货，所以显示商家信息 -->
  <OrderDetailDrawer v-model="detailVisible" :order-id="detailId" show-merchant />
</template>

<style scoped>
.head {
  display: flex;
  align-items: flex-start;
  gap: 8px;
}
.tabs {
  flex: 1;
  min-width: 0;
}
.list {
  min-height: 120px;
}
.order {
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
