package com.example.shop.service;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.shop.entity.*;
import com.example.shop.mapper.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import org.springframework.web.server.ResponseStatusException;
@Service
public class ShopService {
  private final ProductMapper products; private final OrderMapper orders;
  private final ProductCache cache;
  private void evict(Long id){ if(TransactionSynchronizationManager.isSynchronizationActive()){ TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){public void afterCommit(){cache.evict(id);}}); } else cache.evict(id); }
  public ShopService(ProductMapper p,OrderMapper o,ProductCache c){products=p;orders=o;cache=c;}
  public Product createProduct(String name,long priceCents,int stock){
    if(name==null||name.isBlank()||priceCents<0||stock<0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"invalid product");
    Product p=new Product(name,priceCents,stock); products.insert(p); return p;
  }
  public Product getProduct(Long id){
    Product cached=cache.get(id); if(cached!=null) return cached;
    Product p=products.selectById(id);
    if(p==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"product not found");
    cache.put(p); return p;
  }
  public Page<Product> pageProducts(long page,long size,String keyword){
    LambdaQueryWrapper<Product> w=new LambdaQueryWrapper<>();
    if(keyword!=null&&!keyword.isBlank()) w.like(Product::getName,keyword);
    w.orderByDesc(Product::getId);
    return products.selectPage(new Page<>(Math.max(1,page),Math.min(100,Math.max(1,size))),w);
  }
  public Product updateProduct(Long id,String name,long priceCents,int stock){
    Product p=products.selectById(id);
    if(p==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"product not found");
    p.name=name; p.priceCents=priceCents; p.stock=stock;
    if(products.updateById(p)==0) throw new ResponseStatusException(HttpStatus.CONFLICT,"version conflict");
    evict(id); return products.selectById(id);
  }
  public void deleteProduct(Long id){
    if(products.deleteById(id)==0) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"product not found");
    evict(id);
  }
  @Transactional
  public ShopOrder createOrder(Long productId,int quantity){
    if(quantity<=0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"quantity must > 0");
    // 乐观锁重试：版本冲突重试3次，库存不足直接409
    for(int attempt=0;attempt<10;attempt++){
      Product p=products.selectById(productId);
      if(p==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"product not found");
      if(p.stock<quantity) throw new ResponseStatusException(HttpStatus.CONFLICT,"insufficient stock");
      int updated=products.deductStock(productId,quantity,p.version);
      if(updated==1){
        ShopOrder o=new ShopOrder(productId,quantity,p.priceCents*quantity);
        orders.insert(o); evict(productId); return o;
      }
    }
    throw new ResponseStatusException(HttpStatus.CONFLICT,"concurrent update, retry");
  }
  public ShopOrder getOrder(Long id){
    ShopOrder o=orders.selectById(id);
    if(o==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"order not found");
    return o;
  }
  public Page<ShopOrder> pageOrders(long page,long size){
    return orders.selectPage(new Page<>(Math.max(1,page),Math.min(100,Math.max(1,size))),
      new LambdaQueryWrapper<ShopOrder>().orderByDesc(ShopOrder::getId));
  }
}
