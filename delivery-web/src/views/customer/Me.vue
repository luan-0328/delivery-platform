<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { getMe, updateMe } from '@/api/user'
import { useUserStore } from '@/stores/user'
import { useLogout } from '@/composables/useLogout'

const userStore = useUserStore()
const onLogout = useLogout()

const me = ref(null)
// 手机号接口返回的是脱敏的，不能回填进表单，留空表示不修改
const form = reactive({ nickname: '', phone: '' })
const formRef = ref()
const saving = ref(false)

async function load() {
  me.value = await getMe()
  form.nickname = me.value.nickname
  form.phone = ''
}
onMounted(load)

// 和后端 UpdateUserReq 一致（接口文档 1.5）；phone 选填，只有填了才校验格式
const rules = {
  nickname: [{ max: 20, message: '最多 20 位', trigger: 'blur' }],
  phone: [{ pattern: /^1\d{10}$/, message: '手机号格式不对', trigger: 'blur' }]
}

async function onSave() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  // 1.5 只更新传了的字段，所以只传真的有值的
  const data = {}
  if (form.nickname) data.nickname = form.nickname
  if (form.phone) data.phone = form.phone

  saving.value = true
  try {
    await updateMe(data)
    if (data.nickname) userStore.patchUser({ nickname: data.nickname })
    ElMessage.success('已保存')
    await load()
  } catch {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <el-card v-if="me" class="block">
    <el-descriptions :column="1" size="small">
      <el-descriptions-item label="用户名">{{ me.username }}</el-descriptions-item>
      <el-descriptions-item label="手机号">{{ me.phone }}</el-descriptions-item>
      <el-descriptions-item label="注册时间">{{ me.createTime }}</el-descriptions-item>
    </el-descriptions>

    <el-form ref="formRef" :model="form" :rules="rules" label-width="60px" class="form">
      <el-form-item label="昵称" prop="nickname">
        <el-input v-model="form.nickname" maxlength="20" />
      </el-form-item>
      <el-form-item label="手机号" prop="phone">
        <el-input v-model="form.phone" maxlength="11" placeholder="不修改请留空" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="saving" @click="onSave">保存</el-button>
      </el-form-item>
    </el-form>
  </el-card>

  <el-card class="block link" shadow="hover" @click="$router.push('/customer/addresses')">
    <span>收货地址</span>
    <el-icon><ArrowRight /></el-icon>
  </el-card>

  <el-button class="logout" @click="onLogout">退出登录</el-button>
</template>

<style scoped>
.block {
  margin-bottom: 12px;
}
.form {
  margin-top: 16px;
}
.link {
  cursor: pointer;
}
.link :deep(.el-card__body) {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.logout {
  width: 100%;
}
</style>
