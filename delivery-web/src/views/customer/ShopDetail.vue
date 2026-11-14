<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getMerchantDetail, getMerchantGoods } from '@/api/merchant'
import { useCartStore } from '@/stores/cart'
import { money } from '@/utils/format'

// 后端限制：一单最多 20 种商品，单个商品最多 99 件（CreateOrderReq）
const MAX_KINDS = 20
const MAX_QUANTITY = 99

const route = useRoute()
const router = useRouter()
const cart = useCartStore()

const merchant = ref(null)
const goods = ref([])
const loading = ref(true)

onMounted(async () => {
  try {
    const id = route.params.id
    const [m, g] = await Promise.all([getMerchantDetail(id), getMerchantGoods(id)])
    merchant.value = m
    goods.value = g
  } catch {
    router.replace('/customer/shops')
  } finally {
    loading.value = false
  }
})

const isOpen = computed(() => merchant.value?.businessStatus === 1)

// 底部结算栏只统计当前这家店：购物车里可能还是别家店的商品
const cartIsHere = computed(() => cart.merchantId === merchant.value?.id)

const maxOf = (g) => Math.min(g.stock, MAX_QUANTITY)

async function change(g, quantity) {
  // 购物车里已经有别家店的商品：一单只能属于一家店，问一下要不要清空
  if (cart.merchantId && !cartIsHere.value) {
    try {
      await ElMessageBox.confirm(`购物车里有「${cart.merchantName}」的商品，继续会清空，确定吗？`, '提示', { type: 'warning' })
    } catch {
      return
    }
    cart.clear()
  }

  const isNewKind = cart.quantityOf(g.id) === 0 && quantity > 0
  if (isNewKind && cart.items.length >= MAX_KINDS) {
    ElMessage.warning(`一单最多 ${MAX_KINDS} 种商品`)
    return
  }
  cart.setQuantity(merchant.value, g, quantity)
}
</script>

<template>
  <div v-loading="loading" class="page">
    <template v-if="merchant">
      <el-card class="head">
        <div class="name">{{ merchant.name }}</div>
        <div class="sub">{{ merchant.address }}</div>
        <div class="sub">电话 {{ merchant.phone }}</div>
        <div v-if="merchant.openTime && merchant.closeTime" class="sub">营业时间 {{ merchant.openTime }} ~ {{ merchant.closeTime }}</div>
        <!-- 打烊的店能看商品，但不能下单（接口文档 2.7） -->
        <el-alert v-if="!isOpen" type="warning" :closable="false" title="商家已打烊，暂时不能下单" style="margin-top: 10px" />
      </el-card>

      <el-empty v-if="goods.length === 0" description="这家店还没有上架商品" />

      <el-card v-for="g in goods" :key="g.id" class="goods" shadow="never">
        <div class="row">
          <div>
            <div class="goods-name">{{ g.name }}</div>
            <span class="money">{{ money(g.price) }}</span>
            <span class="sub stock">库存 {{ g.stock }}</span>
          </div>

          <el-tag v-if="g.stock === 0" type="info">售罄</el-tag>
          <!-- 没用 el-input-number：要先弹窗确认才能改，数量必须完全由 cart 决定 -->
          <div v-else class="stepper">
            <template v-if="cart.quantityOf(g.id) > 0">
              <el-button circle size="small" icon="Minus" @click="change(g, cart.quantityOf(g.id) - 1)" />
              <span class="qty">{{ cart.quantityOf(g.id) }}</span>
            </template>
            <el-button
              circle
              size="small"
              type="primary"
              icon="Plus"
              :disabled="!isOpen || cart.quantityOf(g.id) >= maxOf(g)"
              @click="change(g, cart.quantityOf(g.id) + 1)"
            />
          </div>
        </div>
      </el-card>

      <div v-if="cartIsHere && cart.totalQuantity > 0" class="cart-bar">
        <span>共 {{ cart.totalQuantity }} 件 <span class="money">{{ money(cart.goodsAmount) }}</span></span>
        <el-button type="primary" :disabled="!isOpen" @click="router.push('/customer/checkout')">去结算</el-button>
      </div>
    </template>
  </div>
</template>

<style scoped>
.page {
  min-height: 200px;
}
.head {
  margin-bottom: 12px;
}
.name {
  font-size: 18px;
  font-weight: 600;
}
.sub {
  margin-top: 4px;
  font-size: 13px;
  color: #909399;
}
.goods {
  margin-bottom: 8px;
}
.goods :deep(.el-card__body) {
  padding: 12px;
}
.row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.goods-name {
  font-weight: 500;
  margin-bottom: 4px;
}
.stock {
  margin-left: 8px;
}
.stepper {
  display: flex;
  align-items: center;
  gap: 8px;
}
/* el-button 相邻时自带 margin-left，这里间距由 gap 控制 */
.stepper :deep(.el-button + .el-button) {
  margin-left: 0;
}
.qty {
  min-width: 18px;
  text-align: center;
}
.cart-bar {
  position: sticky;
  bottom: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 12px;
  padding: 10px 14px;
  background: #fff;
  border-radius: 8px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.12);
}
</style>
