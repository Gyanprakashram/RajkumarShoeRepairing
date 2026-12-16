package com.rajkumar.shoe;

import com.rajkumar.shoe.config.StaticDataConfig;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.time.Duration;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE+20)
public class RateLimitFilter extends OncePerRequestFilter {
  private final StaticDataConfig config;
  private final RateLimitService rateLimits;

  public RateLimitFilter(StaticDataConfig config,RateLimitService rateLimits){
    this.config=config;
    this.rateLimits=rateLimits;
  }

  @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
      throws ServletException,IOException {
    String path=request.getRequestURI();
    if(!path.startsWith("/api/")){chain.doFilter(request,response);return;}
    Policy policy=policy(path,request.getMethod());
    long retryAfter=rateLimits.tryAcquire("ip|"+clientAddress(request)+"|"+policy.group(),
      policy.limit(),Duration.ofMinutes(1));
    if(retryAfter>0){
      response.setStatus(429);
      response.setHeader("Retry-After",Long.toString(retryAfter));
      response.setContentType("application/json");
      response.setCharacterEncoding("UTF-8");
      response.getWriter().write("{\"status\":429,\"error\":\"Too Many Requests\",\"message\":\"Too many requests. Please wait and try again.\"}");
      return;
    }
    chain.doFilter(request,response);
  }

  private Policy policy(String path,String method){
    if("POST".equals(method)){
      if(path.equals("/api/auth/login"))return configured("auth-login",10);
      if(path.equals("/api/auth/register"))return configured("auth-register",5);
      if(path.equals("/api/auth/request-otp"))return configured("auth-otp-request",3);
      if(path.equals("/api/auth/verify-otp"))return configured("auth-otp-verify",10);
      if(path.equals("/api/auth/forgot-password"))return configured("auth-reset",5);
      if(path.equals("/api/auth/refresh"))return configured("auth-refresh",30);
      if(path.equals("/api/orders"))return configured("order",10);
      if(path.matches("/api/orders/[^/]+/(razorpay-order|razorpay-verify|payment-failed|payment)"))
        return configured("payment",10);
      if(path.matches("/api/orders/[^/]+/(quote-response|cancel)"))return configured("order",10);
      if(path.matches("/api/admin/products(?:/[^/]+)?"))return configured("upload",10);
      if(path.matches("/api/feedback/[^/]+"))return configured("feedback",10);
    }
    if("GET".equals(method)&&path.matches("/api/admin/orders/[^/]+/images"))
      return configured("upload",10);
    if(path.startsWith("/api/auth/"))return configured("auth",10);
    return configured("api",120);
  }

  private Policy configured(String group,int fallback){
    return new Policy(group,config.rateLimit("rate-limit."+group+"-per-minute",fallback));
  }

  private static String clientAddress(HttpServletRequest request){return request.getRemoteAddr();}

  private record Policy(String group,int limit){}
}
