import request from '@/utils/request'

const BASE = '/merchant-service'

// ---------- 店铺档案（MerchantController，接口文档 2.1 ~ 2.4） ----------

/** 2.1 创建商户档案，返回 merchantId */
export const createMerchant = (data) => request.post(`${BASE}/merchant`, data)

/** 2.2 我的商户档案。还没建店时返回 20001，config 传 { silent: true } 自己处理 */
export const getMyMerchant = (config) => request.get(`${BASE}/merchant/mine`, config)

/** 2.3 修改商户档案（整体覆盖，name/phone/address/lng/lat 必填） */
export const updateMyMerchant = (data) => request.put(`${BASE}/merchant/mine`, data)

/** 2.4 修改营业状态：1 营业 / 0 打烊 */
export const updateBusinessStatus = (businessStatus) =>
  request.put(`${BASE}/merchant/mine/business-status`, { businessStatus })

// ---------- 用户浏览（MerchantController，接口文档 2.5 ~ 2.7） ----------

/** 2.5 商户列表（分页）。params: { pageNum, pageSize, keyword?, onlyOpen? } */
export const getMerchantList = (params) => request.get(`${BASE}/merchant/list`, { params })

/** 2.6 商户详情 */
export const getMerchantDetail = (id) => request.get(`${BASE}/merchant/${id}`)

/** 2.7 商户的上架商品（不分页） */
export const getMerchantGoods = (id) => request.get(`${BASE}/merchant/${id}/goods`)

// ---------- 商品（GoodsController，接口文档 2.8 ~ 2.12） ----------

/** 2.12 我的商品列表（分页）。params: { pageNum, pageSize, status? } —— GET 用 params 传 Query 参数 */
export const getMyGoods = (params) => request.get(`${BASE}/goods/mine`, { params })

/** 2.8 新增商品 { name, price, stock, status? }，返回 goodsId */
export const createGoods = (data) => request.post(`${BASE}/goods`, data)

/** 2.9 修改商品 { name?, price?, stock? }：只改传了的字段；stock 是"现在能卖多少"，没改就别传 */
export const updateGoods = (id, data) => request.put(`${BASE}/goods/${id}`, data)

/** 2.10 只改库存：改成"现在能卖多少"（页面上已合并进 2.9 的编辑弹窗） */
export const updateGoodsStock = (id, stock) => request.put(`${BASE}/goods/${id}/stock`, { stock })

/** 2.11 上架 1 / 下架 0 */
export const updateGoodsStatus = (id, status) => request.put(`${BASE}/goods/${id}/status`, { status })
