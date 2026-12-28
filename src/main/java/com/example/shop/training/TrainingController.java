package com.example.shop.training;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException; import java.util.*;
@RestController @RequestMapping("/api") @Tag(name="training",description="18项练习接口")
public class TrainingController {
  private final TrainingService s;
  public TrainingController(TrainingService s){this.s=s;}
  public record PayReq(long orderId,String txnId,long amountCents,String sign){}
  @Operation(summary="1支付回调") @PostMapping("/pay/callback")
  public Map<String,Object> pay(@RequestBody PayReq r){return s.payCallback(r.orderId(),r.txnId(),r.amountCents(),r.sign());}
  @Operation(summary="2压测ping") @GetMapping("/perf/ping")
  public Map<String,Object> ping(){return Map.of("pong",true,"ts",System.currentTimeMillis());}
  public record MqReq(String payload,int failTimes){}
  @Operation(summary="3MQ发送(模拟Rabbit)") @PostMapping("/mq/send")
  public Object mqSend(@RequestBody MqReq r){return s.mqSend(r.payload(),r.failTimes());}
  @GetMapping("/mq/dlq") public Object mqDlq(){return s.mqDlq();}
  @PostMapping("/mq/dlq/{id}/replay") public Object mqReplay(@PathVariable String id){return s.mqReplay(id);}
  @Operation(summary="4微服务拆分信息") @GetMapping("/micro/info")
  public Map<String,Object> micro(){return Map.of("services",List.of("product-service:8081","order-service:8082","gateway:8080"),
    "note","拆分骨架在microservices/目录, 本体为单体练习版");}
  @Operation(summary="6监控统计") @GetMapping("/monitor/stats")
  public Map<String,Object> stats(){return s.monitorStats();}
  @Operation(summary="7数据迁移") @PostMapping("/admin/migrate")
  public Map<String,Object> migrate(){return s.migrate();}
  @Operation(summary="8多环境") @GetMapping("/env")
  public Map<String,Object> env(){return s.envInfo();}
  @Operation(summary="10RBAC管理员") @GetMapping("/admin/panel")
  public Map<String,Object> adminPanel(){return Map.of("panel","admin");}
  @GetMapping("/user/profile") public Map<String,Object> profile(){return Map.of("profile","user");}
  @Operation(summary="11文件上传") @PostMapping("/files")
  public Map<String,Object> upload(@RequestParam MultipartFile file) throws IOException {return s.storeFile(file);}
  @GetMapping("/files/{name}") public ResponseEntity<byte[]> download(@PathVariable String name) throws IOException {
    return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM).body(s.readFile(name));
  }
  @Operation(summary="12定时集群触发") @PostMapping("/admin/scheduled/run")
  public Map<String,Object> scheduled(@RequestParam(defaultValue="node-a") String node){
    return Map.of("node",node,"acquired",s.tryScheduledRun(node),"runs",s.scheduledRuns.get());
  }
  @Operation(summary="13灰度检查") @GetMapping("/gray/check")
  public Map<String,Object> gray(@RequestParam String userId,@RequestParam(defaultValue="10") int percent){
    return s.grayCheck(userId,percent);
  }
  @Operation(summary="14备份") @GetMapping("/admin/backup")
  public Map<String,Object> backup(){return s.backup();}
  public record RestoreReq(List<Map<String,Object>> products){}
  @PostMapping("/admin/backup/restore")
  public Map<String,Object> restore(@RequestBody RestoreReq r){return s.restore(r.products());}
  public record DocReq(String id,String text){}
  @Operation(summary="15ES模拟索引") @PostMapping("/search/index")
  public Map<String,Object> index(@RequestBody DocReq r){s.indexDoc(r.id(),r.text());return Map.of("indexed",r.id());}
  @GetMapping("/search") public Object search(@RequestParam String q){return s.search(q);}
  @Operation(summary="16网关限流演示") @GetMapping("/gateway/demo")
  public Map<String,Object> gateway(){return Map.of("ok",true);}
  @Operation(summary="17配置中心") @GetMapping("/config/{key}")
  public Map<String,Object> getConfig(@PathVariable String key){return s.getConfig(key);}
  public record ConfigReq(String value){}
  @PutMapping("/admin/config/{key}")
  public Map<String,Object> putConfig(@PathVariable String key,@RequestBody ConfigReq r){return s.putConfig(key,r.value());}
  @Operation(summary="18链路追踪回显") @GetMapping("/trace")
  public Map<String,Object> trace(@RequestHeader(value="X-Trace-Id",required=false) String tid){
    return Map.of("traceId",tid==null?"":tid);
  }
}
