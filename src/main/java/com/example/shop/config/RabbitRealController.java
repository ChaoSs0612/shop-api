package com.example.shop.config;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import java.util.concurrent.atomic.*;

@Component
@ConditionalOnProperty(name="shop.rabbit.enabled", havingValue="true")
class RabbitRealConsumer {
  final AtomicReference<String> last=new AtomicReference<>();
  final AtomicInteger count=new AtomicInteger();
  @RabbitListener(queues=RabbitRealConfig.QUEUE)
  public void onMessage(String msg){ last.set(msg); count.incrementAndGet(); }
}

@RestController
@RequestMapping("/api/mq/real")
@ConditionalOnProperty(name="shop.rabbit.enabled", havingValue="true")
public class RabbitRealController {
  private final RabbitTemplate template; private final RabbitRealConsumer consumer;
  public RabbitRealController(RabbitTemplate t, RabbitRealConsumer c){template=t;consumer=c;}
  @PostMapping("/publish")
  public Map<String,Object> publish(@RequestBody Map<String,String> body){
    String payload=body==null?null:body.get("payload"); if(payload==null) payload="hello";
    if(payload.length()>1000) payload=payload.substring(0,1000);
    template.convertAndSend(RabbitRealConfig.QUEUE,payload);
    return Map.of("sent",true,"queue",RabbitRealConfig.QUEUE,"payload",payload);
  }
  @GetMapping("/last")
  public Map<String,Object> last(){
    return Map.of("last",String.valueOf(consumer.last.get()),"count",consumer.count.get());
  }
}
