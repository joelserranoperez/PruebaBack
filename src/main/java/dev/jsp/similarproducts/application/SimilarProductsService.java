package dev.jsp.similarproducts.application;

import dev.jsp.similarproducts.domain.ProductDetail;
import dev.jsp.similarproducts.domain.ProductNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

@Service
public class SimilarProductsService {

	private static final Logger log = LoggerFactory.getLogger(SimilarProductsService.class);

	private final ProductCatalog catalog;
	private final Executor executor;
	private final Duration timeout;

	public SimilarProductsService(ProductCatalog catalog, Executor applicationTaskExecutor,
			@Value("${similar-products.timeout}") Duration timeout) {
		this.catalog = catalog;
		this.executor = applicationTaskExecutor;
		this.timeout = timeout;
	}

	public List<ProductDetail> findSimilarProducts(String productId) {
		List<String> similarIds = catalog.findSimilarIds(productId)
				.orElseThrow(() -> new ProductNotFoundException(productId));

		// Collected before joining so all the detail requests run in parallel.
		List<CompletableFuture<Optional<ProductDetail>>> details = similarIds.stream()
				.map(this::findProductAsync)
				.toList();

		return details.stream()
				.map(CompletableFuture::join)
				.flatMap(Optional::stream)
				.toList();
	}

	private CompletableFuture<Optional<ProductDetail>> findProductAsync(String productId) {
		return CompletableFuture.supplyAsync(() -> catalog.findProduct(productId), executor)
				// All the requests start together, so this also bounds the whole response time.
				.orTimeout(timeout.toMillis(), TimeUnit.MILLISECONDS)
				.exceptionally(error -> {
					Throwable cause = error instanceof CompletionException ? error.getCause() : error;
					log.warn("Skipping similar product {}: {}", productId, cause.toString());
					return Optional.empty();
				});
	}
}
