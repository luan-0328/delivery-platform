<script setup>
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { register } from '@/api/auth'
import { ROLE_OPTIONS } from '@/utils/enums'

const router = useRouter()

const form = reactive({
  username: '',
  password: '',
  confirmPassword: '',
  phone: '',
  nickname: '',
  role: 'USER'
})
const formRef = ref()
const loading = ref(false)

/**
 * 规则和后端 RegisterReq 的校验注解保持一致（接口文档 1.1）。
 * 前端校验只是为了体验（少发一次请求），后端 @Valid 才是兜底。
 */
const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]{4,20}$/, message: '4~20 位字母、数字或下划线', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 20, message: '6~20 位', trigger: 'blur' }
  ],
  confirmPassword: [
    {
      // 自定义校验：callback() 通过，callback(new Error(...)) 不通过
      validator: (rule, value, callback) => {
        if (value !== form.password) callback(new Error('两次密码不一致'))
        else callback()
      },
      trigger: 'blur'
    }
  ],
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '手机号格式不对', trigger: 'blur' }
  ],
  nickname: [{ max: 20, message: '最多 20 位', trigger: 'blur' }],
  role: [{ required: true, message: '请选择身份', trigger: 'change' }]
}

async function onSubmit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  try {
    // confirmPassword 只是前端用的，不发给后端
    const { confirmPassword, ...data } = form
    await register(data)
    ElMessage.success('注册成功，请登录')
    router.push('/login')
  } catch {
    // 10001 用户名已存在等错误，拦截器已经提示
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-page">
    <el-card class="auth-card" shadow="always">
      <h2 class="title">注册账号</h2>

      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="身份" prop="role">
          <el-radio-group v-model="form.role">
            <!-- v-for 渲染列表，:key 必须唯一，Vue 靠它判断哪一项变了 -->
            <el-radio-button v-for="r in ROLE_OPTIONS" :key="r.value" :value="r.value">
              {{ r.label }}
            </el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" placeholder="登录用，4~20 位" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" show-password />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input v-model="form.confirmPassword" type="password" show-password />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="form.phone" maxlength="11" />
        </el-form-item>
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="form.nickname" placeholder="选填，不填等于用户名" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="onSubmit">注册</el-button>
          <el-button @click="router.push('/login')">返回登录</el-button>
        </el-form-item>
      </el-form>

      <el-alert
        v-if="form.role !== 'USER'"
        type="info"
        :closable="false"
        show-icon
        :title="form.role === 'MERCHANT' ? '注册后登录，先填写店铺信息才能上架商品' : '注册后登录，先创建骑手档案才能接单'"
      />
    </el-card>
  </div>
</template>

<style scoped>
.auth-page {
  min-height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
  background: linear-gradient(135deg, #e0ecff 0%, #f5f7fa 100%);
}
.auth-card {
  width: 100%;
  max-width: 480px;
}
.title {
  margin: 8px 0 24px;
  text-align: center;
}
</style>
