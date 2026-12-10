package dev.jsp.similarproducts.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("product-api")
public record ProductApiProperties(String baseUrl) {
}
