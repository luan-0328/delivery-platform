# 社区便利店即时配送

顾客在附近的便利店买东西，店家接单后，附近的骑手可以抢单、取货和送达。前端有顾客、商户和骑手三个入口，支付走模拟流程。

## 从哪看代码

- **下单和库存**：订单服务先向商户服务申请库存预扣。商户用 Lua 校验整单库存并写在途记录。订单和扣减消息同事务提交，商户收到消息后再扣 MySQL。预扣超时会尝试取消；库存定时任务也会回查订单，处理遗留的预扣。[下单入口](order-service/src/main/java/com/delivery/order/service/impl/OrderServiceImpl.java) · [库存实现](merchant-service/src/main/java/com/delivery/merchant/service/impl/StockServiceImpl.java)
- **派单和抢单**：商户接单后，调度服务用 Redis GEO 查询附近骑手。首轮半径 3 公里，超时扩大到 5 公里。骑手锁串行化同一骑手的接单请求，订单锁协调抢单和超时重派，订单服务用条件更新确认最终归属。[派单实现](dispatch-service/src/main/java/com/delivery/dispatch/service/impl/DispatchServiceImpl.java)
- **本地消息表**：订单和派单服务在本地事务里记录待发消息，提交后立即投递，失败后按退避时间重发。消费端用条件更新、唯一索引或库存流水处理重复投递。[订单消息投递](order-service/src/main/java/com/delivery/order/support/LocalMessageSender.java)

## 本地运行

依赖 JDK 21、Maven 3.9+、MySQL 8、Redis 6+、RabbitMQ 3.12+、Nacos 3.0.3 和 Node.js（20.19+ 的 20.x，或 22.12+）。后端用 Spring Boot 和 Spring Cloud Alibaba，前端用 Vue 3。

1. 在 MySQL 客户端执行以下脚本。`02_schema.sql` 会重建项目表，请在空库或可重建的开发库执行。`03` 至 `06` 是旧库的增量脚本。

   ```sql
   SOURCE sql/00_init_database.sql;
   SOURCE sql/02_schema.sql;
   SOURCE sql/07_seckill.sql;
   ```

2. 单机启动 Nacos。把 Nacos 控制台端口 `nacos.console.port` 改为 `8090` 等空闲端口，给网关留出 `8080`。本机 Nacos 管理接口具备发布权限时，在仓库根目录推送配置和 Sentinel 规则。

   ```powershell
   powershell -ExecutionPolicy Bypass -File nacos-config/publish.ps1
   powershell -ExecutionPolicy Bypass -File sentinel-rules/publish.ps1
   ```

3. 运行 `mvn clean package`。在独立终端启动以下 JAR。默认连接本机的中间件，连接地址和凭据可以在各服务的 `application.yml` 中查看。

   | 服务 | 端口 | 启动命令 |
   | --- | --- | --- |
   | 用户 | 8081 | `java -jar user-service/target/user-service.jar` |
   | 商户 | 8082 | `java -jar merchant-service/target/merchant-service.jar` |
   | 订单 | 8083 | `java -jar order-service/target/order-service.jar` |
   | 骑手 | 8084 | `java -jar rider-service/target/rider-service.jar` |
   | 调度 | 8085 | `java -jar dispatch-service/target/dispatch-service.jar` |
   | 网关 | 8080 | `java -jar gateway-service/target/gateway-service.jar` |

4. 启动前端。

   ```bash
   cd delivery-web
   npm ci
   npm run dev
   ```

   [前端](http://localhost:5173) · [Swagger](http://localhost:8080/swagger-ui.html) · [接口文档](docs/接口文档.md)

## 联调记录

- 早期使用 Seata AT。库存扣减和 MQ 回补修改了同一行，AT 回滚时镜像校验失败。后来把预扣、落库和回补收回到商户服务，移除了 Seata。
- 网关按用户限流起初读不到身份头。将 Sentinel 网关过滤器顺序改为 `-50`，使它在鉴权注入 `X-User-Id` 之后执行。
- Feign 的 GET 请求曾在负载均衡层自动重试，超时时间被拉长。订单和派单服务关闭了这层重试。

## 当前范围

配送费固定，支付和退款为模拟操作。秒杀与普通商品独立记库存，同一实物在两个入口售卖时还需要统一分配库存。仓库目前没有一键部署脚本或自动化测试。
