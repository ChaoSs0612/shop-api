package com.example.product;
import org.springframework.boot.*; import org.springframework.boot.autoconfigure.*;
import org.springframework.web.bind.annotation.*; import java.util.*;
@SpringBootApplication @RestController
public class ProductApp {
  public static void main(String[] a){SpringApplication.run(ProductApp.class,a);}
  @GetMapping("/products") public List<Map<String,Object>> list(){return List.of(Map.of("id",1,"name","demo"));}
}
