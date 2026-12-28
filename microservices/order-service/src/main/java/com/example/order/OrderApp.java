package com.example.order;
import org.springframework.boot.*; import org.springframework.boot.autoconfigure.*;
import org.springframework.web.bind.annotation.*; import org.springframework.web.client.RestTemplate; import java.util.*;
@SpringBootApplication @RestController
public class OrderApp {
  public static void main(String[] a){SpringApplication.run(OrderApp.class,a);}
  // 通过HTTP调用product-service, 不直连其数据库
  @GetMapping("/orders/demo") public Object demo(){
    return new RestTemplate().getForObject("http://localhost:8081/products",Object.class);
  }
}
