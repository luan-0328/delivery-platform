import request from '@/utils/request'

const BASE = '/rider-service/rider'

/** 4.1 创建骑手档案 { realName, phone }，返回 riderId */
export const createRider = (data) => request.post(BASE, data)

/** 4.2 我的骑手档案。还没建档时返回 40001，config 传 { silent: true } 自己处理 */
export const getMyRider = (config) => request.get(`${BASE}/mine`, config)

/** 4.3 上线，position = { lng, lat } */
export const riderOnline = (position) => request.post(`${BASE}/online`, position)

/** 4.4 下线：不再接新单，手上的单照常取货、送达 */
export const riderOffline = () => request.post(`${BASE}/offline`)

/** 4.5 位置上报（心跳），在线期间每 15 秒一次 */
export const reportLocation = (position, config) => request.post(`${BASE}/location`, position, config)
