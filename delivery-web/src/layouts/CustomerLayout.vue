<script setup>
import MobileShell from '@/components/MobileShell.vue'

const tabs = [
  { path: '/customer/shops', title: '商家', icon: 'Shop' },
  { path: '/customer/seckill', title: '秒杀', icon: 'Lightning' },
  { path: '/customer/orders', title: '订单', icon: 'Tickets' },
  { path: '/customer/me', title: '我的', icon: 'User' }
]
</script>

<template>
  <MobileShell :tabs="tabs">
    <router-view />
  </MobileShell>
</template>
