# PawMate 爪伴

PawMate 支持宠物主人查找医院、选择医生、预约门诊和取消挂号，医生可以管理排班与接诊记录。同一位主人可以给不同宠物预约，同一只宠物在同一排班只能保留一条有效预约。

[运行演示](#运行演示) · [预约流程](#预约流程) · [压测记录与测试条件](docs/VALIDATION.md) · [MCP 查询工具](tools/pawmate-mcp/README.md)

| 查找医院 | 选择排班 | 查看预约 |
| --- | --- | --- |
| ![查找医院](docs/pawmate-hospital-search.png) | ![填写预约信息](docs/pawmate-appointment-form.png) | ![已确认的预约](docs/pawmate-appointment-confirmed.png) |

## 预约流程

普通门诊由数据库事务完成挂号。服务锁定排班行，检查宠物归属和已有预约，再扣减剩余名额、写入预约。专家号集中放号时，大量请求会竞争同一行。系统先用 Redis 筛掉重复请求和无库存请求，将通过校验的请求放入队列，前端凭请求号查询最终结果。

```mermaid
sequenceDiagram
    participant U as 预约页面
    participant A as 专家号接口
    participant R as Redis
    participant W as 消费者
    participant D as 数据库
    U->>A: 提交宠物与排班
    A->>R: Lua 校验时间、占位和余量
    alt 受理
        R->>R: 写 Stream、扣余量、记录占位和 PENDING
        A-->>U: 返回请求号
        W->>R: 读取 Stream
        W->>D: 按请求号查重，事务扣减并写预约
        D-->>W: 提交成功
        W->>R: 更新确认状态并 ACK
        U->>A: 查询预约结果
    else 名额不足或已占位
        A-->>U: 返回未受理原因
    end
```

### 取消后又预约，迟到的消息会释放新名额吗？

假设同一只宠物先取消预约 A，又在相同排班约了 B。归还事件需要同时回答两个问题。

1. 这条事件处理过吗？事件 ID 防止同一笔回补反复增加库存。
2. 当前占位还属于 A 吗？如果已换成 B，旧事件不得清除新占位。只有占位匹配且仍在放号时间内，才增加 Redis 可售余量。

取消时，数据库在同一事务里修改预约、恢复余量并记录归还事件。后台任务用 Lua 处理 Redis，再标记事件完成。实现见 [取消登记](src/main/java/com/hmdp/service/impl/AppointmentServiceImpl.java) 和 [returnSlots](src/main/java/com/hmdp/service/impl/ExpertBookingServiceImpl.java)。

| 想了解的问题 | 代码入口 |
| --- | --- |
| 如何拦截重复预约和超卖 | [预扣脚本](src/main/resources/expert-book.lua) · [库存条件更新](src/main/resources/mapper/ScheduleMapper.xml) |
| 消费者提交后、确认消息前退出怎么办 | [待确认消息接管](src/main/java/com/hmdp/service/impl/ExpertBookingServiceImpl.java) · [事务写入](src/main/java/com/hmdp/service/impl/ExpertBookingWriterImpl.java) |
| 热门医院详情如何减少回源 | [缓存与过滤器](src/main/java/com/hmdp/utils/ShopCache.java) · [失效重试](src/main/java/com/hmdp/config/CacheRepairWorker.java) |
| 哪些并发场景有测试 | [预约集成测试](src/test/java/com/hmdp/PawMateIntegrationTest.java) · [压测工具](tools/pawmate-benchmark/) |

## 运行演示

准备 JDK 17、Maven 3.6+ 和独立的 Redis 6.2+。演示使用 H2 文件数据库和虚构数据，不接入真实诊疗或支付。

在一个终端启动专用 Redis 实例。

```shell
redis-server --bind 127.0.0.1 --port 16379
```

在仓库根目录打开另一个 PowerShell 终端。

```powershell
$env:SPRING_PROFILES_ACTIVE = 'demo'
$env:REDIS_HOST = '127.0.0.1'
$env:REDIS_PORT = '16379'
$env:SERVER_PORT = '18081'
mvn -DskipTests package
java -jar target/pet-care-platform-1.0.0.jar
```

打开 <http://127.0.0.1:18081/>，使用演示账号 `13800000002`。页面显示验证码，不发送短信。可先创建宠物档案，再选择医院、医生与时段，最后到预约列表查看或取消。

使用 MySQL 时，在独立数据库执行 [初始化脚本](src/main/resources/db/petcare-schema.sql)，将 `SPRING_PROFILES_ACTIVE` 设为 `mysql`，配置 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`、`REDIS_HOST`、`REDIS_PORT` 和 `REDIS_PASSWORD`。启动时由 [PawMateMigration](src/main/java/com/hmdp/config/PawMateMigration.java) 执行版本迁移。

> **测试会清空 Redis 测试库。** 执行 `mvn test` 前确认 `127.0.0.1:16379` 是独立测试实例，DB 15 不含需要保留的数据。见 [验证说明](docs/VALIDATION.md)。

[代码来源与使用说明](NOTICE.md)
