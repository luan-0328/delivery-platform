import request from '@/utils/request'

const BASE = '/dispatch-service/dispatch'

/** 5.1 可抢订单列表：推送给过我、任务还在等待抢单的订单，最多 20 条 */
export const getAvailableOrders = (config) => request.get(`${BASE}/available`, config)

/** 5.2 抢单，失败时 50001 已被抢、30006 手上的单满了、40003 未上线 */
export const grabOrder = (orderId) => request.post(`${BASE}/grab/${orderId}`)
