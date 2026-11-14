import { defineStore } from 'pinia'
import { ref, computed, watch } from 'vue'
import { useUserStore } from '@/stores/user'

const STORAGE_KEY = 'delivery-cart'

/**
 * 购物车。一个订单只能属于一家店（CreateOrderReq 只有一个 merchantId），
 * 所以购物车里同一时间也只放一家店的商品。
 *
 * 只存在前端：价格只用来预览，真正的金额由后端按商品快照算（接口文档 3.1）。
 */
export const useCartStore = defineStore('cart', () => {
  const userStore = useUserStore()

  const merchantId = ref('')
  const merchantName = ref('')
  // [{ goodsId, name, price, quantity }]
  const items = ref([])

  /** 读 localStorage。ownerId 对不上说明是上一个登录的账号留下的，不能给现在的账号用 */
  function load() {
    let saved = {}
    try {
      saved = JSON.parse(localStorage.getItem(STORAGE_KEY)) || {}
    } catch {
      // 数据坏了就当空购物车
    }
    const mine = saved.ownerId && saved.ownerId === userStore.user?.userId
    merchantId.value = mine ? saved.merchantId : ''
    merchantName.value = mine ? saved.merchantName : ''
    items.value = mine ? saved.items : []
  }
  load()

  // 换账号登录时重新读一次
  watch(() => userStore.user?.userId, load)

  // deep：items 里某一项的 quantity 变了也要触发
  watch(
    [merchantId, merchantName, items],
    () => {
      localStorage.setItem(
        STORAGE_KEY,
        JSON.stringify({
          ownerId: userStore.user?.userId,
          merchantId: merchantId.value,
          merchantName: merchantName.value,
          items: items.value
        })
      )
    },
    { deep: true }
  )

  const totalQuantity = computed(() => items.value.reduce((sum, i) => sum + i.quantity, 0))
  const goodsAmount = computed(() => items.value.reduce((sum, i) => sum + Number(i.price) * i.quantity, 0))

  const quantityOf = (goodsId) => items.value.find((i) => i.goodsId === goodsId)?.quantity || 0

  function clear() {
    merchantId.value = ''
    merchantName.value = ''
    items.value = []
  }

  /** 设置某个商品的数量，0 表示从购物车移除。goods 是接口返回的 GoodsVO */
  function setQuantity(merchant, goods, quantity) {
    merchantId.value = merchant.id
    merchantName.value = merchant.name

    const index = items.value.findIndex((i) => i.goodsId === goods.id)
    if (quantity <= 0) {
      if (index >= 0) items.value.splice(index, 1)
      if (items.value.length === 0) clear()
    } else if (index >= 0) {
      items.value[index].quantity = quantity
    } else {
      items.value.push({ goodsId: goods.id, name: goods.name, price: goods.price, quantity })
    }
  }

  return { merchantId, merchantName, items, totalQuantity, goodsAmount, quantityOf, setQuantity, clear }
})
