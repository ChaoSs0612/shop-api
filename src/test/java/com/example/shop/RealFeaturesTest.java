package com.example.shop;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest @AutoConfigureMockMvc
@TestPropertySource(properties={"spring.datasource.url=jdbc:h2:mem:shopreal;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"})
class RealFeaturesTest {
  @Autowired MockMvc mvc;
  @Test void vuePageServed() throws Exception {
    mvc.perform(get("/vue.html")).andExpect(status().isOk())
       .andExpect(content().string(org.hamcrest.Matchers.containsString("Vue3")));
  }
  @Test void realRabbitEndpointOffByDefault() throws Exception {
    mvc.perform(get("/api/mq/real/last")).andExpect(status().isNotFound());
  }
  @Test void k8sManifestExists() throws Exception {
    String y=Files.readString(Path.of("k8s/shop-api.yaml"));
    assertTrue(y.contains("kind: Deployment")&&y.contains("kind: Ingress")&&y.contains("readinessProbe"));
  }
  @Test void microservicePortsConfigured() throws Exception {
    assertTrue(Files.readString(Path.of("microservices/product-service/src/main/resources/application.properties")).contains("8081"));
    assertTrue(Files.readString(Path.of("microservices/order-service/src/main/resources/application.properties")).contains("8082"));
  }
}
