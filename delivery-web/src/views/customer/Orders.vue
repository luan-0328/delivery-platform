<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { getUserOrders } from '@/api/order'
import { ORDER_STATUS } from '@/utils/enums'
import { money } from '@/utils/format'

const router = useRouter()

const tabs = [
  { name: 'all', label: '全部' },
  { name: '10', label: '待支付' },
  { name: '20', label: '待接单' },
  { name: '30', label: '待骑手' },
  { name: '40', label: '待取货' },
  { name: '50', label: '配送中' },
  { name: '60', label: '已完成' },
  { name: '90', label: '已取消' }
]

const activeTab = ref('all')
const query = reactive({ pageNum: 1, pageSize: 10 })
const list = ref([])
const total = ref(0)
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    const params = { ...query }
    if (activeTab.value !== 'all') params.status = Number(activeTab.value)
    const page = await getUserOrders(params)
    list.value = page.records
    total.value = page.total
  } finally {
    loading.value = false
  }
}
onMounted(load)

function onTabChange() {
  query.pageNum = 1
  load()
}

const statusOf = (s) => ORDER_STATUS[s] || { label: s, type: 'info' }
</script>

<template>
  <el-tabs v-model="activeTab" @tab-change="onTabChange">
    <el-tab-pane v-for="t in tabs" :key="t.name" :name="t.name" :label="t.label" />
  </el-tabs>

  <div v-loading="loading" class="list">
    <el-empty v-if="!loading && list.length === 0" description="暂无订单" />
    <el-card v-for="o in list" :key="o.orderId" class="order" shadow="hover" @click="router.push(`/customer/orders/${o.orderId}`)">
      <div class="row">
        <span class="name">{{ o.merchantName }}</span>
        <el-tag :type="statusOf(o.status).type" size="small">{{ o.statusDesc }}</el-tag>
      </div>
      <div class="sub">{{ o.itemSummary }}</div>
      <div class="row foot">
        <span class="sub">{{ o.createTime }}</span>
        <span class="money">{{ money(o.totalAmount) }}</span>
      </div>
    </el-card>
  </div>

  <div v-if="total > query.pageSize" class="pagination">
    <el-pagination v-model:current-page="query.pageNum" :page-size="query.pageSize" :total="total" layout="prev, pager, next" size="small" @current-change="load" />
  </div>
</template>

<style scoped>
.list {
  min-height: 120px;
}
.order {
  margin-bottom: 10px;
  cursor: pointer;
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
  margin-top: 6px;
}
</style>
