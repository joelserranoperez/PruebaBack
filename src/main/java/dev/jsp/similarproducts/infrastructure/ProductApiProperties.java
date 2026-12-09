package dev.jsp.similarproducts.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("product-api")
public record ProductApiProperties(String baseUrl, Duration connectTimeout, Duration readTimeout) {
}
