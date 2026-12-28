package com.example.shop.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.shop.entity.Product;
import org.apache.ibatis.annotations.*;
public interface ProductMapper extends BaseMapper<Product> {
  // 乐观锁扣库存：version匹配且库存足够才成功，返回影响行数
  @Update("UPDATE product SET stock=stock-#{qty}, version=version+1 WHERE id=#{id} AND version=#{version} AND stock>=#{qty}")
  int deductStock(@Param("id") Long id,@Param("qty") int qty,@Param("version") int version);
}
