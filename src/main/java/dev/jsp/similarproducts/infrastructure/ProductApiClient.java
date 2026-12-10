package dev.jsp.similarproducts.infrastructure;

import dev.jsp.similarproducts.application.ProductCatalog;
import dev.jsp.similarproducts.domain.ProductDetail;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

@Component
public class ProductApiClient implements ProductCatalog {

	private static final ParameterizedTypeReference<List<String>> ID_LIST = new ParameterizedTypeReference<>() {
	};

	private final RestClient restClient;

	public ProductApiClient(RestClient.Builder restClientBuilder, ProductApiProperties properties) {
		HttpClient httpClient = HttpClient.newBuilder()
				// The product API is plain HTTP/1.1: skip the h2c upgrade attempt.
				.version(HttpClient.Version.HTTP_1_1)
				.connectTimeout(properties.connectTimeout())
				.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(properties.readTimeout());

		this.restClient = restClientBuilder
				.baseUrl(properties.baseUrl())
				.requestFactory(requestFactory)
				.build();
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
