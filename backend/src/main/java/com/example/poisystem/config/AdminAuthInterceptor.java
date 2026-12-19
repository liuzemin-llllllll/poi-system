package com.example.poisystem.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.annotation.PostConstruct;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Component
public class AdminAuthInterceptor implements HandlerInterceptor {
    private static final Logger log = LoggerFactory.getLogger(AdminAuthInterceptor.class);

    private final Environment environment;

    @Value("${app.security.admin-token:}")
    private String configuredToken;

    public AdminAuthInterceptor(Environment environment) {
        this.environment = environment;
    }

    @PostConstruct
    public void validateConfiguration() {
        if (isProduction() && isBlank(configuredToken)) {
            throw new IllegalStateException(
                    "生产环境必须配置 ADMIN_TOKEN，拒绝以匿名方式启动管理接口");
        }
        if (isBlank(configuredToken)) {
            log.warn("ADMIN_TOKEN 未配置：当前为开发/测试环境，管理接口暂时匿名开放；"
                    + "prod profile 下会直接拒绝启动");
        }
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                             Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        if (isBlank(configuredToken)) {
            if (isProduction()) {
                writeError(response, HttpStatus.SERVICE_UNAVAILABLE,
                        "生产环境未配置 ADMIN_TOKEN，管理接口已禁用");
                return false;
            }
            return true;
        }

        String suppliedToken = request.getHeader("X-Admin-Token");
        if (constantTimeEquals(configuredToken, suppliedToken)) {
            return true;
        }

        writeError(response, HttpStatus.UNAUTHORIZED, "管理员令牌无效或缺失");
        return false;
    }

    private boolean isProduction() {
        return environment.acceptsProfiles(Profiles.of("prod"));
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private void writeError(HttpServletResponse response, HttpStatus status, String message)
            throws Exception {
        response.setStatus(status.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"success\":false,\"message\":\"" + message + "\"}");
    }

    private boolean constantTimeEquals(String expected, String supplied) {
        if (supplied == null) {
            return false;
        }
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8));
    }
}
