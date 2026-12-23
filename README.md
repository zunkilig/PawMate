# PawMate 爪伴

**宠物医疗预约与号源管理平台** · 项目整理与维护：小zun

## 项目背景

养宠用户往往需要在多个渠道查询附近医院、医生与可预约时段，热门专家号还会出现集中预约、重复提交与库存竞争。PawMate 将医院发现、宠物档案、排班预约与就诊记录整合至统一工作台，探索高并发号源管理与 AI 助手查询能力。系统使用虚构演示数据，不提供真实诊疗或支付服务。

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

## 技术栈

Java 17、Spring Boot、MyBatis-Plus、MySQL、Redis、Redisson、Lua、MCP Java SDK。

## 验证与运行

本地 Maven 编译与 JAR 打包成功。原有单机压测记录包含专家号竞争、异步落库及热点缓存重建。本整理版本的集成测试因独立 Redis 无法启动而待重新验证，源码和运行截图待上传。

## 来源与使用

在获准公开的黑马点评衍生代码基础上改造宠物医疗业务，保留原有来源信息。维护者小zun。未附通用开源许可证，第三方依赖及原代码仍遵循各自授权。
