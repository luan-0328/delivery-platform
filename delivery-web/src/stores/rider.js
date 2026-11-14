import { defineStore } from 'pinia'
import { ref, reactive, computed, watch } from 'vue'
import { getMyRider, riderOnline, riderOffline, reportLocation } from '@/api/rider'

const POSITION_KEY = 'delivery-rider-position'

function loadPosition() {
  try {
    const saved = JSON.parse(localStorage.getItem(POSITION_KEY))
    if (saved?.lng != null && saved?.lat != null) return saved
  } catch {
    // 数据坏了就用默认值
  }
  // 默认值在接口文档 10.1 联调用例的商户附近，派单半径第一轮 3km
  return { lng: 116.398, lat: 39.917 }
}

/**
 * 骑手档案、上下线、当前位置。顶栏、接单大厅、我的页面都要用。
 * 项目没有接地图，位置是骑手手动填的，用来模拟 GPS。
 */
export const useRiderStore = defineStore('rider', () => {
  const profile = ref(null)
  // true = 查过了，还没建档（后端返回 40001）
  const notCreated = ref(false)
  const position = reactive(loadPosition())

  // 改位置就存起来，刷新页面后不用重填
  watch(position, () => localStorage.setItem(POSITION_KEY, JSON.stringify(position)))

  const isOnline = computed(() => profile.value?.workStatus === 1)

  async function fetchProfile() {
    try {
      profile.value = await getMyRider({ silent: true })
      notCreated.value = false
    } catch (e) {
      if (e.code === 40001) {
        profile.value = null
        notCreated.value = true
        return
      }
      throw e
    }
  }

  async function goOnline() {
    await riderOnline({ lng: position.lng, lat: position.lat })
    await fetchProfile()
  }

  async function goOffline() {
    await riderOffline()
    await fetchProfile()
  }

  /** 上报一次位置。心跳和手动改位置都走这里 */
  async function report() {
    try {
      await reportLocation({ lng: position.lng, lat: position.lat }, { silent: true })
    } catch (e) {
      // 40003：后端认为已经离线（比如在别的设备下线了），同步一下状态，心跳自然停掉
      if (e.code === 40003) await fetchProfile()
    }
  }

  function reset() {
    profile.value = null
    notCreated.value = false
  }

  return { profile, notCreated, position, isOnline, fetchProfile, goOnline, goOffline, report, reset }
})
