package com.example.shop.controller;
import com.example.shop.entity.*;
import com.example.shop.service.ShopService;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
@RestController @RequestMapping("/api")
public class ShopController {
  private final ShopService service;
  public ShopController(ShopService s){service=s;}
  public record ProductReq(@NotBlank String name,@Min(0) long priceCents,@Min(0) int stock){}
  public record OrderReq(@NotNull Long productId,@Min(1) int quantity){}
  @PostMapping("/products") @ResponseStatus(HttpStatus.CREATED)
  public Product createProduct(@RequestBody ProductReq r){return service.createProduct(r.name(),r.priceCents(),r.stock());}
  @GetMapping("/products/{id}") public Product getProduct(@PathVariable Long id){return service.getProduct(id);}
  @GetMapping("/products") public Map<String,Object> pageProducts(@RequestParam(defaultValue="1") long page,@RequestParam(defaultValue="10") long size,@RequestParam(required=false) String keyword){
    var p=service.pageProducts(page,size,keyword);
    return Map.of("records",p.getRecords(),"total",p.getTotal(),"page",p.getCurrent(),"size",p.getSize(),"pages",p.getPages());
  }
  @PutMapping("/products/{id}") public Product updateProduct(@PathVariable Long id,@RequestBody ProductReq r){return service.updateProduct(id,r.name(),r.priceCents(),r.stock());}
  @DeleteMapping("/products/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteProduct(@PathVariable Long id){service.deleteProduct(id);}
  @PostMapping("/orders") @ResponseStatus(HttpStatus.CREATED)
  public ShopOrder createOrder(@RequestBody OrderReq r){return service.createOrder(r.productId(),r.quantity());}
  @GetMapping("/orders/{id}") public ShopOrder getOrder(@PathVariable Long id){return service.getOrder(id);}
  @GetMapping("/orders") public Map<String,Object> pageOrders(@RequestParam(defaultValue="1") long page,@RequestParam(defaultValue="10") long size){
    var p=service.pageOrders(page,size);
    return Map.of("records",p.getRecords(),"total",p.getTotal(),"page",p.getCurrent(),"size",p.getSize(),"pages",p.getPages());
  }
}
