import { defineStore } from 'pinia'
import { ref } from 'vue'
import { getMyMerchant } from '@/api/merchant'

/**
 * 当前商户的店铺档案。布局顶栏（营业开关）和"店铺信息"页都要用，放 store 里共享一份。
 */
export const useMerchantStore = defineStore('merchant', () => {
  const profile = ref(null)
  // true = 已经查过了，结果是"还没建店"（后端返回 20001）
  const notCreated = ref(false)

  async function fetchProfile() {
    try {
      // silent：20001 是正常情况（刚注册的商户），不要弹红色错误
      profile.value = await getMyMerchant({ silent: true })
      notCreated.value = false
    } catch (e) {
      if (e.code === 20001) {
        profile.value = null
        notCreated.value = true
        return
      }
      throw e
    }
  }

  function reset() {
    profile.value = null
    notCreated.value = false
  }

  return { profile, notCreated, fetchProfile, reset }
})
