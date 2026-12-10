package dev.jsp.similarproducts.infrastructure;

import dev.jsp.similarproducts.application.ProductCatalog;
import dev.jsp.similarproducts.domain.ProductDetail;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

@Component
public class ProductApiClient implements ProductCatalog {

	private static final ParameterizedTypeReference<List<String>> ID_LIST = new ParameterizedTypeReference<>() {
	};

	private final RestClient restClient;

	public ProductApiClient(RestClient.Builder restClientBuilder, ProductApiProperties properties) {
		this.restClient = restClientBuilder.baseUrl(properties.baseUrl()).build();
	}

	@Override
	public Optional<List<String>> findSimilarIds(String productId) {
		return emptyIfNotFound(() -> restClient.get()
				.uri("/product/{productId}/similarids", productId)
				.retrieve()
				.body(ID_LIST));
	}

	@Override
	public Optional<ProductDetail> findProduct(String productId) {
		return emptyIfNotFound(() -> restClient.get()
				.uri("/product/{productId}", productId)
				.retrieve()
				.body(ProductDetail.class));
	}

	private static <T> Optional<T> emptyIfNotFound(Supplier<T> request) {
		try {
			return Optional.ofNullable(request.get());
		}
		catch (HttpClientErrorException.NotFound notFound) {
			return Optional.empty();
		}
	}
}
