# PawMate 爪伴

**宠物医疗预约与号源管理平台** · 项目整理与维护：小zun

## 源码下载

[下载完整整理版源码](PawMate-source.zip)，解压后按照本文运行。

## 项目背景

养宠用户往往需要在多个渠道查询附近医院、医生与可预约时段，热门专家号还会出现集中预约、重复提交与库存竞争。PawMate 将医院发现、宠物档案、排班预约与就诊记录整合至统一工作台，探索高并发号源管理和 AI 助手查询能力。系统使用虚构演示数据，不对接真实诊疗或支付。

## 核心功能

- 医院检索：Redis GEO 附近查询，详情缓存、空值处理、随机 TTL 与 Redisson 互斥重建。
- 普通挂号：事务、排班行锁、条件扣减与唯一约束，宠物归属校验及幂等取消。
- 专家号：Lua 原子预扣和去重，Redis Stream 异步受理，独立事务落库、ACK 和 Pending 接管。
- 缓存一致性：数据库更新后缓存失效，事件表及定时任务处理删除失败。
- MCP 查询：独立 Java SDK 服务通过 stdio 提供医院、医生和可用时段三个只读工具。

## 系统架构

```mermaid
flowchart TD
  U["宠物主人 / 医生 / 管理员"] --> W["Web 工作台"]
  AI["AI 客户端"] --> MCP["MCP Server"]
  W --> API["Spring Boot REST API"]
  MCP --> API
  API --> S["Service / MyBatis-Plus"]
  S --> DB["MySQL 或 H2"]
  S --> R["Redis / Redisson"]
  R --> Q["Redis Stream 消费者"]
  Q --> DB
  DB --> C["缓存事件补偿任务"]
  C --> R
```

## 快速开始

需要 JDK 17、Maven 3.6+、Redis 6.2+。本地 demo 使用 H2 文件数据库，Redis 仍需实际服务。

```powershell
# 在单独的终端启动仅监听本机的 Redis（示例端口）
redis-server --bind 127.0.0.1 --port 16379
```

```powershell
$env:SPRING_PROFILES_ACTIVE = 'demo'
$env:REDIS_PORT = '16379'
$env:SERVER_PORT = '18081'
mvn -DskipTests package
java -jar target/pet-care-platform-1.0.0.jar
```

访问 http://127.0.0.1:18081/。演示验证码不会发送短信，演示账号 13800000002 为普通宠物主人。正式环境应使用 MySQL、独立 Redis、真实认证及业务数据。

MySQL 配置：执行 src/main/resources/db/petcare-schema.sql，设置 SPRING_PROFILES_ACTIVE=mysql、DB_URL、DB_USERNAME、DB_PASSWORD、REDIS_HOST、REDIS_PORT 和 REDIS_PASSWORD。密钥只通过环境变量注入。

## 源码导航

| 路径 | 职责 |
|---|---|
| src/main/java/com/hmdp/controller | REST API |
| src/main/java/com/hmdp/service/impl | 医院、预约、订单、角色与业务逻辑 |
| src/main/java/com/hmdp/mapper、entity | 持久化映射 |
| src/main/resources/db、mapper | 数据库脚本、SQL |
| src/main/resources/*.lua | 原子校验与预扣 |
| src/main/resources/static | Web 工作台 |
| tools/pawmate-mcp | 独立 MCP Server |
| tools/pawmate-benchmark | 本地压测与一致性脚本 |
| src/test | 集成及队列测试 |

## 测试与指标

集成测试使用独立 Redis 的 16379 端口与 DB 15，测试会清空该测试库，严禁连接生产 Redis。执行 mvn test。现有历史压测记录和本次验证边界详见 [验证说明](VALIDATION.md)。

运行截图待可用 Redis 环境下启动服务后补充。

## 来源与使用

在获准公开的黑马点评衍生代码基础上改造宠物医疗业务，保留 com.hmdp 包名和原有来源信息。维护者小zun。未附通用开源许可证，第三方依赖及原代码仍遵循各自授权。