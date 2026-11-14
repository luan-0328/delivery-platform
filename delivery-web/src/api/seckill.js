import request from '@/utils/request'

const BASE = '/order-service/seckill'

// ---------- 顾客（接口文档 3.15） ----------

/** 秒杀页列表，返回 { serverTime, list }。serverTime 用来校正倒计时 */
export const getSeckillList = (config) => request.get(`${BASE}/list`, config)

/** 抢购。成功只代表抢到名额、正在排队，要用 getSeckillResult 轮询最终结果 */
export const buySeckill = (id, addressId) => request.post(`${BASE}/${id}/buy`, { addressId })

/** 抢购结果 { status: NONE / QUEUING / SUCCESS / FAILED, orderId, message } */
export const getSeckillResult = (id, config) => request.get(`${BASE}/${id}/result`, config)

// ---------- 商户 ----------

/** 我的秒杀商品（分页） */
export const getMySeckill = (params) => request.get(`${BASE}/mine`, { params })

/** 新增 { name, originalPrice, seckillPrice, totalStock, startTime, endTime } */
export const createSeckill = (data) => request.post(BASE, data)

/** 修改，活动开始后返回 30012 */
export const updateSeckill = (id, data) => request.put(`${BASE}/${id}`, data)

/** 删除，活动开始后返回 30012 */
export const deleteSeckill = (id) => request.delete(`${BASE}/${id}`)

/** 对账 { totalStock, mysqlStock, redisStock, activeOrders, pending, consistent } */
export const getSeckillReconcile = (id) => request.get(`${BASE}/${id}/reconcile`)
