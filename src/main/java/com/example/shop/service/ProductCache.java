package com.example.shop.service;
import com.example.shop.entity.Product;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
/** 商品详情缓存：shop.cache.redis-enabled=true 时走真 Redis，否则本机 Map（测试/H2 模式）。
 *  Redis 故障时降级本机 Map，不拖垮主流程。 */
@Component
public class ProductCache {
  private final ObjectProvider<StringRedisTemplate> redis;
  private final ObjectMapper json = new ObjectMapper();
  private final boolean redisEnabled;
  private final ConcurrentHashMap<Long,Object[]> local = new ConcurrentHashMap<>();
  public ProductCache(ObjectProvider<StringRedisTemplate> redis,
      @Value("${shop.cache.redis-enabled:false}") boolean redisEnabled){
    this.redis=redis; this.redisEnabled=redisEnabled;
  }
  private String key(Long id){ return "shop:product:"+id; }
  public Product get(Long id){
    if(redisEnabled){
      try{
        String v=redis.getObject().opsForValue().get(key(id));
        if(v!=null) return json.readValue(v,Product.class);
        return null;
      }catch(Exception e){ /* fall through to local */ }
    }
    Object[] c=local.get(id);
    return (c!=null && (Long)c[1]>System.currentTimeMillis()) ? (Product)c[0] : null;
  }
  public void put(Product p){
    if(redisEnabled){
      try{ redis.getObject().opsForValue().set(key(p.id),json.writeValueAsString(p),Duration.ofSeconds(30)); return; }
      catch(Exception e){ /* fall through */ }
    }
    local.put(p.id,new Object[]{p,System.currentTimeMillis()+30000});
  }
  public void evict(Long id){
    local.remove(id);
    if(redisEnabled){
      try{ redis.getObject().delete(key(id)); }catch(Exception ignored){}
    }
  }
}
