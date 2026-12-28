package com.example.shop.entity;
import com.baomidou.mybatisplus.annotation.*;
@TableName("product")
public class Product {
  @TableId(type=IdType.AUTO) public Long id;
  public String name; public Long priceCents; public Integer stock;
  @Version public Integer version;
  public Product(){} public Product(String n,long p,int s){name=n;priceCents=p;stock=s;version=0;}
  public Long getId(){return id;}
  public String getName(){return name;}
}
