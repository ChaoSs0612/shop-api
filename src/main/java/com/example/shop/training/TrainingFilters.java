package com.example.shop.training;
import jakarta.servlet.*; import jakarta.servlet.http.*;
import org.slf4j.*; import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import java.io.IOException; import java.util.*; import java.util.concurrent.*;
// 6日志监控 + 18链路追踪 + 10RBAC + 16网关限流
@Component @Order(1)
class TraceLogFilter implements Filter {
  private static final Logger log=LoggerFactory.getLogger(TraceLogFilter.class);
  private final TrainingService s;
  TraceLogFilter(TrainingService s){this.s=s;}
  public void doFilter(ServletRequest req,ServletResponse res,FilterChain chain) throws IOException,ServletException {
    HttpServletRequest r=(HttpServletRequest)req; HttpServletResponse resp=(HttpServletResponse)res;
    String traceId=null;
    String tp=r.getHeader("traceparent");
    if(tp!=null&&tp.matches("[0-9a-f]{2}-[0-9a-f]{32}-[0-9a-f]{16}-[0-9a-f]{2}")) traceId=tp.split("-")[1];
    if(traceId==null) traceId=UUID.randomUUID().toString().replace("-","");
    String spanId=UUID.randomUUID().toString().replace("-","").substring(0,16);
    MDC.put("traceId",traceId);
    resp.setHeader("X-Trace-Id",traceId); resp.setHeader("X-Span-Id",spanId);
    long start=System.currentTimeMillis();
    try{ chain.doFilter(req,res); }
    finally{
      long ms=System.currentTimeMillis()-start;
      s.reqCount.incrementAndGet(); s.totalMs.addAndGet(ms);
      if(resp.getStatus()>=400) s.reqErrors.incrementAndGet();
      log.info("{} {} {} {}ms trace={}",r.getMethod(),r.getRequestURI(),resp.getStatus(),ms,traceId);
      MDC.remove("traceId");
    }
  }
}
@Component @Order(2)
class RbacFilter implements Filter {
  public void doFilter(ServletRequest req,ServletResponse res,FilterChain chain) throws IOException,ServletException {
    HttpServletRequest r=(HttpServletRequest)req; HttpServletResponse resp=(HttpServletResponse)res;
    String path=r.getRequestURI(); String role=r.getHeader("X-Role");
    if(path.startsWith("/api/admin/")&&!"ADMIN".equals(role)){ resp.setStatus(403); resp.getWriter().write("forbidden"); return; }
    if(path.startsWith("/api/user/")&&!("USER".equals(role)||"ADMIN".equals(role))){ resp.setStatus(403); resp.getWriter().write("forbidden"); return; }
    chain.doFilter(req,res);
  }
}
@Component @Order(3)
class GatewayRateLimitFilter implements Filter {
  // 16网关限流: /api/gateway/** 每IP令牌桶 5次/秒
  private final Map<String,long[]> buckets=new ConcurrentHashMap<>();
  public void doFilter(ServletRequest req,ServletResponse res,FilterChain chain) throws IOException,ServletException {
    HttpServletRequest r=(HttpServletRequest)req; HttpServletResponse resp=(HttpServletResponse)res;
    if(r.getRequestURI().startsWith("/api/gateway/")){
      long now=System.currentTimeMillis();
      long[] b=buckets.computeIfAbsent(r.getRemoteAddr(),k->new long[]{5,now});
      synchronized(b){
        long refill=(now-b[1])/1000*5; b[0]=Math.min(5,b[0]+refill); if(refill>0)b[1]=now;
        if(b[0]<=0){ resp.setStatus(429); resp.setHeader("Retry-After","1"); resp.getWriter().write("rate limited"); return; }
        b[0]--;
      }
    }
    chain.doFilter(req,res);
  }
}
