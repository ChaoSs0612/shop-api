# shop-api（练习项目 / 个人技术样品）

> **诚实标注**：这是个人练习项目，用于训练和展示后端开发能力，**不代表真实客户项目、没有真实用户和真实交易**。部分功能为单机/模拟实现，局限见文末。

一个电商后端练习项目：商品、订单、库存、支付回调、缓存、消息队列、微服务拆分，从单体一路练到真数据库、真 Redis、真 RabbitMQ。

## 技术栈

- Java 17、Spring Boot 3.2.0、Maven
- MyBatis-Plus 3.5.5
- 数据库：H2 文件库（默认，免安装）/ MariaDB 11.4.5（MySQL 协议兼容，`mysql` profile）
- 缓存：本机 Map（默认）/ 真 Redis 5.0.14.1（`mysql` profile，StringRedisTemplate）
- 消息队列：模拟队列 + 真 RabbitMQ 4.0.5（Erlang OTP 27.2，`shop.rabbit.enabled=true` 启用）
- 接口文档：springdoc-openapi 2.3.0（Swagger）
- 监控：Spring Boot Actuator
- 前端：原生 HTML 页 + Vue 3.5.13 CDN 单页
- 部署文件：Dockerfile（多阶段构建、非 root 运行）、docker-compose.yml、K8s 清单（k8s/shop-api.yaml）、GitHub Actions CI

## 功能

### 核心业务
- 商品 CRUD、分页查询（关键词模糊搜索、页大小钳制 100）
- 订单创建：事务内乐观锁扣库存（`version + stock>=qty` 条件更新，冲突重试 10 次），库存不足 409 且回滚不产生订单
- 订单分页/详情查询
- 商品详情缓存（TTL 30 秒），写操作在事务提交后失效缓存
- 支付回调：HMAC 验签 + 金额校验 + 交易号幂等重放 + 订单流转 PAID，坏签名 401

### 进阶练习（18 项）
性能压测（200 请求并发 20，p95=8ms）、MQ 重试死信重放、微服务拆分骨架、CI、日志监控（Actuator + /api/monitor/stats）、数据迁移（schema_migrations + V2 加列幂等）、多环境配置（dev/prod）、Swagger、RBAC（X-Role 过滤器，越权 403）、文件存储（哈希命名、路径穿越防护、5MB 限）、定时任务集群锁（shedlock 表 DB 锁）、灰度分桶（SHA256 稳定分桶）、备份恢复（JSON 导出/导入，ADMIN）、ES 模拟（倒排索引词频打分）、网关限流（令牌桶 5 次/秒，超限 429）、配置中心模拟（版本号递增）、链路追踪（traceparent 透传 + MDC 日志）。

### 真版验证（真装真跑）
- 真 MariaDB：建商品、下单扣库存、订单落库，数据库里查到行
- 真 Redis：缓存键 `shop:product:{id}` 内容与 TTL 30 秒实测
- 真 RabbitMQ：`POST /api/mq/real/publish` 发队列，`@RabbitListener` 消费，`GET /api/mq/real/last` 实测收到消息
- 微服务真启动：product-service（8081）与 order-service（8082）两个 jar 独立启动，order 调 product 接口互调成功
- 前端联调：`static/index.html` 与 `static/vue.html` 商品列表/新增/下单

## 启动

环境：JDK 17、Maven 3.9+。

```bash
# 默认模式（H2 文件库 + 本机缓存，免装数据库）
mvn spring-boot:run
# 打开 http://127.0.0.1:8080 ，Vue 页 http://127.0.0.1:8080/vue.html
# Swagger: http://127.0.0.1:8080/swagger-ui.html

# 真库模式（需本地 MariaDB/MySQL 3306 + Redis 6379，库名 shop）
mvn spring-boot:run -Dspring-boot.run.profiles=mysql

# 真 RabbitMQ（需本地 RabbitMQ 5672）
mvn spring-boot:run -Dspring-boot.run.arguments=--shop.rabbit.enabled=true
```

Docker（文件已备好，本机未装 Docker、未实跑容器）：

```bash
docker compose up --build   # mysql:8.4 + redis:7-alpine + app，带健康检查
```

## 测试结果

在 Windows 电脑实跑 `mvn clean test`：**28 个测试 0 失败，BUILD SUCCESS**。

覆盖：商品 CRUD+分页、订单扣库存事务、库存不足拒绝回滚、**30 线程并发抢 10 件库存恰好 10 成功不超卖**、HTTP 全流程、前端页面、18 项进阶逐项、真版 4 项。另有真库/真 Redis/真 RabbitMQ/微服务互调的接口实测记录。

## 已知局限（练习项目，如实标注）

- 支付幂等、模拟 MQ、配置中心、ES 为内存单机版，重启丢失、不跨实例
- Docker 与 K8s 只写了文件并校验语法，未实跑容器/集群
- 本地开发配置含默认弱密码、端口暴露，生产需改环境变量注入
- RabbitMQ 发布无确认/死信配置，publish 接口无鉴权限流（练习范围）
- H2 与 MySQL 隔离级别差异：换 MySQL 时 REPEATABLE_READ 下同事务重试读旧快照需注意
