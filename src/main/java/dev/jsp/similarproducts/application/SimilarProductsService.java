package dev.jsp.similarproducts.application;

import dev.jsp.similarproducts.domain.ProductDetail;
import dev.jsp.similarproducts.domain.ProductNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Service
public class SimilarProductsService {

	private static final Logger log = LoggerFactory.getLogger(SimilarProductsService.class);

	private final ProductCatalog catalog;
	private final Executor executor;

	public SimilarProductsService(ProductCatalog catalog, Executor applicationTaskExecutor) {
		this.catalog = catalog;
		this.executor = applicationTaskExecutor;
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
				.exceptionally(error -> {
					log.warn("Skipping similar product {}: {}", productId, error.getMessage());
					return Optional.empty();
				});
	}
}
