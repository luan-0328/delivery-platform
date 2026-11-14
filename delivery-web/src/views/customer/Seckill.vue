<script setup>
import { ref, reactive, computed, onMounted, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getAddressList } from '@/api/user'
import { buySeckill, getSeckillList, getSeckillResult } from '@/api/seckill'
import { money, toTimestamp } from '@/utils/format'

const router = useRouter()

const list = ref([])
const loading = ref(true)
const addresses = ref([])
const addressId = ref('')

// 服务器时间 - 本机时间。手机时钟可能不准，倒计时要按服务器时间算
const offset = ref(0)
// 每秒更新一次，模板里的倒计时依赖它，它一变就重新计算
const now = ref(Date.now())
const serverNow = computed(() => now.value + offset.value)

async function loadList(silent = false) {
  try {
    const data = await getSeckillList({ silent })
    offset.value = toTimestamp(data.serverTime) - Date.now()
    list.value = data.list
  } catch {
    // 非静默时拦截器已提示；轮询失败等下一轮
  } finally {
    loading.value = false
  }
}

const TICK_MS = 1000
const REFRESH_MS = 3000
let tickTimer = null
let refreshTimer = null

onMounted(async () => {
  tickTimer = setInterval(() => (now.value = Date.now()), TICK_MS)
  // 剩余数量要不断刷新，才能看到被抢的进度
  refreshTimer = setInterval(() => loadList(true), REFRESH_MS)
  loadList()
  addresses.value = await getAddressList().catch(() => [])
  // 接口已经把默认地址排在第一个
  addressId.value = addresses.value[0]?.id || ''
})

onBeforeUnmount(() => {
  clearInterval(tickTimer)
  clearInterval(refreshTimer)
  // 正在等结果的轮询也要停掉
  Object.values(pollTimers).forEach(clearTimeout)
})

/** 活动的当前阶段，按钮和倒计时都看它 */
function phaseOf(g) {
  if (serverNow.value < toTimestamp(g.startTime)) return 'waiting'
  if (serverNow.value >= toTimestamp(g.endTime)) return 'ended'
  if (g.remainStock <= 0) return 'soldOut'
  return 'running'
}

/** 把毫秒数显示成 01:05:09 */
function countdown(ms) {
  const total = Math.max(0, Math.ceil(ms / 1000))
  const pad = (n) => String(n).padStart(2, '0')
  return `${pad(Math.floor(total / 3600))}:${pad(Math.floor((total % 3600) / 60))}:${pad(total % 60)}`
}

// ---------------- 抢购 ----------------
// 每个商品的状态：buying 请求中、queuing 排队中
const states = reactive({})
const pollTimers = {}

async function onBuy(g) {
  if (!addressId.value) {
    ElMessage.warning('请先选择收货地址')
    return
  }
  states[g.id] = 'buying'
  try {
    await buySeckill(g.id, addressId.value)
    states[g.id] = 'queuing'
    pollResult(g.id, 1)
  } catch (e) {
    // 30011 已经抢过了：可能是之前抢到的，查一下结果，抢到了直接带他去支付
    if (e.code === 30011) {
      states[g.id] = 'queuing'
      pollResult(g.id, 1)
    } else {
      delete states[g.id]
      loadList(true)
    }
  }
}

const POLL_MS = 1000
const POLL_MAX = 30

/** 轮询结果，用递归的 setTimeout：上一次回来才发下一次，请求不会堆积 */
async function pollResult(id, attempt) {
  let result
  try {
    result = await getSeckillResult(id, { silent: true })
  } catch {
    result = { status: 'QUEUING' }
  }

  if (result.status === 'SUCCESS') {
    delete states[id]
    ElMessage.success('抢到了！请尽快支付')
    router.push(`/customer/orders/${result.orderId}`)
    return
  }
  if (result.status === 'FAILED') {
    delete states[id]
    ElMessage.error(result.message || '抢购失败')
    loadList(true)
    return
  }
  if (attempt >= POLL_MAX) {
    delete states[id]
    ElMessage.warning('排队时间较长，稍后可以在"订单"页查看结果')
    return
  }
  pollTimers[id] = setTimeout(() => pollResult(id, attempt + 1), POLL_MS)
}

/** 已经抢过的再点一次：不用再抢，直接查结果 */
function onViewResult(g) {
  states[g.id] = 'queuing'
  pollResult(g.id, POLL_MAX)
}
</script>

<template>
  <el-card class="block" shadow="never">
    <div class="label">收货地址</div>
    <el-select v-if="addresses.length" v-model="addressId" class="full">
      <el-option v-for="a in addresses" :key="a.id" :value="a.id" :label="`${a.contact} ${a.address}`" />
    </el-select>
    <el-button v-else link type="primary" @click="router.push('/customer/addresses')">还没有地址，去添加</el-button>
  </el-card>

  <div v-loading="loading" class="list">
    <el-empty v-if="!loading && list.length === 0" description="暂时没有秒杀活动" />

    <el-card v-for="g in list" :key="g.id" class="goods" shadow="hover">
      <div class="row">
        <span class="name">{{ g.name }}</span>
        <el-tag v-if="phaseOf(g) === 'waiting'" type="warning" size="small">即将开始</el-tag>
        <el-tag v-else-if="phaseOf(g) === 'running'" type="danger" size="small">抢购中</el-tag>
        <el-tag v-else type="info" size="small">{{ phaseOf(g) === 'soldOut' ? '已抢光' : '已结束' }}</el-tag>
      </div>
      <div class="sub">{{ g.merchantName }}</div>

      <div class="price">
        <span class="money big">{{ money(g.seckillPrice) }}</span>
        <span class="origin">{{ money(g.originalPrice) }}</span>
      </div>

      <el-progress
        :percentage="Math.round(((g.totalStock - g.remainStock) / g.totalStock) * 100)"
        :format="() => `剩 ${g.remainStock} 件`"
        color="#f56c6c"
      />

      <div class="row foot">
        <span class="sub">
          <template v-if="phaseOf(g) === 'waiting'">距开始 {{ countdown(toTimestamp(g.startTime) - serverNow) }}</template>
          <template v-else-if="phaseOf(g) === 'running'">距结束 {{ countdown(toTimestamp(g.endTime) - serverNow) }}</template>
        </span>

        <el-button v-if="states[g.id] === 'queuing'" type="danger" loading>排队中</el-button>
        <el-button v-else-if="g.bought" type="primary" plain @click="onViewResult(g)">查看结果</el-button>
        <el-button v-else-if="phaseOf(g) === 'waiting'" disabled>未开始</el-button>
        <el-button
          v-else-if="phaseOf(g) === 'running'"
          type="danger"
          :loading="states[g.id] === 'buying'"
          @click="onBuy(g)"
        >
          立即抢购
        </el-button>
        <el-button v-else disabled>{{ phaseOf(g) === 'soldOut' ? '已抢光' : '已结束' }}</el-button>
      </div>
    </el-card>
  </div>

  <div class="tip">每人限抢一件。抢到后 15 分钟内未支付会自动取消，取消后不能再抢。</div>
</template>

<style scoped>
.block {
  margin-bottom: 12px;
}
.label {
  margin-bottom: 6px;
  font-size: 13px;
  color: #606266;
}
.full {
  width: 100%;
}
.list {
  min-height: 120px;
}
.goods {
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
.price {
  margin: 8px 0;
}
.big {
  font-size: 22px;
}
.origin {
  margin-left: 8px;
  font-size: 13px;
  color: #c0c4cc;
  text-decoration: line-through;
}
.foot {
  margin-top: 8px;
}
.tip {
  padding: 4px 0 12px;
  font-size: 12px;
  color: #909399;
  text-align: center;
}
</style>
