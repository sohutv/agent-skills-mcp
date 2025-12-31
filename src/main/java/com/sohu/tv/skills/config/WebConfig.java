package com.sohu.tv.skills.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**") // Applies to all endpoints
            .allowedOriginPatterns("*") // Specify allowed origin patterns (required when allowCredentials is true)
            .allowedMethods("*") // Specify allowed methods
            .allowedHeaders("*") // Specify allowed headers
            .allowCredentials(true); // Allow credentials (cookies, HTTP authentication)
    }
}
