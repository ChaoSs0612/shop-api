package com.example.shop.entity;
import com.baomidou.mybatisplus.annotation.*;
@TableName("shop_order")
public class ShopOrder {
  @TableId(type=IdType.AUTO) public Long id;
  public Long productId; public Integer quantity; public Long totalCents; public String status;
  public ShopOrder(){} public ShopOrder(Long pid,int q,long t){productId=pid;quantity=q;totalCents=t;status="CREATED";}
  public Long getId(){return id;}
}
