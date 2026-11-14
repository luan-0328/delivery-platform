<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { createSeckill, deleteSeckill, getMySeckill, getSeckillReconcile, updateSeckill } from '@/api/seckill'
import { money, toTimestamp } from '@/utils/format'

const query = reactive({ pageNum: 1, pageSize: 10 })
const list = ref([])
const total = ref(0)
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    const page = await getMySeckill(query)
    list.value = page.records
    total.value = page.total
  } catch {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
}
onMounted(load)

/** 活动开始后后端不允许修改和删除，按钮直接隐藏 */
const notStarted = (row) => Date.now() < toTimestamp(row.startTime)

function phaseOf(row) {
  const now = Date.now()
  if (now < toTimestamp(row.startTime)) return { label: '未开始', type: 'warning' }
  if (now >= toTimestamp(row.endTime)) return { label: '已结束', type: 'info' }
  return { label: '进行中', type: 'danger' }
}

// ---------------- 新增 / 修改 ----------------
const dialogVisible = ref(false)
const editingId = ref(null)
const form = reactive({ name: '', originalPrice: 10, seckillPrice: 1, totalStock: 10, timeRange: [] })
const formRef = ref()
const saving = ref(false)

// 和后端 SeckillGoodsReq 一致（接口文档 3.15）
const rules = {
  name: [
    { required: true, message: '请输入商品名', trigger: 'blur' },
    { max: 30, message: '最多 30 字', trigger: 'blur' }
  ],
  originalPrice: [{ required: true, message: '请输入原价', trigger: 'blur' }],
  seckillPrice: [{ required: true, message: '请输入秒杀价', trigger: 'blur' }],
  totalStock: [{ required: true, message: '请输入库存', trigger: 'blur' }],
  timeRange: [{ required: true, type: 'array', len: 2, message: '请选择活动时间', trigger: 'change' }]
}

function openCreate() {
  editingId.value = null
  Object.assign(form, { name: '', originalPrice: 10, seckillPrice: 1, totalStock: 10, timeRange: [] })
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  Object.assign(form, {
    name: row.name,
    originalPrice: Number(row.originalPrice),
    seckillPrice: Number(row.seckillPrice),
    totalStock: row.totalStock,
    timeRange: [row.startTime, row.endTime]
  })
  dialogVisible.value = true
}

async function onSave() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  const { timeRange, ...rest } = form
  const data = { ...rest, startTime: timeRange[0], endTime: timeRange[1] }
  saving.value = true
  try {
    if (editingId.value) await updateSeckill(editingId.value, data)
    else await createSeckill(data)
    ElMessage.success('已保存')
    dialogVisible.value = false
    load()
  } catch {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

async function onDelete(row) {
  try {
    await ElMessageBox.confirm(`删除秒杀商品「${row.name}」？`, '提示', { type: 'warning' })
    await deleteSeckill(row.id)
    ElMessage.success('已删除')
    load()
  } catch {
    // 点了取消，或拦截器已提示
  }
}

// ---------------- 对账 ----------------
const reconcile = ref(null)
const reconcileVisible = ref(false)

async function openReconcile(row) {
  try {
    reconcile.value = await getSeckillReconcile(row.id)
    reconcileVisible.value = true
  } catch {
    // 拦截器已提示
  }
}
</script>

<template>
  <el-card class="page-card">
    <div class="toolbar">
      <el-text type="info" size="small">活动开始后不能修改或删除。</el-text>
      <el-button type="primary" icon="Plus" @click="openCreate">新增秒杀商品</el-button>
    </div>

    <el-table v-loading="loading" :data="list" stripe empty-text="还没有秒杀商品">
      <el-table-column prop="name" label="商品名" min-width="140" />
      <el-table-column label="价格" width="130">
        <template #default="{ row }">
          <span class="money">{{ money(row.seckillPrice) }}</span>
          <span class="origin">{{ money(row.originalPrice) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="剩余 / 总量" width="100">
        <template #default="{ row }">{{ row.remainStock }} / {{ row.totalStock }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="phaseOf(row).type" size="small">{{ phaseOf(row).label }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="活动时间" min-width="180">
        <template #default="{ row }">
          <div>{{ row.startTime }}</div>
          <div>{{ row.endTime }}</div>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="170" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openReconcile(row)">对账</el-button>
          <template v-if="notStarted(row)">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="onDelete(row)">删除</el-button>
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
        @change="load"
      />
    </div>
  </el-card>

  <el-dialog v-model="dialogVisible" :title="editingId ? '编辑秒杀商品' : '新增秒杀商品'" width="520px">
    <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
      <el-form-item label="商品名" prop="name">
        <el-input v-model="form.name" maxlength="30" show-word-limit />
      </el-form-item>
      <el-form-item label="原价" prop="originalPrice">
        <el-input-number v-model="form.originalPrice" :min="0.01" :max="9999.99" :precision="2" />
      </el-form-item>
      <el-form-item label="秒杀价" prop="seckillPrice">
        <el-input-number v-model="form.seckillPrice" :min="0.01" :max="9999.99" :precision="2" />
      </el-form-item>
      <el-form-item label="库存" prop="totalStock">
        <el-input-number v-model="form.totalStock" :min="1" :max="99999" :precision="0" />
      </el-form-item>
      <el-form-item label="活动时间" prop="timeRange">
        <!-- value-format：v-model 拿到的是和后端约定的字符串，不是 Date 对象 -->
        <el-date-picker
          v-model="form.timeRange"
          type="datetimerange"
          value-format="YYYY-MM-DD HH:mm:ss"
          start-placeholder="开始时间"
          end-placeholder="结束时间"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="onSave">保存</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="reconcileVisible" title="库存对账" width="420px">
    <el-descriptions v-if="reconcile" :column="1" border size="small">
      <el-descriptions-item label="活动总库存">{{ reconcile.totalStock }}</el-descriptions-item>
      <el-descriptions-item label="MySQL 剩余">{{ reconcile.mysqlStock }}</el-descriptions-item>
      <el-descriptions-item label="Redis 剩余">{{ reconcile.redisStock ?? '已过期' }}</el-descriptions-item>
      <el-descriptions-item label="有效订单">{{ reconcile.activeOrders }}</el-descriptions-item>
      <el-descriptions-item label="排队中">{{ reconcile.pending }}</el-descriptions-item>
      <el-descriptions-item label="结果">
        <el-tag :type="reconcile.consistent ? 'success' : 'danger'" size="small">
          {{ reconcile.consistent ? '一致' : '不一致，请检查' }}
        </el-tag>
      </el-descriptions-item>
    </el-descriptions>
  </el-dialog>
</template>

<style scoped>
.origin {
  margin-left: 6px;
  font-size: 12px;
  color: #c0c4cc;
  text-decoration: line-through;
}
</style>
