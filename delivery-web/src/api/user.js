import request from '@/utils/request'

const BASE = '/user-service/user'

// ---------- 当前用户（UserController，接口文档 1.4、1.5） ----------

/** 1.4 当前用户信息，phone 是脱敏的 */
export const getMe = () => request.get(`${BASE}/me`)

/** 1.5 修改个人信息 { nickname?, phone? }：只更新传了的字段 */
export const updateMe = (data) => request.put(`${BASE}/me`, data)

// ---------- 收货地址（AddressController，接口文档 1.6 ~ 1.10） ----------

/** 1.6 地址列表，默认地址排第一个，最多 20 条 */
export const getAddressList = () => request.get(`${BASE}/address/list`)

/** 1.7 新增地址，返回地址 id */
export const createAddress = (data) => request.post(`${BASE}/address`, data)

/** 1.8 修改地址（整体覆盖）。isDefault 不传表示默认状态不变 */
export const updateAddress = (id, data) => request.put(`${BASE}/address/${id}`, data)

/** 1.9 删除地址 */
export const deleteAddress = (id) => request.delete(`${BASE}/address/${id}`)

/** 1.10 设为默认地址 */
export const setDefaultAddress = (id) => request.put(`${BASE}/address/${id}/default`)
