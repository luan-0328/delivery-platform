<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getAddressList, deleteAddress, setDefaultAddress } from '@/api/user'
import AddressFormDialog from '@/components/AddressFormDialog.vue'

// 后端限制：每个用户最多 20 个地址（接口文档 1.7）
const MAX_ADDRESSES = 20

const list = ref([])
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    list.value = await getAddressList()
  } finally {
    loading.value = false
  }
}
onMounted(load)

const dialogVisible = ref(false)
const editing = ref(null)

function openCreate() {
  editing.value = null
  dialogVisible.value = true
}

function openEdit(row) {
  editing.value = row
  dialogVisible.value = true
}

async function onSetDefault(row) {
  try {
    await setDefaultAddress(row.id)
    ElMessage.success('已设为默认')
    load()
  } catch {
    // 拦截器已提示
  }
}

async function onDelete(row) {
  try {
    await ElMessageBox.confirm(`删除地址「${row.address}」？已下的订单不受影响。`, '提示', { type: 'warning' })
    await deleteAddress(row.id)
    ElMessage.success('已删除')
    load()
  } catch {
    // 点了取消，或拦截器已提示
  }
}
</script>

<template>
  <div class="toolbar">
    <el-text type="info" size="small">共 {{ list.length }} 个，最多 {{ MAX_ADDRESSES }} 个</el-text>
    <el-button type="primary" icon="Plus" :disabled="list.length >= MAX_ADDRESSES" @click="openCreate">新增地址</el-button>
  </div>

  <div v-loading="loading" class="list">
    <el-empty v-if="!loading && list.length === 0" description="还没有收货地址" />
    <el-card v-for="a in list" :key="a.id" class="address" shadow="never">
      <div>
        <strong>{{ a.contact }}</strong> {{ a.phone }}
        <el-tag v-if="a.isDefault" size="small">默认</el-tag>
      </div>
      <div class="sub">{{ a.address }}</div>
      <div class="ops">
        <el-button v-if="!a.isDefault" link type="primary" @click="onSetDefault(a)">设为默认</el-button>
        <el-button link type="primary" @click="openEdit(a)">编辑</el-button>
        <el-button link type="danger" @click="onDelete(a)">删除</el-button>
      </div>
    </el-card>
  </div>

  <AddressFormDialog v-model="dialogVisible" :address="editing" @saved="load" />
</template>

<style scoped>
.list {
  min-height: 120px;
}
.address {
  margin-bottom: 10px;
}
.sub {
  margin-top: 4px;
  font-size: 13px;
  color: #909399;
}
.ops {
  margin-top: 8px;
  text-align: right;
}
</style>
