# 验证说明

## 本地环境

历史压力测试使用单机 MySQL 和 Redis。下表保留当时的数据，当前公开版本尚未重新验证这些结果。请求总数没有时间分母，不能据此推算 QPS 或生产容量。

| 测试 | 负载 | 历史观察 |
| --- | --- | --- |
| 专家号竞争 | 3 轮，每轮 1,000 次请求竞争 100 个号 | 每轮落库 100 笔 |
| 重复提交 | 3 轮，每轮 100 只宠物，每只提交 10 次 | 每轮落库 100 笔 |
| 上述两项合计 | 6 轮 | 600 笔有效预约，无重复记录，结束时 Pending 为零 |
| 热点重建 | 50 路并发，重复 5 轮 | 直接查询访问数据库 50 次，互斥重建访问 1 次 |
| 缓存修复 | 5 轮模拟删除失败 | 解除故障后均恢复 |

## 集成测试

Java 17 下的历史检查完成了 Maven 离线编译及跳过测试的 JAR 打包。因独立 Redis 实例未能启动，26 项集成测试未完成。

> 测试使用内存 H2 和 `127.0.0.1:16379` 的 Redis DB 15，初始化时会清空测试库。必须使用专用的隔离实例。

在仓库根目录运行 `mvn test`，或只运行 `mvn "-Dtest=PawMateIntegrationTest" test`。MySQL 压测需要另配独立数据库。

| 场景 | [测试方法](../src/test/java/com/hmdp/PawMateIntegrationTest.java) |
| --- | --- |
| 集中申请专家号 | `expertConcurrentRequestsCannotOversell` |
| 消费者退出后由其他消费者接管 | `expertPendingFromStoppedConsumerIsClaimed` |
| 取消后重新预约，再次扫描归还任务 | `expertCancellationAndOldReplayDoNotReleaseNewOccupant` |

建议进一步覆盖旧事件真正重放的场景。在测试中模拟 Redis 已回补，但数据库未写入完成标记，再预约并重扫。分别断言新请求仍占位、可售库存不变、旧事件最终完成。
