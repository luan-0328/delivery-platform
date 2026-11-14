<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { getMerchantList } from '@/api/merchant'

const router = useRouter()

// onlyOpen 默认 true，和后端 MerchantQueryReq 的默认行为一致（接口文档 2.5）
const query = reactive({ pageNum: 1, pageSize: 10, keyword: '', onlyOpen: true })
const list = ref([])
const total = ref(0)
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    const page = await getMerchantList(query)
    list.value = page.records
    total.value = page.total
  } finally {
    loading.value = false
  }
}
onMounted(load)

function onSearch() {
  query.pageNum = 1
  load()
}
</script>

<template>
  <div class="filters">
    <el-input v-model="query.keyword" placeholder="搜索店名" prefix-icon="Search" clearable @change="onSearch" />
    <el-checkbox v-model="query.onlyOpen" @change="onSearch">只看营业中</el-checkbox>
  </div>

  <div v-loading="loading" class="list">
    <el-empty v-if="!loading && list.length === 0" description="没有符合条件的商家" />
    <el-card v-for="m in list" :key="m.id" class="shop" shadow="hover" @click="router.push(`/customer/shops/${m.id}`)">
      <div class="row">
        <span class="name">{{ m.name }}</span>
        <el-tag :type="m.businessStatus === 1 ? 'success' : 'info'" size="small">
          {{ m.businessStatus === 1 ? '营业中' : '已打烊' }}
        </el-tag>
      </div>
      <div class="sub">{{ m.address }}</div>
      <div v-if="m.openTime && m.closeTime" class="sub">营业时间 {{ m.openTime }} ~ {{ m.closeTime }}</div>
    </el-card>
  </div>

  <div v-if="total > query.pageSize" class="pagination">
    <el-pagination v-model:current-page="query.pageNum" :page-size="query.pageSize" :total="total" layout="prev, pager, next" size="small" @current-change="load" />
  </div>
</template>

<style scoped>
.filters {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}
.list {
  min-height: 120px;
}
.shop {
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
  font-size: 16px;
}
.sub {
  margin-top: 4px;
  font-size: 13px;
  color: #909399;
}
</style>
