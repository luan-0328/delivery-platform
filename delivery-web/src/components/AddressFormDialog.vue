<script setup>
import { ref, reactive, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { createAddress, updateAddress } from '@/api/user'

/**
 * 新增 / 编辑收货地址的弹窗。地址管理页和确认订单页共用。
 * 用法：<AddressFormDialog v-model="visible" :address="editing" @saved="reload" />
 * address 为 null 表示新增。
 */
const visible = defineModel({ type: Boolean, default: false })
const props = defineProps({
  address: { type: Object, default: null }
})
// defineEmits：声明这个组件会向外发什么事件，父组件用 @saved 监听
const emit = defineEmits(['saved'])

// 默认坐标是接口文档 10.1 联调用例的收货位置，项目没接地图，经纬度手填
const EMPTY = { contact: '', phone: '', address: '', lng: 116.4, lat: 39.92, isDefault: false }

const form = reactive({ ...EMPTY })
const formRef = ref()
const saving = ref(false)

// 每次打开时按传入的 address 重置表单，否则会残留上次填的内容
watch(visible, (open) => {
  if (!open) return
  const a = props.address
  Object.assign(form, a ? { ...a, lng: Number(a.lng), lat: Number(a.lat) } : EMPTY)
  formRef.value?.clearValidate()
})

// 和后端 AddressReq 一致（接口文档 1.7）
const rules = {
  contact: [
    { required: true, message: '请输入联系人', trigger: 'blur' },
    { max: 20, message: '最多 20 位', trigger: 'blur' }
  ],
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '手机号格式不对', trigger: 'blur' }
  ],
  address: [
    { required: true, message: '请输入详细地址', trigger: 'blur' },
    { max: 200, message: '最多 200 位', trigger: 'blur' }
  ],
  lng: [{ required: true, message: '请输入经度', trigger: 'blur' }],
  lat: [{ required: true, message: '请输入纬度', trigger: 'blur' }]
}

async function onSave() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  saving.value = true
  try {
    const { contact, phone, address, lng, lat, isDefault } = form
    const data = { contact, phone, address, lng, lat, isDefault }
    let id = props.address?.id
    if (id) {
      await updateAddress(id, data)
    } else {
      id = await createAddress(data)
    }
    ElMessage.success('已保存')
    visible.value = false
    emit('saved', id)
  } catch {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <el-dialog v-model="visible" :title="address ? '编辑地址' : '新增地址'" width="min(460px, 94vw)">
    <el-form ref="formRef" :model="form" :rules="rules" label-width="70px">
      <el-form-item label="联系人" prop="contact">
        <el-input v-model="form.contact" maxlength="20" />
      </el-form-item>
      <el-form-item label="手机号" prop="phone">
        <el-input v-model="form.phone" maxlength="11" />
      </el-form-item>
      <el-form-item label="地址" prop="address">
        <el-input v-model="form.address" type="textarea" :rows="2" maxlength="200" />
      </el-form-item>
      <el-form-item label="经度" prop="lng">
        <el-input-number v-model="form.lng" :min="-180" :max="180" :precision="6" :step="0.001" controls-position="right" />
      </el-form-item>
      <el-form-item label="纬度" prop="lat">
        <el-input-number v-model="form.lat" :min="-90" :max="90" :precision="6" :step="0.001" controls-position="right" />
      </el-form-item>
      <el-form-item label="默认">
        <el-switch v-model="form.isDefault" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="onSave">保存</el-button>
    </template>
  </el-dialog>
</template>
