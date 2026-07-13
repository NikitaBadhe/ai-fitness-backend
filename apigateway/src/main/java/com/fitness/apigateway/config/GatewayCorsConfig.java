//package com.fitness.apigateway.config;
//import org.springframework.context.annotation.Bean;
//import org.springframework.context.annotation.Configuration;
//import org.springframework.web.cors.CorsConfiguration;
//import org.springframework.web.cors.reactive.CorsWebFilter;
//import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
//
//import java.util.Arrays;
//
//@Configuration
//public class GatewayCorsConfig {
//
//    @Bean
//    public CorsWebFilter corsWebFilter() {
//        CorsConfiguration corsConfig = new CorsConfiguration();
//
//        // Allow both specified origins
//        corsConfig.setAllowedOrigins(Arrays.asList(
//                "http://localhost:5173"
//        ));
//
//        corsConfig.addAllowedMethod("*");  // Allow all HTTP methods
//        corsConfig.addAllowedHeader("*");  // Allow all headers
//        corsConfig.setAllowCredentials(true);
//
//        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
//        source.registerCorsConfiguration("/**", corsConfig);  // Apply CORS settings globally
//
//        return new CorsWebFilter(source);
//    }
//}
