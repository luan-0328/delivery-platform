<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { getAddressList } from '@/api/user'
import { createOrder } from '@/api/order'
import { useCartStore } from '@/stores/cart'
import { money, uuid } from '@/utils/format'
import AddressFormDialog from '@/components/AddressFormDialog.vue'

const router = useRouter()
const cart = useCartStore()

/**
 * 防重复提交（接口文档 3.1）：进入确认页时生成一次，这个页面上不管点多少次提交都带同一个。
 * 写在 setup 顶层，组件创建时只执行一次；如果写在 onSubmit 里，每次点击都是新的，就挡不住重复了。
 */
const requestId = uuid()

const addresses = ref([])
const addressId = ref('')
const remark = ref('')
const loading = ref(true)
const submitting = ref(false)
const dialogVisible = ref(false)

/** @param selectId 新增地址后选中它 */
async function loadAddresses(selectId) {
  addresses.value = await getAddressList()
  const list = addresses.value
  // 接口已经把默认地址排在第一个，没有默认地址时第一个也是合理的选择
  addressId.value = selectId || addressId.value || list[0]?.id || ''
}

onMounted(async () => {
  // 刷新页面、或下完单后点返回，购物车可能是空的
  if (cart.items.length === 0) {
    router.replace('/customer/shops')
    return
  }
  try {
    await loadAddresses()
  } finally {
    loading.value = false
  }
})

async function onSubmit() {
  submitting.value = true
  try {
    const order = await createOrder({
      requestId,
      merchantId: cart.merchantId,
      addressId: addressId.value,
      items: cart.items.map((i) => ({ goodsId: i.goodsId, quantity: i.quantity })),
      remark: remark.value || undefined
    })
    cart.clear()
    // replace：详情页点返回不要再回到确认页
    router.replace(`/customer/orders/${order.orderId}`)
  } catch {
    // 库存不足、商户打烊等错误拦截器已提示，用户可以返回修改
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div v-loading="loading" class="page">
    <el-card class="block">
      <template #header>
        <div class="card-head">
          <span>收货地址</span>
          <el-button link type="primary" icon="Plus" @click="dialogVisible = true">新增</el-button>
        </div>
      </template>
      <el-empty v-if="!loading && addresses.length === 0" description="还没有收货地址，请先新增" :image-size="60" />
      <el-radio-group v-model="addressId" class="addresses">
        <el-radio v-for="a in addresses" :key="a.id" :value="a.id" class="address">
          <div>{{ a.contact }} {{ a.phone }} <el-tag v-if="a.isDefault" size="small">默认</el-tag></div>
          <div class="sub">{{ a.address }}</div>
        </el-radio>
      </el-radio-group>
    </el-card>

    <el-card class="block">
      <template #header>{{ cart.merchantName }}</template>
      <div v-for="i in cart.items" :key="i.goodsId" class="item">
        <span>{{ i.name }} x{{ i.quantity }}</span>
        <span>{{ money(Number(i.price) * i.quantity) }}</span>
      </div>
      <el-divider />
      <div class="item">
        <span>商品合计</span>
        <span class="money">{{ money(cart.goodsAmount) }}</span>
      </div>
      <div class="sub">配送费和实付金额以提交后为准。</div>
    </el-card>

    <el-card class="block">
      <el-input v-model="remark" type="textarea" :rows="2" maxlength="100" show-word-limit placeholder="备注（选填），如：放门口就行" />
    </el-card>

    <el-button type="primary" size="large" class="submit" :loading="submitting" :disabled="!addressId" @click="onSubmit">
      提交订单
    </el-button>
  </div>

  <AddressFormDialog v-model="dialogVisible" @saved="loadAddresses" />
</template>

<style scoped>
.page {
  min-height: 200px;
}
.block {
  margin-bottom: 12px;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.addresses {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 10px;
}
/* el-radio 默认固定高度、不换行，地址有两行，要放开 */
.address {
  height: auto;
  margin-right: 0;
  white-space: normal;
}
.item {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  padding: 3px 0;
}
.sub {
  margin-top: 2px;
  font-size: 13px;
  color: #909399;
}
.submit {
  width: 100%;
}
</style>
