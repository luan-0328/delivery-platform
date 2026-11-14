<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { getMyGoods, createGoods, updateGoods, updateGoodsStatus } from '@/api/merchant'

// ---------------- 列表 ----------------
// 查询条件就是 2.12 的 Query 参数，status 为 '' 表示全部
const query = reactive({ pageNum: 1, pageSize: 10, status: '' })
const list = ref([])
const total = ref(0)
const loading = ref(false)

async function loadList() {
  loading.value = true
  try {
    // 空字符串不传：后端 status 是 Integer，传 "" 会转换失败返回 400
    const params = { ...query, status: query.status === '' ? undefined : query.status }
    const page = await getMyGoods(params)
    list.value = page.records
    total.value = page.total
  } finally {
    loading.value = false
  }
}
onMounted(loadList)

function onFilterChange() {
  // 换筛选条件要回到第一页，否则可能停在一个不存在的页码上
  query.pageNum = 1
  loadList()
}

// ---------------- 新增 / 编辑（同一个弹窗） ----------------
const dialogVisible = ref(false)
const editingId = ref(null) // null = 新增
const goodsForm = reactive({ name: '', price: 1, stock: 0, status: 1 })
const goodsFormRef = ref()
const saving = ref(false)
// 打开编辑弹窗时的库存。保存时库存没改就不传 stock：
// 弹窗开着的这段时间里可能又卖出去几件，把打开时的旧数原样传回去，会把这几件"卖回来"，造成超卖
const originalStock = ref(0)

const goodsRules = {
  name: [
    { required: true, message: '请输入商品名', trigger: 'blur' },
    { max: 30, message: '最多 30 字', trigger: 'blur' }
  ],
  price: [{ required: true, message: '请输入价格', trigger: 'blur' }],
  stock: [{ required: true, message: '请输入库存', trigger: 'blur' }]
}

function openCreate() {
  editingId.value = null
  Object.assign(goodsForm, { name: '', price: 1, stock: 0, status: 1 })
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  // 后端的 BigDecimal 序列化后是数字，保险起见再 Number 一下
  Object.assign(goodsForm, { name: row.name, price: Number(row.price), stock: row.stock })
  originalStock.value = row.stock
  dialogVisible.value = true
}

async function onSave() {
  const valid = await goodsFormRef.value.validate().catch(() => false)
  if (!valid) return

  saving.value = true
  try {
    if (editingId.value) {
      // 2.9 名称、价格、库存一起改；上下架有单独的接口
      const data = { name: goodsForm.name, price: goodsForm.price }
      if (goodsForm.stock !== originalStock.value) {
        data.stock = goodsForm.stock
      }
      await updateGoods(editingId.value, data)
      ElMessage.success('已修改')
    } else {
      await createGoods({ ...goodsForm })
      ElMessage.success('已新增')
    }
    dialogVisible.value = false
    loadList()
  } catch {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

// ---------------- 上下架 ----------------
// 每行一个 loading，用 id 做 key，防止连点
const statusLoading = reactive({})

async function toggleStatus(row) {
  const next = row.status === 1 ? 0 : 1
  statusLoading[row.id] = true
  try {
    await updateGoodsStatus(row.id, next)
    // 只改这一行，不用重新拉整个列表
    row.status = next
    ElMessage.success(next === 1 ? '已上架' : '已下架')
  } catch {
    //
  } finally {
    statusLoading[row.id] = false
  }
}
</script>

<template>
  <el-card class="page-card">
    <div class="toolbar">
      <el-radio-group v-model="query.status" @change="onFilterChange">
        <el-radio-button value="">全部</el-radio-button>
        <el-radio-button :value="1">已上架</el-radio-button>
        <el-radio-button :value="0">已下架</el-radio-button>
      </el-radio-group>
      <el-button type="primary" icon="Plus" @click="openCreate">新增商品</el-button>
    </div>

    <el-table v-loading="loading" :data="list" stripe empty-text="还没有商品，点右上角新增">
      <el-table-column prop="name" label="商品名" min-width="160" />
      <el-table-column label="价格" width="120">
        <!-- 作用域插槽：#default="{ row }" 拿到当前行的数据，自定义怎么显示 -->
        <template #default="{ row }">
          <span class="money">¥{{ Number(row.price).toFixed(2) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="库存" width="120">
        <template #default="{ row }">
          <el-tag v-if="row.stock === 0" type="danger" size="small">售罄</el-tag>
          <span v-else :class="{ low: row.stock < 5 }">{{ row.stock }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
            {{ row.status === 1 ? '上架' : '下架' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="180" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button
            link
            :type="row.status === 1 ? 'warning' : 'success'"
            :loading="statusLoading[row.id]"
            @click="toggleStatus(row)"
          >
            {{ row.status === 1 ? '下架' : '上架' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination">
      <!-- v-model:current-page 双向绑定页码；@change 在页码或每页条数变化时触发 -->
      <el-pagination
        v-model:current-page="query.pageNum"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        background
        @change="loadList"
      />
    </div>
  </el-card>

  <!-- 新增 / 编辑弹窗 -->
  <el-dialog v-model="dialogVisible" :title="editingId ? '编辑商品' : '新增商品'" width="440px">
    <el-form ref="goodsFormRef" :model="goodsForm" :rules="goodsRules" label-width="70px">
      <el-form-item label="商品名" prop="name">
        <el-input v-model="goodsForm.name" maxlength="30" show-word-limit />
      </el-form-item>
      <el-form-item label="价格" prop="price">
        <el-input-number v-model="goodsForm.price" :min="0.01" :max="9999.99" :precision="2" :step="1" />
      </el-form-item>
      <el-form-item label="库存" prop="stock">
        <el-input-number v-model="goodsForm.stock" :min="0" :max="99999" :precision="0" />
        <div v-if="editingId" class="tip">填现在能卖多少件（比如盘点后货架上的数量）。不改就不会动库存</div>
      </el-form-item>
      <!-- v-if：编辑时不显示状态，上下架在列表里单独操作 -->
      <template v-if="!editingId">
        <el-form-item label="状态">
          <el-radio-group v-model="goodsForm.status">
            <el-radio :value="1">立即上架</el-radio>
            <el-radio :value="0">先不上架</el-radio>
          </el-radio-group>
        </el-form-item>
      </template>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="onSave">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.low {
  color: #e6a23c;
  font-weight: 600;
}
.tip {
  color: #909399;
  font-size: 12px;
  line-height: 1.5;
  width: 100%;
}
</style>
