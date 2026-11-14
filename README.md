# 社区便利店即时配送调度平台

基于 Spring Cloud Alibaba 的即时配送后端，面向社区便利店、生鲜等**实物库存**零售场景（类似闪购 / 到家业务）：用户下单，商户接单，系统在门店周边 5 公里内派单，骑手抢单配送。

项目重点不在 CRUD，而在下单、库存、派单三条链路上的**一致性、并发和容错**：库存 TCC 预扣、本地消息表、抢单双锁、TTL + 死信延迟重派、秒杀、缓存三灾防护、Sentinel 限流熔断、优雅停机。

```
用户下单 → 模拟支付 → 商户接单 → 调度派单 → 骑手抢单 → 取货 → 送达完成
```

## 架构

```mermaid
flowchart LR
    Web[delivery-web<br/>Vue 3 + Element Plus] --> GW[gateway-service<br/>JWT / 限流 / 身份透传]
    GW --> U[user-service]
    GW --> M[merchant-service]
    GW --> O[order-service]
    GW --> R[rider-service]
    GW --> D[dispatch-service]
    O -- Feign --> U
    O -- "Feign（库存 Try / Cancel）" --> M
    O -- Feign --> R
    D -- Feign --> O
    D -- Feign --> R
    M -. "Feign（在途单回查）" .-> O
    O <-- RabbitMQ --> M
    O <-- RabbitMQ --> D
    subgraph 基础设施
        Nacos[(Nacos<br/>注册 / 配置 / 规则)]
        Redis[(Redis + Redisson)]
        MQ[(RabbitMQ)]
        DB[(MySQL × 5 库)]
    end
```

- **每个服务独立数据库**，不跨库查询。
- **订单状态只由 order-service 修改**，其他服务通过接口或消息驱动它。
- **跨服务一律最终一致**（本地事务 + 本地消息表 + 幂等消费）；每条业务规则只在一个地方判断，那个地方强一致。

## 技术栈

| 类别 | 选型 |
| --- | --- |
| 语言 / 框架 | JDK 21、Spring Boot 3.5.7、Spring Cloud 2025.0.0、Spring Cloud Alibaba 2025.0.0.0 |
| 注册 / 配置中心 | Nacos 3.0.3 |
| 网关 | Spring Cloud Gateway（WebFlux） |
| 服务调用 | OpenFeign + LoadBalancer |
| 限流熔断 | Sentinel（规则持久化在 Nacos） |
| 数据 | MySQL 8、MyBatis-Plus 3.5.12 |
| 缓存 / 锁 | Redis、Redisson 3.45.1、Lua 脚本 |
| 消息 | RabbitMQ（TTL + 死信实现延迟消息，不依赖插件） |
| 鉴权 | JWT（jjwt 0.12.6）+ 服务间凭证 `X-Internal-Token` |
| 接口文档 | springdoc-openapi（Swagger UI，网关聚合） |
| 前端 | Vue 3、Vite、Element Plus、Pinia |

## 服务划分

| 服务 | 端口 | 数据库 | 职责 |
| --- | --- | --- | --- |
| gateway-service | 8080 | — | 路由、JWT 校验、白名单、身份透传、拦截 `/internal/**`、按用户限流 |
| user-service | 8081 | delivery_user | 注册登录（用户 / 商户 / 骑手按角色区分）、签发 JWT、收货地址 |
| merchant-service | 8082 | delivery_merchant | 商户与商品、**库存 TCC**、商户与商品缓存 |
| order-service | 8083 | delivery_order | 下单、模拟支付、接单 / 拒单、状态机、超时取消、秒杀 |
| rider-service | 8084 | delivery_rider | 骑手档案、上下线、位置上报（Redis GEO）、附近骑手查询 |
| dispatch-service | 8085 | delivery_dispatch | 派单任务、骑手抢单、超时扩圈重派 |

## 技术亮点

### 1. 库存一致性：Redis 预扣 + 商户侧 TCC

- Redis Hash `stock:merchant:{merchantId}` 作为可售库存的准值；**库存只由 merchant-service 读写**，order-service 不碰库存 Key。
- **Try**：下单时 order-service 调 `POST /internal/stock/try`，Lua 一次完成校验、预扣、记录在途单 `stock:pending`，并用 `stock:tx:{orderId}` 做幂等和防悬挂。
- **Confirm**：订单落库后经**本地消息表 + MQ** 通知商户，异步扣减 MySQL，成功后清除在途记录。
- **Cancel**：Try 超时或订单事务失败时调用 Cancel；Try 还没到就先写取消标记（**空回滚**），之后迟到的 Try 被拒绝（**防悬挂**）。
- **兜底**：商户侧定时任务扫描超时在途单，回查订单是否存在，再决定确认或回补。
- 演进过程：最初用 Seata AT，排查出 AT 回滚与 MQ 回补同一行库存造成的脏写（全局事务 `RollbackFailed`、全局锁不释放），之后改为 Redis 预扣，最终收敛为商户自持的 TCC，并移除 Seata。

### 2. 派单与抢单

- **多单模式**：骑手同时最多持有 6 单，用骑手锁控制接单上限，订单锁隔离抢单与超时重派。
- 条件更新（只更新仍处于待抢单状态的任务）保证**一单一骑手**；远程调用放在事务之外，锁内只用短事务写库，事务提交后再释放锁。
- **超时扩圈重派**：派单消息走 TTL + 死信队列，超时后扩大半径（3 km → 5 km）重新推送；超过最大轮数则发派单失败消息，订单自动取消并退款、回补库存。

### 3. 秒杀

- 独立的秒杀商品表与订单表；Lua 一次完成时间校验、一人一单、扣减 Redis 库存、写入 Redis 侧待处理记录。
- 通过 RabbitMQ 异步创建订单，以唯一索引 `uk_goods_user` 做幂等；定时任务重发卡住的待处理记录，RabbitMQ 宕机恢复后可补单。

### 4. 缓存三灾

- 商户详情与商品列表采用 Cache Aside（更新数据库后删除缓存）。
- **穿透**：不存在的商户写入 2 分钟的空值标记。
- **击穿**：Redisson 互斥锁重建（`tryLock` 等待 0 秒，不阻塞 Tomcat 线程）+ 双重检查；抢不到锁短暂重试，超过次数直接查库降级。
- **雪崩**：TTL 加随机偏移。
- 商品列表缓存里的库存会滞后，返回前用 Redis 实时库存（一次 `HMGET`）覆盖。

### 5. 可靠消息

- 订单的所有外发消息都先写本地消息表 `t_local_message`，与业务数据同一事务提交，再由定时任务投递和重试。
- 生产者确认 + 消费幂等 + 失败死信兜底队列。

### 6. 服务治理

- **Sentinel**：网关按 `X-User-Id` 限流（下单 5/s、秒杀 2/s、抢单 3/s）和路由总 QPS；下单接口排队限流；Feign 慢调用 / 异常比例熔断降级。规则存放在 Nacos，修改后无需重启。
- **动态配置**：派单轮数、半径等业务参数放 Nacos，通过 `@ConfigurationProperties` 重新绑定实时生效。
- **优雅停机**：先从 Nacos 下线、等待调用方刷新实例缓存，再停止服务，滚动发布不丢请求。
- **服务间鉴权**：网关拦截 `/internal/**`，下游服务校验共享凭证 `X-Internal-Token`，防止伪造 `X-User-Id` 直连服务。

## 联调中排查出的真实问题

| 问题 | 原因 | 修复 |
| --- | --- | --- |
| 网关按用户限流完全不生效 | Sentinel 网关过滤器默认 order 是 `Integer.MIN_VALUE`，排在鉴权过滤器之前，限流时还读不到 `X-User-Id` | `spring.cloud.sentinel.scg.order: -50`，放到鉴权之后 |
| Seata 全局回滚失败、商品无法再下单 | MQ 回补库存的本地事务与 AT 扣减改同一行，回滚时镜像校验失败 | 先用 `@GlobalLock` 修复，后改为 TCC 并移除 Seata |
| Feign 超时变成两倍 | spring-rabbit 间接引入 spring-retry，LoadBalancer 默认对 GET 静默重试一次 | 在 order / dispatch 关闭 LoadBalancer 重试 |
| Nacos 上的 Sentinel 规则读出来是空 | 服务端 2.3.2 与客户端 3.0.3 对 `public` 命名空间的处理不一致 | 服务端升级到 3.0.3 |
| 前端分页组件不显示 | 全局 Long 转 String，`PageResult.total` 变成字符串 | 前端请求层统一转换 |

## 目录结构

```
├── delivery-common/        公共模块：core / web / cloud / mybatis / redis / mq（自动装配）
├── delivery-api/           各服务的 Feign 接口、DTO、错误码、降级
├── gateway-service/
├── user-service/
├── merchant-service/
├── order-service/
├── rider-service/
├── dispatch-service/
├── delivery-web/           前端（用户 / 商户 / 骑手三端，按角色路由）
├── sql/                    建库建表与增量脚本（按编号执行）
├── nacos-config/           放在 Nacos 的业务配置 + 推送脚本
├── sentinel-rules/         Sentinel 规则 + 推送脚本
└── docs/                   开发文档、接口文档
```

## 本地运行

**环境**：JDK 21、Maven 3.9+、MySQL 8、Redis 6+、RabbitMQ 3.12+、Nacos 3.0.x、Node 20+。

1. **初始化数据库**（`02_schema.sql` 会先 DROP 再建表）：

   ```bash
   mysql -uroot -p < sql/00_init_database.sql
   mysql -uroot -p < sql/02_schema.sql
   # 再按编号依次执行 03 ~ 09
   ```

2. **启动 Nacos**（单机模式），并推送业务配置与 Sentinel 规则：

   ```powershell
   powershell -ExecutionPolicy Bypass -File nacos-config\publish.ps1
   powershell -ExecutionPolicy Bypass -File sentinel-rules\publish.ps1
   ```

   Nacos 3.x 控制台默认端口 8080 与网关冲突，需在 `conf/application.properties` 中修改 `nacos.console.port`。

3. **编译并启动后端**，顺序为 user → merchant → order → rider → dispatch → gateway：

   ```bash
   mvn -DskipTests clean install
   ```

4. **启动前端**（开发服务器 5173 端口，代理到网关 8080）：

   ```bash
   cd delivery-web
   npm install
   npm run dev
   ```

所有连接参数都有本地默认值，可用环境变量覆盖：

| 变量 | 默认值 |
| --- | --- |
| `NACOS_ADDR` | `127.0.0.1:8848` |
| `MYSQL_HOST` / `MYSQL_USERNAME` / `MYSQL_PASSWORD` | `127.0.0.1` / `root` / `1234` |
| `REDIS_HOST` | `127.0.0.1` |
| `RABBITMQ_HOST` / `RABBITMQ_USERNAME` / `RABBITMQ_PASSWORD` | `127.0.0.1` / `guest` / `guest` |
| `JWT_SECRET` | 开发用密钥（**生产必须覆盖**） |
| `INTERNAL_TOKEN` | 开发用服务间凭证（**生产必须覆盖**） |

启动后，Swagger UI 通过网关聚合访问：`http://localhost:8080/swagger-ui.html`。

## 文档

- [开发文档](docs/开发文档.md)：架构、状态机、库存 / 消息 / 一致性设计、Sentinel 规则、踩坑记录
- [接口文档](docs/接口文档.md)：全部对外接口与内部接口

## 已知限制与后续计划

- 支付为模拟支付，配送费固定，暂无售后与结算。
- 秒杀库存与普通商品库存分开记账，同一实物可能被两边各卖一次；计划复用库存 Try 接口，从商品库存中预留活动额度。
- 尚未提供 Docker Compose 一键部署与仓库内自动化测试；链路追踪（SkyWalking）与监控（Prometheus + Grafana）待接入。
