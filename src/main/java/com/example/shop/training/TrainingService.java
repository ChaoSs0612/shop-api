package com.example.shop.training;
import com.example.shop.entity.*;
import com.example.shop.mapper.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import javax.crypto.Mac; import javax.crypto.spec.SecretKeySpec;
import java.io.*; import java.nio.charset.StandardCharsets; import java.nio.file.*;
import java.security.MessageDigest; import java.util.*; import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
@Service
public class TrainingService {
  private final ProductMapper products; private final OrderMapper orders;
  private final JdbcTemplate jdbc; private final Environment env;
  @Value("${shop.pay.secret:changeme}") String paySecret;
  @Value("${shop.file.dir:./data/files}") String fileDir;
  public TrainingService(ProductMapper p,OrderMapper o,JdbcTemplate j,Environment e){products=p;orders=o;jdbc=j;env=e;}

  // 1 支付回调: HMAC验签+金额校验+txn幂等+状态流转
  private final Set<String> paidTxns=ConcurrentHashMap.newKeySet();
  public static String hmac(String secret,String data){
    try{ Mac m=Mac.getInstance("HmacSHA256"); m.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
      return HexFormat.of().formatHex(m.doFinal(data.getBytes(StandardCharsets.UTF_8))); }catch(Exception e){throw new RuntimeException(e);}
  }
  @Transactional public Map<String,Object> payCallback(long orderId,String txnId,long amountCents,String sign){
    String expect=hmac(paySecret,orderId+"."+txnId+"."+amountCents);
    if(sign==null||!MessageDigest.isEqual(expect.getBytes(),sign.toLowerCase().getBytes()))
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"bad sign");
    ShopOrder o=orders.selectById(orderId);
    if(o==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"order not found");
    if(o.totalCents!=amountCents) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"amount mismatch");
    if(!paidTxns.add(txnId)) return Map.of("orderId",orderId,"status",o.status,"replayed",true);
    if(!"PAID".equals(o.status)){ o.status="PAID"; orders.updateById(o); }
    return Map.of("orderId",orderId,"status","PAID","replayed",false);
  }

  // 3 MQ模拟(RabbitMQ需Erlang未装): 队列+重试3次+死信+重放
  public record MqMsg(String id,String payload,int failTimes,int attempts,String status){}
  private final Map<String,MqMsg> mq=new ConcurrentHashMap<>();
  public MqMsg mqSend(String payload,int failTimes){
    String id=UUID.randomUUID().toString();
    MqMsg m=consume(new MqMsg(id,payload,failTimes,0,"PENDING")); mq.put(id,m); return m;
  }
  private MqMsg consume(MqMsg m){
    int attempts=0;
    while(attempts<3){ attempts++; if(attempts>m.failTimes()) return new MqMsg(m.id(),m.payload(),m.failTimes(),attempts,"DONE"); }
    return new MqMsg(m.id(),m.payload(),m.failTimes(),attempts,"DLQ");
  }
  public List<MqMsg> mqDlq(){ return mq.values().stream().filter(m->"DLQ".equals(m.status())).toList(); }
  public MqMsg mqReplay(String id){
    MqMsg m=mq.get(id); if(m==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"msg not found");
    MqMsg r=consume(new MqMsg(id,m.payload(),0,0,"PENDING")); mq.put(id,r); return r;
  }

  // 6 监控统计
  public static final AtomicLong reqCount=new AtomicLong(); public static final AtomicLong reqErrors=new AtomicLong();
  public static final AtomicLong totalMs=new AtomicLong();
  public Map<String,Object> monitorStats(){
    long c=reqCount.get();
    return Map.of("requests",c,"errors",reqErrors.get(),"avgMs",c==0?0:totalMs.get()/c);
  }

  // 7 数据迁移: schema_migrations记录+V2加category列, 幂等
  public synchronized Map<String,Object> migrate(){
    jdbc.execute("CREATE TABLE IF NOT EXISTS schema_migrations (version VARCHAR(20) PRIMARY KEY, applied_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
    Integer done=jdbc.queryForObject("SELECT COUNT(*) FROM schema_migrations WHERE version='V2'",Integer.class);
    if(done!=null&&done>0) return Map.of("version","V2","applied",false);
    try{ jdbc.execute("ALTER TABLE product ADD COLUMN category VARCHAR(50) DEFAULT 'general'"); }
    catch(Exception ignored){ /* 列已存在 */ }
    jdbc.update("INSERT INTO schema_migrations(version) VALUES('V2')");
    return Map.of("version","V2","applied",true);
  }

  // 8 多环境
  public Map<String,Object> envInfo(){
    String[] p=env.getActiveProfiles();
    return Map.of("profiles",p.length==0?List.of("default"):List.of(p),
      "appName",env.getProperty("spring.application.name","shop-api"));
  }

  // 11 文件存储: 哈希命名+穿越防护
  public Map<String,Object> storeFile(MultipartFile f) throws IOException {
    String name=f.getOriginalFilename()==null?"file":Path.of(f.getOriginalFilename()).getFileName().toString();
    if(name.contains("..")||f.getSize()>5*1024*1024) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"bad file");
    byte[] bytes=f.getBytes();
    String hash=HexFormat.of().formatHex(sha256(bytes)).substring(0,16);
    String stored=hash+"-"+name;
    Path dir=Path.of(fileDir).toAbsolutePath().normalize(); Files.createDirectories(dir);
    Path target=dir.resolve(stored).normalize();
    if(!target.startsWith(dir)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"path traversal");
    Files.write(target,bytes);
    return Map.of("storedName",stored,"size",bytes.length,"sha256",HexFormat.of().formatHex(sha256(bytes)));
  }
  public byte[] readFile(String storedName) throws IOException {
    Path dir=Path.of(fileDir).toAbsolutePath().normalize();
    Path target=dir.resolve(Path.of(storedName).getFileName().toString()).normalize();
    if(!target.startsWith(dir)||!Files.exists(target)) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"file not found");
    return Files.readAllBytes(target);
  }
  private byte[] sha256(byte[] b){ try{return MessageDigest.getInstance("SHA-256").digest(b);}catch(Exception e){throw new RuntimeException(e);} }

  // 12 定时集群: DB锁(shedlock模拟)只允许一个节点执行
  public static final AtomicInteger scheduledRuns=new AtomicInteger();
  public synchronized boolean tryScheduledRun(String nodeId){
    jdbc.execute("CREATE TABLE IF NOT EXISTS shedlock (name VARCHAR(50) PRIMARY KEY, lock_until BIGINT, locked_by VARCHAR(50))");
    long now=System.currentTimeMillis();
    int updated=jdbc.update("UPDATE shedlock SET lock_until=?,locked_by=? WHERE name='cleanup' AND lock_until<?",now+60000,nodeId,now);
    if(updated==0){
      try{ jdbc.update("INSERT INTO shedlock(name,lock_until,locked_by) VALUES('cleanup',?,?)",now+60000,nodeId); }
      catch(Exception e){ return false; }
    }
    scheduledRuns.incrementAndGet(); return true;
  }
  @Scheduled(fixedDelay=3600000,initialDelay=3600000)
  public void scheduledCleanup(){ tryScheduledRun("node-"+ProcessHandle.current().pid()); }

  // 13 灰度: userId哈希分桶
  public Map<String,Object> grayCheck(String userId,int percent){
    int bucket=Math.floorMod(java.nio.ByteBuffer.wrap(sha256(userId.getBytes(StandardCharsets.UTF_8))).getInt(),100);
    return Map.of("userId",userId,"bucket",bucket,"gray",bucket<percent,"version",bucket<percent?"v2":"v1");
  }

  // 14 备份恢复
  public Map<String,Object> backup(){
    return Map.of("products",products.selectList(null),"orders",orders.selectList(null));
  }
  @Transactional public Map<String,Object> restore(List<Map<String,Object>> prods){
    orders.delete(null); products.delete(null);
    int n=0;
    for(Map<String,Object> m:prods){
      Product p=new Product(String.valueOf(m.get("name")),
        ((Number)m.get("priceCents")).longValue(),((Number)m.get("stock")).intValue());
      products.insert(p); n++;
    }
    return Map.of("restoredProducts",n);
  }

  // 15 ES模拟: 倒排索引+词频打分
  private final Map<String,Map<String,Integer>> index=new ConcurrentHashMap<>();
  private final Map<String,String> docs=new ConcurrentHashMap<>();
  public void indexDoc(String id,String text){
    docs.put(id,text);
    for(String tok:text.toLowerCase().split("[^a-z0-9\\u4e00-\\u9fa5]+")){
      if(tok.isBlank()) continue;
      index.computeIfAbsent(tok,k->new ConcurrentHashMap<>()).merge(id,1,Integer::sum);
    }
  }
  public List<Map<String,Object>> search(String q){
    Map<String,Integer> scores=new HashMap<>();
    for(String tok:q.toLowerCase().split("\\s+")){
      index.getOrDefault(tok,Map.of()).forEach((id,c)->scores.merge(id,c,Integer::sum));
    }
    return scores.entrySet().stream().sorted(Map.Entry.<String,Integer>comparingByValue().reversed().thenComparing(Map.Entry::getKey))
      .map(e->Map.<String,Object>of("id",e.getKey(),"score",e.getValue(),"text",docs.get(e.getKey()))).toList();
  }

  // 17 配置中心模拟: 版本号+变更记录
  private final Map<String,String> config=new ConcurrentHashMap<>(Map.of("feature.newCheckout","false"));
  private final AtomicInteger configVersion=new AtomicInteger(1);
  public Map<String,Object> getConfig(String key){
    return Map.of("key",key,"value",config.getOrDefault(key,""),"version",configVersion.get());
  }
  public Map<String,Object> putConfig(String key,String value){
    config.put(key,value);
    return Map.of("key",key,"value",value,"version",configVersion.incrementAndGet());
  }
}
