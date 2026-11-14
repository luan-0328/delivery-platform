<script setup>
import { ref, reactive } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { login } from '@/api/auth'
import { useUserStore } from '@/stores/user'
import { HOME_BY_ROLE } from '@/router'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

// reactive：对象整体是响应式的，表单字段直接 form.username 读写
const form = reactive({ username: '', password: '' })
// ref：模板里用 ref="formRef" 拿到 el-form 组件实例，调用它的 validate()
const formRef = ref()
const loading = ref(false)

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

async function onSubmit() {
  // 前端校验不通过就不发请求（validate 失败会抛异常，catch 掉返回 false）
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  try {
    const loginVO = await login(form)
    userStore.setLogin(loginVO)
    ElMessage.success(`欢迎，${loginVO.nickname || loginVO.username}`)
    // 被守卫拦下来的会带 ?redirect=原地址，登录后回去；否则去角色首页
    const target = route.query.redirect || HOME_BY_ROLE[loginVO.role] || '/'
    router.replace(target)
  } catch {
    // 错误提示已经在 request.js 拦截器里弹过了，这里什么都不用做
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-page">
    <el-card class="auth-card" shadow="always">
      <h2 class="title">社区即时配送</h2>
      <p class="subtitle">登录</p>

      <!-- @keyup.enter：在任意输入框按回车都能提交 -->
      <el-form ref="formRef" :model="form" :rules="rules" size="large" @keyup.enter="onSubmit">
        <el-form-item prop="username">
          <el-input v-model="form.username" placeholder="用户名" prefix-icon="User" />
        </el-form-item>
        <el-form-item prop="password">
          <el-input v-model="form.password" type="password" placeholder="密码" prefix-icon="Lock" show-password />
        </el-form-item>
        <el-button type="primary" :loading="loading" class="full" @click="onSubmit">登录</el-button>
      </el-form>

      <div class="footer">
        还没有账号？<router-link to="/register">去注册</router-link>
      </div>
    </el-card>
  </div>
</template>

<!-- scoped：这里的样式只作用于本组件，不会影响别的页面 -->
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
  max-width: 400px;
}
.title {
  margin: 8px 0 4px;
  text-align: center;
}
.subtitle {
  margin: 0 0 24px;
  text-align: center;
  color: #909399;
}
.full {
  width: 100%;
}
.footer {
  margin-top: 16px;
  text-align: center;
  font-size: 14px;
  color: #606266;
}
</style>
