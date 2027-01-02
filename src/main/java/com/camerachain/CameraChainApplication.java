package com.camerachain;

import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.SessionTrackingMode;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import java.util.EnumSet;

/** Chạy được bằng "mvn spring-boot:run" (Tomcat nhúng) hoặc đóng gói WAR chép vào Tomcat 10.1. */
@SpringBootApplication
@org.springframework.scheduling.annotation.EnableScheduling
public class CameraChainApplication extends SpringBootServletInitializer {
    @Override
    public void onStartup(ServletContext servletContext) throws ServletException {
        servletContext.setSessionTrackingModes(EnumSet.of(SessionTrackingMode.COOKIE));
        super.onStartup(servletContext);
    }

    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder builder) {
        return builder.sources(CameraChainApplication.class);
    }

    public static void main(String[] args) {
        SpringApplication.run(CameraChainApplication.class, args);
    }
}
