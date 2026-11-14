import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import * as ElementPlusIconsVue from '@element-plus/icons-vue'

import App from './App.vue'
import router from './router'
import './styles/global.css'

const app = createApp(App)

// 顺序：先装 Pinia，因为路由守卫里要用 store
app.use(createPinia())
app.use(router)
// 全量引入 Element Plus：简单，代价是打包体积大一些，学习项目无所谓
app.use(ElementPlus, { locale: zhCn })

// 把所有图标注册成全局组件，模板里直接写 <Plus /> <Edit />
for (const [name, component] of Object.entries(ElementPlusIconsVue)) {
  app.component(name, component)
}

app.mount('#app')
