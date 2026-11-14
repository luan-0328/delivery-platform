import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'

/** 每个角色登录后的首页 */
export const HOME_BY_ROLE = {
  MERCHANT: '/merchant/orders',
  USER: '/customer/shops',
  RIDER: '/rider/hall'
}

const routes = [
  { path: '/', redirect: '/login' },
  // meta.public：不登录也能访问
  { path: '/login', component: () => import('@/views/Login.vue'), meta: { public: true } },
  { path: '/register', component: () => import('@/views/Register.vue'), meta: { public: true } },

  {
    path: '/merchant',
    // 布局组件：侧边栏 + 顶栏，子路由显示在它里面的 <router-view />
    component: () => import('@/layouts/MerchantLayout.vue'),
    // 子路由会继承父路由的 meta 检查（守卫里用 to.matched 判断）
    meta: { role: 'MERCHANT' },
    redirect: '/merchant/orders',
    children: [
      { path: 'orders', component: () => import('@/views/merchant/Orders.vue'), meta: { title: '订单管理' } },
      { path: 'goods', component: () => import('@/views/merchant/Goods.vue'), meta: { title: '商品管理' } },
      { path: 'seckill', component: () => import('@/views/merchant/Seckill.vue'), meta: { title: '秒杀管理' } },
      { path: 'profile', component: () => import('@/views/merchant/Profile.vue'), meta: { title: '店铺信息' } }
    ]
  },

  {
    path: '/customer',
    component: () => import('@/layouts/CustomerLayout.vue'),
    meta: { role: 'USER' },
    redirect: '/customer/shops',
    children: [
      { path: 'shops', component: () => import('@/views/customer/Shops.vue'), meta: { title: '附近商家' } },
      // :id 是动态参数，页面里用 route.params.id 取
      { path: 'shops/:id', component: () => import('@/views/customer/ShopDetail.vue'), meta: { title: '选购商品', back: true } },
      { path: 'checkout', component: () => import('@/views/customer/Checkout.vue'), meta: { title: '确认订单', back: true } },
      { path: 'seckill', component: () => import('@/views/customer/Seckill.vue'), meta: { title: '限时秒杀' } },
      { path: 'orders', component: () => import('@/views/customer/Orders.vue'), meta: { title: '我的订单' } },
      { path: 'orders/:id', component: () => import('@/views/customer/OrderDetail.vue'), meta: { title: '订单详情', back: true } },
      { path: 'me', component: () => import('@/views/customer/Me.vue'), meta: { title: '我的' } },
      { path: 'addresses', component: () => import('@/views/customer/Addresses.vue'), meta: { title: '收货地址', back: true } }
    ]
  },

  {
    path: '/rider',
    component: () => import('@/layouts/RiderLayout.vue'),
    meta: { role: 'RIDER' },
    redirect: '/rider/hall',
    children: [
      { path: 'hall', component: () => import('@/views/rider/Hall.vue'), meta: { title: '接单大厅' } },
      { path: 'orders', component: () => import('@/views/rider/Orders.vue'), meta: { title: '我的订单' } },
      { path: 'me', component: () => import('@/views/rider/Me.vue'), meta: { title: '我的' } }
    ]
  },

  { path: '/:pathMatch(.*)*', redirect: '/login' }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

/**
 * 全局前置守卫：每次跳转前执行。
 * 返回 true 放行；返回一个路径就改去那个路径。
 *
 * 注意：前端守卫只是体验（不让用户点进看不了的页面），真正的权限在后端：
 * 网关验 token，各服务的 @RequireRole 验角色。改 localStorage 骗过前端也调不通接口。
 */
router.beforeEach((to) => {
  const userStore = useUserStore()

  if (to.meta.public) {
    // 已登录还去登录页 → 直接进自己的首页
    if (userStore.isLoggedIn && (to.path === '/login' || to.path === '/register')) {
      return HOME_BY_ROLE[userStore.role] || true
    }
    return true
  }

  if (!userStore.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  // to.matched 是从父到子匹配到的所有路由，任何一层要求的角色不符就拦下
  const needRole = to.matched.map((r) => r.meta.role).find(Boolean)
  if (needRole && needRole !== userStore.role) {
    return HOME_BY_ROLE[userStore.role] || '/login'
  }
  return true
})

export default router
