package com.example.shop;
import com.example.shop.entity.*;
import com.example.shop.mapper.*;
import com.example.shop.service.ShopService;
import com.example.shop.training.TrainingService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import java.nio.file.*; import java.util.*; import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest @AutoConfigureMockMvc
@TestPropertySource(properties={"spring.datasource.url=jdbc:h2:mem:shop18;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
  "shop.file.dir=./target/test-files"})
class Training18Test {
  @Autowired ShopService service; @Autowired TrainingService training; @Autowired MockMvc mvc;
  @Autowired ProductMapper productMapper; @Autowired OrderMapper orderMapper;
  @BeforeEach void clean(){ orderMapper.delete(null); productMapper.delete(null); }

  @Test void t01_payCallback() throws Exception {
    Product p=service.createProduct("pay",1000,5);
    ShopOrder o=service.createOrder(p.id,2);
    String sign=TrainingService.hmac("changeme",o.id+".txn1.2000");
    String body="{\"orderId\":"+o.id+",\"txnId\":\"txn1\",\"amountCents\":2000,\"sign\":\""+sign+"\"}";
    mvc.perform(post("/api/pay/callback").contentType(MediaType.APPLICATION_JSON).content(body))
      .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID"));
    mvc.perform(post("/api/pay/callback").contentType(MediaType.APPLICATION_JSON).content(body))
      .andExpect(status().isOk()).andExpect(jsonPath("$.replayed").value(true));
    mvc.perform(post("/api/pay/callback").contentType(MediaType.APPLICATION_JSON)
      .content(body.replace(sign,"bad"))).andExpect(status().isUnauthorized());
    assertEquals("PAID",service.getOrder(o.id).status);
  }
  @Test void t02_perf() throws Exception {
    int n=200; ExecutorService pool=Executors.newFixedThreadPool(20);
    List<Long> times=Collections.synchronizedList(new ArrayList<>());
    CountDownLatch done=new CountDownLatch(n);
    for(int i=0;i<n;i++) pool.submit(()->{ long s=System.nanoTime();
      try{ mvc.perform(get("/api/perf/ping")).andExpect(status().isOk()); }catch(Exception e){fail(e);}
      times.add((System.nanoTime()-s)/1_000_000); done.countDown(); return null;});
    assertTrue(done.await(60,TimeUnit.SECONDS)); pool.shutdown();
    Collections.sort(times); long p95=times.get((int)(n*0.95)-1);
    System.out.println("perf p95ms="+p95+" maxms="+times.get(n-1));
    assertTrue(p95<1000,"p95 too high "+p95);
  }
  @Test void t03_mqDlqReplay() throws Exception {
    mvc.perform(post("/api/mq/send").contentType(MediaType.APPLICATION_JSON)
      .content("{\"payload\":\"hello\",\"failTimes\":9}"))
      .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DLQ"))
      .andExpect(jsonPath("$.attempts").value(3));
    assertEquals(1,training.mqDlq().size());
    String id=training.mqDlq().get(0).id();
    mvc.perform(post("/api/mq/dlq/"+id+"/replay")).andExpect(status().isOk())
      .andExpect(jsonPath("$.status").value("DONE"));
    assertEquals(0,training.mqDlq().size());
  }
  @Test void t04_microFiles() {
    assertTrue(Files.exists(Path.of("microservices/product-service/pom.xml")));
    assertTrue(Files.exists(Path.of("microservices/order-service/pom.xml")));
    assertTrue(Files.exists(Path.of("microservices/README.md")));
  }
  @Test void t05_ciFile() throws Exception {
    String ci=Files.readString(Path.of(".github/workflows/ci.yml"));
    assertTrue(ci.contains("mvn -B clean test"));
  }
  @Test void t06_monitorAndActuator() throws Exception {
    mvc.perform(get("/api/perf/ping")).andExpect(status().isOk());
    mvc.perform(get("/api/monitor/stats")).andExpect(status().isOk())
      .andExpect(jsonPath("$.requests").isNumber());
    mvc.perform(get("/actuator/health")).andExpect(status().isOk())
      .andExpect(jsonPath("$.status").value("UP"));
  }
  @Test void t07_migration() throws Exception {
    mvc.perform(post("/api/admin/migrate").header("X-Role","ADMIN")).andExpect(status().isOk());
    var second=training.migrate();
    assertEquals(false,second.get("applied")); // 幂等
  }
  @Test void t08_env() throws Exception {
    mvc.perform(get("/api/env")).andExpect(status().isOk())
      .andExpect(jsonPath("$.appName").value("shop-api"));
    assertTrue(Files.exists(Path.of("src/main/resources/application-prod.yml")));
  }
  @Test void t09_swagger() throws Exception {
    mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
      .andExpect(content().string(org.hamcrest.Matchers.containsString("/api/pay/callback")));
  }
  @Test void t10_rbac() throws Exception {
    mvc.perform(get("/api/admin/panel")).andExpect(status().isForbidden());
    mvc.perform(get("/api/admin/panel").header("X-Role","USER")).andExpect(status().isForbidden());
    mvc.perform(get("/api/admin/panel").header("X-Role","ADMIN")).andExpect(status().isOk());
    mvc.perform(get("/api/user/profile").header("X-Role","USER")).andExpect(status().isOk());
    mvc.perform(get("/api/user/profile")).andExpect(status().isForbidden());
  }
  @Test void t11_fileStorage() throws Exception {
    var f=new MockMultipartFile("file","hello.txt","text/plain","hello-file".getBytes());
    String body=mvc.perform(multipart("/api/files").file(f)).andExpect(status().isOk())
      .andReturn().getResponse().getContentAsString();
    String stored=new com.fasterxml.jackson.databind.ObjectMapper().readTree(body).get("storedName").asText();
    mvc.perform(get("/api/files/"+stored)).andExpect(status().isOk())
      .andExpect(content().string("hello-file"));
  }
  @Test void t12_scheduledClusterLock() {
    assertTrue(training.tryScheduledRun("node-a"));
    assertFalse(training.tryScheduledRun("node-b")); // 锁未过期, 其他节点跳过
  }
  @Test void t13_gray() {
    int gray=0; for(int i=0;i<1000;i++) if((Boolean)training.grayCheck("user"+i,10).get("gray")) gray++;
    assertTrue(gray>50&&gray<150,"gray count "+gray);
    assertEquals(training.grayCheck("user1",10),training.grayCheck("user1",10)); // 稳定分桶
  }
  @Test void t14_backupRestore() throws Exception {
    service.createProduct("backup-item",500,3);
    mvc.perform(get("/api/admin/backup").header("X-Role","ADMIN")).andExpect(status().isOk())
      .andExpect(content().string(org.hamcrest.Matchers.containsString("backup-item")));
    var r=training.restore(List.of(Map.of("name","restored","priceCents",700,"stock",2)));
    assertEquals(1,r.get("restoredProducts"));
    assertEquals(1,service.pageProducts(1,10,"restored").getTotal());
  }
  @Test void t15_searchEsSim() {
    training.indexDoc("d1","java spring boot java");
    training.indexDoc("d2","python django");
    var hits=training.search("java");
    assertEquals(1,hits.size()); assertEquals("d1",hits.get(0).get("id"));
    assertEquals(2,hits.get(0).get("score"));
  }
  @Test void t16_gatewayRateLimit() throws Exception {
    int limited=0;
    for(int i=0;i<12;i++){
      int st=mvc.perform(get("/api/gateway/demo")).andReturn().getResponse().getStatus();
      if(st==429) limited++;
    }
    assertTrue(limited>0,"expected some 429");
  }
  @Test void t17_configCenter() throws Exception {
    var before=training.getConfig("feature.newCheckout");
    mvc.perform(put("/api/admin/config/feature.newCheckout").header("X-Role","ADMIN")
      .contentType(MediaType.APPLICATION_JSON).content("{\"value\":\"true\"}"))
      .andExpect(status().isOk()).andExpect(jsonPath("$.value").value("true"));
    var after=training.getConfig("feature.newCheckout");
    assertTrue((Integer)after.get("version")>(Integer)before.get("version"));
  }
  @Test void t18_tracing() throws Exception {
    String tp="00-0123456789abcdef0123456789abcdef-0123456789abcdef-01";
    mvc.perform(get("/api/trace").header("traceparent",tp)).andExpect(status().isOk())
      .andExpect(header().string("X-Trace-Id","0123456789abcdef0123456789abcdef"))
      .andExpect(header().exists("X-Span-Id"));
    mvc.perform(get("/api/trace")).andExpect(status().isOk()).andExpect(header().exists("X-Trace-Id"));
  }
}
