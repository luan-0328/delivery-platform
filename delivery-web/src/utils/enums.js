/**
 * 和后端 common-core enums 对应（接口文档第 9 章）。
 * type 是 el-tag 的颜色：primary / success / warning / danger / info
 */

export const ROLE_OPTIONS = [
  { value: 'USER', label: '顾客' },
  { value: 'MERCHANT', label: '商家' },
  { value: 'RIDER', label: '骑手' }
]

export const ORDER_STATUS = {
  10: { label: '待支付', type: 'info' },
  20: { label: '待商户接单', type: 'danger' },
  30: { label: '待骑手接单', type: 'warning' },
  40: { label: '骑手已接单', type: 'primary' },
  50: { label: '配送中', type: 'primary' },
  60: { label: '已完成', type: 'success' },
  90: { label: '已取消', type: 'info' }
}

export const PAY_STATUS = {
  0: '未支付',
  1: '已支付',
  2: '已退款'
}

export const CANCEL_REASON = {
  PAY_TIMEOUT: '支付超时',
  USER_CANCEL: '用户取消',
  MERCHANT_REJECT: '商户拒单',
  DISPATCH_TIMEOUT: '派单超时，无骑手接单',
  OUT_OF_STOCK: '商品缺货'
}

export const OPERATOR_ROLE = {
  USER: '顾客',
  MERCHANT: '商家',
  RIDER: '骑手',
  SYSTEM: '系统'
}
