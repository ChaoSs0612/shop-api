package com.example.shop;
import com.example.shop.entity.*;
import com.example.shop.mapper.*;
import com.example.shop.service.ShopService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest @AutoConfigureMockMvc
@TestPropertySource(properties={"spring.datasource.url=jdbc:h2:mem:shop;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"})
class ShopApiTest {
  @Autowired ShopService service; @Autowired MockMvc mvc;
  @Autowired ProductMapper productMapper; @Autowired OrderMapper orderMapper;
  @BeforeEach void clean(){ orderMapper.delete(null); productMapper.delete(null); }
  @Test void productCrudAndPaging(){
    Product p=service.createProduct("键盘",19900,10);
    assertNotNull(p.id); assertEquals(10,service.getProduct(p.id).stock);
    for(int i=0;i<15;i++) service.createProduct("商品"+i,100,1);
    var page=service.pageProducts(1,10,null);
    assertEquals(16,page.getTotal()); assertEquals(10,page.getRecords().size()); assertEquals(2,page.getPages());
    assertEquals(1,service.pageProducts(1,10,"键盘").getTotal());
    Product upd=service.updateProduct(p.id,"机械键盘",29900,8);
    assertEquals("机械键盘",upd.name); assertEquals(8,upd.stock);
    service.deleteProduct(p.id);
    assertThrows(ResponseStatusException.class,()->service.getProduct(p.id));
  }
  @Test void orderDeductsStockInTransaction(){
    Product p=service.createProduct("鼠标",9900,5);
    ShopOrder o=service.createOrder(p.id,2);
    assertEquals(19800,o.totalCents); assertEquals(3,service.getProduct(p.id).stock);
    assertEquals(o.id,service.getOrder(o.id).id);
    assertEquals(1,service.pageOrders(1,10).getTotal());
  }
  @Test void insufficientStockRejectedAndRollback(){
    Product p=service.createProduct("耳机",5000,1);
    assertThrows(ResponseStatusException.class,()->service.createOrder(p.id,2));
    assertEquals(1,service.getProduct(p.id).stock);
    assertEquals(0,service.pageOrders(1,10).getTotal());
  }
  @Test void concurrentOrdersNoOversell() throws Exception {
    Product p=service.createProduct("限量款",1000,10);
    int threads=30; ExecutorService pool=Executors.newFixedThreadPool(threads);
    CountDownLatch start=new CountDownLatch(1); AtomicInteger success=new AtomicInteger();
    for(int i=0;i<threads;i++) pool.submit(()->{ try{start.await(); service.createOrder(p.id,1); success.incrementAndGet();}catch(Exception ignored){} return null;});
    start.countDown(); pool.shutdown(); assertTrue(pool.awaitTermination(30,TimeUnit.SECONDS));
    assertEquals(10,success.get());
    assertEquals(0,productMapper.selectById(p.id).stock);
    assertEquals(10,service.pageOrders(1,100).getTotal());
  }
  @Test void frontendPageServed() throws Exception {
    mvc.perform(get("/index.html")).andExpect(status().isOk())
      .andExpect(content().string(org.hamcrest.Matchers.containsString("/api/products")));
  }
  @Test void httpApiFlow() throws Exception {
    String body=mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
      .content("{\"name\":\"显示器\",\"priceCents\":89900,\"stock\":3}"))
      .andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("显示器"))
      .andReturn().getResponse().getContentAsString();
    long id=new com.fasterxml.jackson.databind.ObjectMapper().readTree(body).get("id").asLong();
    mvc.perform(get("/api/products/"+id)).andExpect(status().isOk()).andExpect(jsonPath("$.stock").value(3));
    mvc.perform(get("/api/products?page=1&size=10")).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
    mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
      .content("{\"productId\":"+id+",\"quantity\":1}"))
      .andExpect(status().isCreated()).andExpect(jsonPath("$.totalCents").value(89900));
    mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
      .content("{\"productId\":"+id+",\"quantity\":99}")).andExpect(status().isConflict());
    mvc.perform(get("/api/products/999999")).andExpect(status().isNotFound());
  }
}
