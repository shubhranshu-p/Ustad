package ustad.web;

import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

@RestController
public class JudgeAccess implements WebMvcConfigurer, HandlerInterceptor {
    private final String username, password;
    private final Map<String, Window> limits = new HashMap<>();
    private static final class Window {
        long until = System.currentTimeMillis() + 60000;
        int count;
    }
    public JudgeAccess(@Value("${JUDGE_USERNAME:}") String username,
                       @Value("${JUDGE_PASSWORD:}") String password) {
        this.username=username;
        this.password=password;
    }
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this);
    }
    private synchronized boolean allow(String id, int max) {
        long now=System.currentTimeMillis();
        limits.values().removeIf(w -> w.until <= now);
        return ++limits.computeIfAbsent(id, k -> new Window()).count <= max;
    }
    private static boolean deny(HttpServletResponse response,int status,String error) throws java.io.IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"" + error + "\"}");
        return false;
    }
    public boolean preHandle(HttpServletRequest req,HttpServletResponse res,Object handler) throws java.io.IOException {
        if (!(handler instanceof HandlerMethod method)) return true;
        Class<?> type=method.getBeanType();
        if (!type.getPackageName().startsWith("ustad.")) return true;
        res.setHeader("Cache-Control","no-store");
        if (!Set.of("GET","HEAD").contains(req.getMethod()) && !"1".equals(req.getHeader("X-Ustad")))
            return deny(res,403,"Use the Ustad application.");
        if (type==JudgeAccess.class && method.getMethod().getName().equals("login")) return true;
        HttpSession session=req.getSession(false);
        if (session==null || !Boolean.TRUE.equals(session.getAttribute("judge")))
            return deny(res,401,"Sign in to use live lessons.");
        if ("POST".equals(req.getMethod()) && !allow("session:"+session.getId(),60))
            return deny(res,429,"Please wait a minute before trying again.");
        return true;
    }
    public record Login(String username,String password) {}
    @PostMapping("/api/session")
    public void login(@RequestBody Login input,HttpServletRequest req,HttpServletResponse res) throws java.io.IOException {
        if (!allow("login:"+req.getRemoteAddr(),12)) {
            deny(res,429,"Too many attempts. Try again in a minute."); return;
        }
        if (username.isBlank() || password.isBlank()) {
            deny(res,503,"Live access is not configured."); return;
        }
        if (!username.equals(input.username()) || input.password()==null ||
            !MessageDigest.isEqual(password.getBytes(StandardCharsets.UTF_8),input.password().getBytes(StandardCharsets.UTF_8))) {
            deny(res,401,"Check the username and password."); return;
        }
        if (req.getSession(false)!=null) req.getSession(false).invalidate();
        HttpSession session=req.getSession(true);
        session.setMaxInactiveInterval(1800);
        session.setAttribute("judge",true);
    }
    @GetMapping("/api/session")
    public void check() {}
    @DeleteMapping("/api/session")
    public void logout(HttpServletRequest req) {req.getSession(false).invalidate();}
}
