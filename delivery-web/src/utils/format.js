/** 金额显示：¥12.50。后端 BigDecimal 序列化后可能是数字，统一转一下 */
export const money = (v) => `¥${Number(v ?? 0).toFixed(2)}`

/** 距离显示：850m / 1.2km */
export const distance = (meters) =>
  meters == null ? '-' : meters < 1000 ? `${meters}m` : `${(meters / 1000).toFixed(1)}km`

/** 把后端的 "yyyy-MM-dd HH:mm:ss" 转成毫秒时间戳（中间换成 T，兼容 Safari） */
export const toTimestamp = (s) => new Date(s.replace(' ', 'T')).getTime()

/**
 * 生成 requestId（接口文档 3.1）。
 * crypto.randomUUID 只在 HTTPS 或 localhost 下可用，部署到普通 HTTP 时走下面的兜底。
 */
export function uuid() {
  if (crypto.randomUUID) return crypto.randomUUID()
  return `${Date.now()}-${Math.random().toString(36).slice(2)}${Math.random().toString(36).slice(2)}`
}
