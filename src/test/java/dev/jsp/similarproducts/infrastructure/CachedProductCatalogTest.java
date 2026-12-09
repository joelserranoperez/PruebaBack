package dev.jsp.similarproducts.infrastructure;

import dev.jsp.similarproducts.domain.ProductDetail;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpServerErrorException;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class CachedProductCatalogTest {

	private static final ProductDetail SHIRT = new ProductDetail("1", "Shirt", new BigDecimal("9.99"), true);

	@Mock
	private ProductApiClient client;

	private CachedProductCatalog catalog;

	@BeforeEach
	void setUp() {
		// Loads run on the calling thread, so each call below sees the previous one finished.
		catalog = cachedCatalog(Runnable::run);
	}

	@Test
	void asksTheProductApiOnlyOncePerProduct() {
		given(client.findProduct("1")).willReturn(Optional.of(SHIRT));

		assertThat(catalog.findProduct("1")).contains(SHIRT);
		assertThat(catalog.findProduct("1")).contains(SHIRT);

		then(client).should(times(1)).findProduct("1");
	}

	@Test
	void remembersProductsThatDoNotExist() {
		given(client.findSimilarIds("99")).willReturn(Optional.empty());

		assertThat(catalog.findSimilarIds("99")).isEmpty();
		assertThat(catalog.findSimilarIds("99")).isEmpty();

		then(client).should(times(1)).findSimilarIds("99");
	}

	@Test
	void doesNotRememberFailuresAndKeepsTheOriginalError() {
		given(client.findProduct("1"))
				.willThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR))
				.willReturn(Optional.of(SHIRT));

		assertThatThrownBy(() -> catalog.findProduct("1")).isInstanceOf(HttpServerErrorException.class);
		assertThat(catalog.findProduct("1")).contains(SHIRT);
	}

	@Test
	void concurrentRequestsShareTheCallInProgress() throws Exception {
		CachedProductCatalog asyncCatalog = cachedCatalog(Executors.newVirtualThreadPerTaskExecutor());
		CountDownLatch productApiAnswers = new CountDownLatch(1);
		given(client.findProduct("1")).willAnswer(invocation -> {
			productApiAnswers.await();
			return Optional.of(SHIRT);
		});

		try (ExecutorService requests = Executors.newVirtualThreadPerTaskExecutor()) {
			Future<Optional<ProductDetail>> first = requests.submit(() -> asyncCatalog.findProduct("1"));
			Future<Optional<ProductDetail>> second = requests.submit(() -> asyncCatalog.findProduct("1"));
			Thread.sleep(200);

			assertThat(first).isNotDone();
			assertThat(second).isNotDone();
			then(client).should(times(1)).findProduct("1");

			productApiAnswers.countDown();
			assertThat(first.get()).contains(SHIRT);
			assertThat(second.get()).contains(SHIRT);
		}
	}

	private CachedProductCatalog cachedCatalog(Executor executor) {
		return new CachedProductCatalog(client, executor, Duration.ofMinutes(1), 100);
	}
}
