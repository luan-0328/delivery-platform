import request from '@/utils/request'

const BASE = '/order-service/order'

// ---------- 顾客（接口文档 3.1 ~ 3.3、3.5） ----------

/**
 * 3.1 创建订单 { requestId, merchantId, addressId, items: [{ goodsId, quantity }], remark? }
 * 这条链路最长（3 次 Feign 校验 + Redis 预扣 + 建单事务），超时放宽。
 * 就算真的超时，用同一个 requestId 重试也只会拿到同一个订单，不会重复下单。
 */
export const createOrder = (data) => request.post(`${BASE}/create`, data, { timeout: 20000 })

/** 3.2 模拟支付：10 → 20 */
export const payOrder = (id) => request.post(`${BASE}/${id}/pay`)

/** 3.3 取消订单，只有待支付、待商户接单能取消。reason 可不填 */
export const cancelOrder = (id, reason) => request.post(`${BASE}/${id}/cancel`, { reason })

/** 3.5 我的订单（分页）。params: { pageNum, pageSize, status? } */
export const getUserOrders = (params) => request.get(`${BASE}/user/list`, { params })

// ---------- 骑手（接口文档 3.9 ~ 3.11） ----------

/** 3.9 骑手的订单（分页）。status 常用 40、50、60 */
export const getRiderOrders = (params, config) => request.get(`${BASE}/rider/list`, { params, ...config })

/** 3.10 取货：40 → 50 */
export const pickupOrder = (id) => request.post(`${BASE}/${id}/pickup`)

/** 3.11 送达：50 → 60 */
export const completeOrder = (id) => request.post(`${BASE}/${id}/complete`)

// ---------- 商户（接口文档 3.6 ~ 3.8） ----------

/** 3.6 商户订单列表（分页）。params: { pageNum, pageSize, status? }；不会返回待支付(10) */
export const getMerchantOrders = (params, config) =>
  request.get(`${BASE}/merchant/list`, { params, ...config })

/** 3.7 商户接单：20 → 30，之后 dispatch-service 开始派单 */
export const merchantAccept = (id) => request.post(`${BASE}/${id}/merchant-accept`)

/** 3.8 商户拒单：20 → 90，必须填原因（≤100 字） */
export const merchantReject = (id, reason) => request.post(`${BASE}/${id}/merchant-reject`, { reason })

// ---------- 三种角色共用（后端按角色校验归属、脱敏手机号） ----------

/** 3.4 订单详情 */
export const getOrderDetail = (id, config) => request.get(`${BASE}/${id}`, config)

/** 3.12 订单状态流水 */
export const getOrderStatusLog = (id, config) => request.get(`${BASE}/${id}/status-log`, config)
