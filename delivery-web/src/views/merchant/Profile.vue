<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useMerchantStore } from '@/stores/merchant'
import { createMerchant, updateMyMerchant } from '@/api/merchant'

const router = useRouter()
const merchantStore = useMerchantStore()

// 有档案 = 编辑（2.3），没档案 = 创建（2.1）。同一个表单，提交时调不同接口
const isCreate = computed(() => merchantStore.notCreated)

const form = reactive({
  name: '',
  phone: '',
  address: '',
  // 默认值是接口文档 10.1 联调用例里的商户坐标
  lng: 116.397128,
  lat: 39.916527,
  openTime: '09:00',
  closeTime: '22:00'
})
const formRef = ref()
const saving = ref(false)

/** 把 store 里的档案回填到表单（2.3 是整体覆盖，必须先回显再提交） */
function fillForm() {
  const p = merchantStore.profile
  if (!p) return
  // Object.assign 逐个字段赋值，form 仍是同一个 reactive 对象，界面会跟着更新
  Object.assign(form, {
    name: p.name,
    phone: p.phone,
    address: p.address,
    lng: Number(p.lng),
    lat: Number(p.lat),
    openTime: p.openTime,
    closeTime: p.closeTime
  })
}
onMounted(fillForm)

// 和后端 MerchantReq 一致（接口文档 2.1）
const rules = {
  name: [
    { required: true, message: '请输入店名', trigger: 'blur' },
    { max: 30, message: '最多 30 字', trigger: 'blur' }
  ],
  phone: [
    { required: true, message: '请输入联系电话', trigger: 'blur' },
    { max: 20, message: '最多 20 位', trigger: 'blur' }
  ],
  address: [
    { required: true, message: '请输入地址', trigger: 'blur' },
    { max: 200, message: '最多 200 字', trigger: 'blur' }
  ],
  lng: [{ required: true, message: '请输入经度', trigger: 'blur' }],
  lat: [{ required: true, message: '请输入纬度', trigger: 'blur' }]
}

async function onSubmit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  saving.value = true
  // 先记下来：fetchProfile 之后 isCreate 就变成 false 了
  const creating = isCreate.value
  try {
    if (creating) {
      await createMerchant(form)
      ElMessage.success('店铺创建成功，当前为打烊状态，可在顶栏开始营业')
    } else {
      await updateMyMerchant(form)
      ElMessage.success('已保存')
    }
    // 重新拉一次档案，顶栏店名、营业开关跟着刷新
    await merchantStore.fetchProfile()
    fillForm()
    // 刚建完店，下一步自然是上架商品
    if (creating) router.push('/merchant/goods')
  } catch {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <el-card class="page-card">
    <template #header>{{ isCreate ? '创建店铺' : '店铺信息' }}</template>

    <el-alert
      v-if="isCreate"
      type="warning"
      show-icon
      :closable="false"
      title="还没有店铺档案"
      description="填写并保存后才能管理商品和接单。创建后默认是打烊状态。"
      style="margin-bottom: 20px"
    />

    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px" class="form">
      <el-form-item label="店名" prop="name">
        <el-input v-model="form.name" maxlength="30" show-word-limit />
      </el-form-item>
      <el-form-item label="联系电话" prop="phone">
        <el-input v-model="form.phone" maxlength="20" />
      </el-form-item>
      <el-form-item label="地址" prop="address">
        <el-input v-model="form.address" type="textarea" :rows="2" maxlength="200" show-word-limit />
      </el-form-item>
      <el-form-item label="经度" prop="lng">
        <!-- precision=6：和后端约定的 6 位小数一致 -->
        <el-input-number v-model="form.lng" :min="-180" :max="180" :precision="6" :step="0.001" controls-position="right" />
      </el-form-item>
      <el-form-item label="纬度" prop="lat">
        <el-input-number v-model="form.lat" :min="-90" :max="90" :precision="6" :step="0.001" controls-position="right" />
      </el-form-item>
      <el-form-item label="营业时间">
        <!-- el-time-select 的值就是字符串 "09:00"，正好是后端 LocalTime 约定的 HH:mm 格式 -->
        <el-time-select v-model="form.openTime" start="00:00" end="23:30" step="00:30" placeholder="开门" style="width: 130px" />
        <span class="sep">至</span>
        <el-time-select v-model="form.closeTime" start="00:00" end="23:30" step="00:30" placeholder="打烊" style="width: 130px" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="saving" @click="onSubmit">{{ isCreate ? '创建店铺' : '保存' }}</el-button>
      </el-form-item>
    </el-form>

    <el-text type="info" size="small">
      经纬度是派单时搜索附近骑手的中心点。仅展示营业时间，不会自动开关店。
    </el-text>
  </el-card>
</template>

<style scoped>
.form {
  max-width: 560px;
}
.sep {
  margin: 0 8px;
  color: #909399;
}
</style>
