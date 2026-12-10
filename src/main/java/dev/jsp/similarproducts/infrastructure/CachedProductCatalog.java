package dev.jsp.similarproducts.infrastructure;

import com.github.benmanes.caffeine.cache.AsyncLoadingCache;
import com.github.benmanes.caffeine.cache.CacheLoader;
import com.github.benmanes.caffeine.cache.Caffeine;
import dev.jsp.similarproducts.application.ProductCatalog;
import dev.jsp.similarproducts.domain.ProductDetail;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

/**
 * Caches the answers of the product API, "not found" included; failures are not cached.
 * Concurrent requests for the same product share a single call, and a slow call keeps
 * loading after the request that started it has given up, so the next one finds it cached.
 */
@Primary
@Component
public class CachedProductCatalog implements ProductCatalog {

	private final AsyncLoadingCache<String, Optional<List<String>>> similarIds;
	private final AsyncLoadingCache<String, Optional<ProductDetail>> products;

	public CachedProductCatalog(ProductApiClient client, Executor applicationTaskExecutor,
			@Value("${product-api.cache.ttl}") Duration ttl,
			@Value("${product-api.cache.max-size}") long maxSize) {
		this.similarIds = cache(client::findSimilarIds, applicationTaskExecutor, ttl, maxSize);
		this.products = cache(client::findProduct, applicationTaskExecutor, ttl, maxSize);
	}

	@Override
	public Optional<List<String>> findSimilarIds(String productId) {
		return join(similarIds.get(productId));
	}

	@Override
	public Optional<ProductDetail> findProduct(String productId) {
		return join(products.get(productId));
	}

	private static <V> AsyncLoadingCache<String, V> cache(CacheLoader<String, V> loader, Executor executor,
			Duration ttl, long maxSize) {
		return Caffeine.newBuilder()
				.executor(executor)
				.expireAfterWrite(ttl)
				.maximumSize(maxSize)
				.buildAsync(loader);
	}

	// Callers get the client's own exception instead of the CompletionException that wraps it.
	private static <T> T join(CompletableFuture<T> load) {
		try {
			return load.join();
		}
		catch (CompletionException exception) {
			if (exception.getCause() instanceof RuntimeException cause) {
				throw cause;
			}
			throw exception;
		}
	}
}
