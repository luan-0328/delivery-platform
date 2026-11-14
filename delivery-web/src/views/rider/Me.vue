<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { createRider } from '@/api/rider'
import { useRiderStore } from '@/stores/rider'
import { useLogout } from '@/composables/useLogout'

const router = useRouter()
const riderStore = useRiderStore()
const onLogout = useLogout()

// 进页面时刷新一次，显示最新的上报时间
onMounted(() => riderStore.fetchProfile().catch(() => {}))

const form = reactive({ realName: '', phone: '' })
const formRef = ref()
const saving = ref(false)

// 和后端 RiderReq 一致（接口文档 4.1）
const rules = {
  realName: [
    { required: true, message: '请输入姓名', trigger: 'blur' },
    { min: 2, max: 10, message: '2~10 位', trigger: 'blur' }
  ],
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '手机号格式不对', trigger: 'blur' }
  ]
}

async function onCreate() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  saving.value = true
  try {
    await createRider(form)
    ElMessage.success('档案创建成功，当前为离线状态，可在右上角上线')
    await riderStore.fetchProfile()
    router.push('/rider/hall')
  } catch {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <!-- 还没建档 -->
  <el-card v-if="riderStore.notCreated" class="block">
    <template #header>创建骑手档案</template>
    <el-form ref="formRef" :model="form" :rules="rules" label-width="70px">
      <el-form-item label="姓名" prop="realName">
        <el-input v-model="form.realName" maxlength="10" />
      </el-form-item>
      <el-form-item label="手机号" prop="phone">
        <el-input v-model="form.phone" maxlength="11" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="saving" @click="onCreate">创建档案</el-button>
      </el-form-item>
    </el-form>
  </el-card>

  <!-- 已建档 -->
  <el-card v-else-if="riderStore.profile" class="block">
    <el-descriptions :column="1" size="small">
      <el-descriptions-item label="姓名">{{ riderStore.profile.realName }}</el-descriptions-item>
      <el-descriptions-item label="手机号">{{ riderStore.profile.phone }}</el-descriptions-item>
      <el-descriptions-item label="状态">{{ riderStore.profile.workStatusDesc }}</el-descriptions-item>
      <el-descriptions-item label="最近上报">{{ riderStore.profile.lastReportTime || '无（超过 60 秒没上报）' }}</el-descriptions-item>
    </el-descriptions>
  </el-card>

  <el-button class="logout" @click="onLogout">退出登录</el-button>
</template>

<style scoped>
.block {
  margin-bottom: 12px;
}
.logout {
  width: 100%;
}
</style>
