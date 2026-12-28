package com.example.shop.config;
import org.springframework.amqp.core.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;

/** 真RabbitMQ练习: shop.rabbit.enabled=true时启用, 默认关闭不影响测试 */
@Configuration
@ConditionalOnProperty(name="shop.rabbit.enabled", havingValue="true")
public class RabbitRealConfig {
  public static final String QUEUE="shop.orders.real";
  @Bean Queue realQueue(){ return QueueBuilder.durable(QUEUE).build(); }
}
