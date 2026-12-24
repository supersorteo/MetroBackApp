package com.example.bdMetro.configuration;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final ExpiryInterceptor expiryInterceptor;
    private final RateLimitInterceptor rateLimitInterceptor;
    private final AdminAuthInterceptor adminAuthInterceptor;
    private final LoginRateLimitInterceptor loginRateLimitInterceptor;
    private final RecoverCodeRateLimitInterceptor recoverCodeRateLimitInterceptor;

    public WebMvcConfig(ExpiryInterceptor expiryInterceptor,
                        RateLimitInterceptor rateLimitInterceptor,
                        AdminAuthInterceptor adminAuthInterceptor,
                        LoginRateLimitInterceptor loginRateLimitInterceptor,
                        RecoverCodeRateLimitInterceptor recoverCodeRateLimitInterceptor) {
        this.expiryInterceptor = expiryInterceptor;
        this.rateLimitInterceptor = rateLimitInterceptor;
        this.adminAuthInterceptor = adminAuthInterceptor;
        this.loginRateLimitInterceptor = loginRateLimitInterceptor;
        this.recoverCodeRateLimitInterceptor = recoverCodeRateLimitInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(expiryInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns(
                    "/auth/**",
                    "/ping",
                    "/api/payments/**"
                );

        registry.addInterceptor(rateLimitInterceptor)
                .addPathPatterns("/auth/**");

        registry.addInterceptor(loginRateLimitInterceptor)
                .addPathPatterns("/admin-panel/login", "/owner/login");

        registry.addInterceptor(recoverCodeRateLimitInterceptor)
                .addPathPatterns("/auth/recover-code");

        registry.addInterceptor(adminAuthInterceptor)
                .addPathPatterns("/admin-panel", "/admin-panel/**", "/owner/**", "/auth/**", "/api/**")
                .order(0);
    }
}
