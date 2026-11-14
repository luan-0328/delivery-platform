<script setup>
import { ORDER_STATUS, PAY_STATUS, CANCEL_REASON, OPERATOR_ROLE } from '@/utils/enums'
import { money } from '@/utils/format'

/** 订单信息的展示部分（基本信息、商品、状态流水），只负责显示，数据由父组件传进来 */
defineProps({
  detail: { type: Object, required: true },
  logs: { type: Array, default: () => [] },
  // 骑手要知道去哪取货，顾客想看是哪家店；商家看自己的店名没有意义
  showMerchant: { type: Boolean, default: false }
})

const statusOf = (s) => ORDER_STATUS[s] || { label: s, type: 'info' }
</script>

<template>
  <el-descriptions :column="1" border size="small">
    <el-descriptions-item label="订单号">{{ detail.orderNo }}</el-descriptions-item>
    <el-descriptions-item label="状态">
      <el-tag :type="statusOf(detail.status).type" size="small">{{ detail.statusDesc }}</el-tag>
      <span class="pay">{{ PAY_STATUS[detail.payStatus] }}</span>
    </el-descriptions-item>
    <el-descriptions-item v-if="showMerchant" label="商家">
      {{ detail.merchantName }}
      <div class="sub">{{ detail.merchantAddress }}</div>
    </el-descriptions-item>
    <el-descriptions-item label="收货人">{{ detail.receiverName }} {{ detail.receiverPhone }}</el-descriptions-item>
    <el-descriptions-item label="收货地址">{{ detail.receiverAddress }}</el-descriptions-item>
    <el-descriptions-item label="备注">{{ detail.remark || '无' }}</el-descriptions-item>
    <el-descriptions-item label="下单时间">{{ detail.createTime }}</el-descriptions-item>
    <el-descriptions-item v-if="detail.riderId" label="骑手">已分配（ID {{ detail.riderId }}）</el-descriptions-item>
    <el-descriptions-item v-if="detail.status === 90" label="取消原因">
      {{ CANCEL_REASON[detail.cancelReason] || detail.cancelReason }}
      <span v-if="detail.cancelRemark">：{{ detail.cancelRemark }}</span>
    </el-descriptions-item>
  </el-descriptions>

  <h4>商品</h4>
  <el-table :data="detail.items" size="small" border>
    <el-table-column prop="goodsName" label="商品" />
    <el-table-column label="单价" width="80">
      <template #default="{ row }">{{ money(row.price) }}</template>
    </el-table-column>
    <el-table-column prop="quantity" label="数量" width="60" />
    <el-table-column label="小计" width="80">
      <template #default="{ row }">{{ money(row.amount) }}</template>
    </el-table-column>
  </el-table>
  <div class="amount">
    商品 {{ money(detail.goodsAmount) }} + 配送费 {{ money(detail.deliveryFee) }} =
    <span class="money">{{ money(detail.totalAmount) }}</span>
  </div>

  <h4>状态流水</h4>
  <el-timeline>
    <el-timeline-item v-for="(log, i) in logs" :key="i" :timestamp="log.createTime" :type="statusOf(log.toStatus).type">
      {{ log.toStatusDesc }}
      <el-text type="info" size="small">（{{ OPERATOR_ROLE[log.operatorRole] || log.operatorRole }}）</el-text>
      <div v-if="log.remark" class="sub">{{ log.remark }}</div>
    </el-timeline-item>
  </el-timeline>
</template>

<style scoped>
.pay {
  margin-left: 8px;
  color: #909399;
  font-size: 12px;
}
.amount {
  margin-top: 8px;
  text-align: right;
  font-size: 13px;
}
.sub {
  color: #909399;
  font-size: 12px;
}
h4 {
  margin: 20px 0 8px;
}
</style>
