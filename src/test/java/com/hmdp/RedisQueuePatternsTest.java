package com.hmdp;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/** List和PubSub学习示例；主业务Stream的ACK及恢复在PetCareIntegrationTest验证。 */
class RedisQueuePatternsTest {
  @Test
  void listQueueAndPubSub() throws Exception {
    var factory = new LettuceConnectionFactory("127.0.0.1", 16379);
    factory.setDatabase(14);
    factory.afterPropertiesSet();
    var redis = new StringRedisTemplate(factory);
    String key = "petcare:queue-lab:" + UUID.randomUUID(), topic = key + ":notice";
    var listener = new RedisMessageListenerContainer();
    listener.setConnectionFactory(factory);
    CountDownLatch delivered = new CountDownLatch(1);
    listener.addMessageListener(
        (message, pattern) -> {
          if ("预约通知".equals(new String(message.getBody(), StandardCharsets.UTF_8)))
            delivered.countDown();
        },
        new ChannelTopic(topic));
    try {
      redis.opsForList().leftPush(key, "first");
      redis.opsForList().leftPush(key, "second");
      assertEquals("first", redis.opsForList().rightPop(key));
      assertEquals("second", redis.opsForList().rightPop(key));
      listener.afterPropertiesSet();
      listener.start();
      redis.convertAndSend(topic, "预约通知");
      assertTrue(delivered.await(3, TimeUnit.SECONDS));
    } finally {
      listener.stop();
      listener.destroy();
      redis.delete(key);
      factory.destroy();
    }
  }
}
