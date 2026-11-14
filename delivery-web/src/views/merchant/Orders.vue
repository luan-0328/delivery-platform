<script setup>
import { ref, reactive, onMounted, onBeforeUnmount } from 'vue'
import { ElMessage, ElMessageBox, ElNotification } from 'element-plus'
import { getMerchantOrders, merchantAccept, merchantReject } from '@/api/order'
import { ORDER_STATUS } from '@/utils/enums'
import OrderDetailDrawer from '@/components/OrderDetailDrawer.vue'

// 商户能看到的状态（3.6 不返回待支付 10）。name 用字符串，因为 el-tabs 的 v-model 是字符串
const tabs = [
  { name: '20', label: '待接单' },
  { name: '30', label: '待骑手接单' },
  { name: '40', label: '骑手已接单' },
  { name: '50', label: '配送中' },
  { name: '60', label: '已完成' },
  { name: '90', label: '已取消' },
  { name: 'all', label: '全部' }
]

const activeTab = ref('20')
const query = reactive({ pageNum: 1, pageSize: 10 })
const list = ref([])
const total = ref(0)
const loading = ref(false)

/**
 * @param silent 轮询刷新时为 true：不显示 loading 遮罩，失败也不弹错
 */
async function loadList(silent = false) {
  if (!silent) loading.value = true
  try {
    const params = { ...query }
    if (activeTab.value !== 'all') params.status = Number(activeTab.value)
    const page = await getMerchantOrders(params, { silent })
    list.value = page.records
    total.value = page.total
    return page
  } catch {
    return null
  } finally {
    loading.value = false
  }
}

function onTabChange() {
  query.pageNum = 1
  loadList()
}

// ---------------- 新订单轮询 ----------------
/**
 * 每 15 秒查一次"待接单"的总数，比上次多了就弹通知。
 * 最简单的"实时"方案；要更实时可以换 WebSocket / SSE，但后端要多做一套推送。
 */
const POLL_MS = 15000
let timer = null
let lastPendingTotal = null

async function poll() {
  try {
    const page = await getMerchantOrders({ pageNum: 1, pageSize: 1, status: 20 }, { silent: true })
    if (lastPendingTotal !== null && page.total > lastPendingTotal) {
      ElNotification({ title: '新订单', message: `有 ${page.total - lastPendingTotal} 个新订单待接单`, type: 'warning' })
      // 正在看待接单列表就顺便刷新
      if (activeTab.value === '20') loadList(true)
    }
    lastPendingTotal = page.total
  } catch {
    // 轮询失败静默，下一轮再试
  }
}

onMounted(() => {
  loadList()
  poll()
  timer = setInterval(poll, POLL_MS)
})
// 离开页面一定要清掉定时器，否则切到别的页面还会一直发请求
onBeforeUnmount(() => clearInterval(timer))

// ---------------- 接单 / 拒单 ----------------
const acting = reactive({})

async function onAccept(row) {
  acting[row.orderId] = true
  try {
    await merchantAccept(row.orderId)
    ElMessage.success('已接单，正在为订单派骑手')
    loadList()
    poll()
  } catch (e) {
    // 30002：订单状态已变（比如用户刚取消了），刷新一下列表
    if (e.code === 30002) loadList()
  } finally {
    acting[row.orderId] = false
  }
}

async function onReject(row) {
  let reason
  try {
    // prompt 弹窗带输入框，inputValidator 返回 true 才能点确定
    const res = await ElMessageBox.prompt('拒单后订单取消并自动退款，库存会补回。请填写原因：', '拒单', {
      inputPlaceholder: '如：原料售罄',
      inputValidator: (v) => (!!v && v.trim().length > 0 && v.length <= 100) || '请填写 1~100 字的原因',
      confirmButtonText: '确定拒单',
      type: 'warning'
    })
    reason = res.value.trim()
  } catch {
    return // 点了取消
  }

  acting[row.orderId] = true
  try {
    await merchantReject(row.orderId, reason)
    ElMessage.success('已拒单')
    loadList()
    poll()
  } catch (e) {
    if (e.code === 30002) loadList()
  } finally {
    acting[row.orderId] = false
  }
}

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
  <el-card class="page-card">
    <el-tabs v-model="activeTab" @tab-change="onTabChange">
      <el-tab-pane v-for="t in tabs" :key="t.name" :name="t.name" :label="t.label" />
    </el-tabs>

    <div class="toolbar">
      <el-text type="info" size="small">待接单每 15 秒自动检查一次</el-text>
      <el-button icon="Refresh" @click="loadList()">刷新</el-button>
    </div>

    <el-table v-loading="loading" :data="list" stripe empty-text="暂无订单">
      <el-table-column prop="orderNo" label="订单号" min-width="190" />
      <el-table-column prop="itemSummary" label="商品" min-width="180" show-overflow-tooltip />
      <el-table-column label="金额" width="100">
        <template #default="{ row }">
          <span class="money">¥{{ Number(row.totalAmount).toFixed(2) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="120">
        <template #default="{ row }">
          <el-tag :type="statusOf(row.status).type" size="small">{{ row.statusDesc }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="下单时间" width="170" />
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          <!-- 只有待接单(20)才能接单/拒单（订单状态速查表） -->
          <template v-if="row.status === 20">
            <el-button link type="success" :loading="acting[row.orderId]" @click="onAccept(row)">接单</el-button>
            <el-button link type="danger" :disabled="acting[row.orderId]" @click="onReject(row)">拒单</el-button>
          </template>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination">
      <el-pagination
        v-model:current-page="query.pageNum"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        background
        @change="loadList()"
      />
    </div>
  </el-card>

  <OrderDetailDrawer v-model="detailVisible" :order-id="detailId" />
</template>
