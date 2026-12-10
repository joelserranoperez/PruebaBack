package dev.jsp.similarproducts.application;

import dev.jsp.similarproducts.domain.ProductDetail;
import dev.jsp.similarproducts.domain.ProductNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class SimilarProductsServiceTest {

	private static final ProductDetail DRESS = new ProductDetail("2", "Dress", new BigDecimal("19.99"), true);
	private static final ProductDetail BLAZER = new ProductDetail("3", "Blazer", new BigDecimal("29.99"), false);
	private static final ProductDetail BOOTS = new ProductDetail("4", "Boots", new BigDecimal("39.99"), true);

	@Mock
	private ProductCatalog catalog;

	private SimilarProductsService service;

	@BeforeEach
	void setUp() {
		service = new SimilarProductsService(catalog, Executors.newVirtualThreadPerTaskExecutor());
	}

	@Test
	void keepsTheSimilarityOrderEvenIfTheFirstProductArrivesLast() {
		given(catalog.findSimilarIds("1")).willReturn(Optional.of(List.of("2", "3", "4")));
		given(catalog.findProduct("2")).willAnswer(invocation -> {
			Thread.sleep(100);
			return Optional.of(DRESS);
		});
		given(catalog.findProduct("3")).willReturn(Optional.of(BLAZER));
		given(catalog.findProduct("4")).willReturn(Optional.of(BOOTS));

		assertThat(service.findSimilarProducts("1")).containsExactly(DRESS, BLAZER, BOOTS);
	}

	@Test
	void failsWhenTheProductDoesNotExist() {
		given(catalog.findSimilarIds("99")).willReturn(Optional.empty());

		assertThatThrownBy(() -> service.findSimilarProducts("99"))
				.isInstanceOf(ProductNotFoundException.class);
	}

	@Test
	void skipsSimilarProductsThatDoNotExistOrFail() {
		given(catalog.findSimilarIds("4")).willReturn(Optional.of(List.of("2", "5", "6")));
		given(catalog.findProduct("2")).willReturn(Optional.of(DRESS));
		given(catalog.findProduct("5")).willReturn(Optional.empty());
		given(catalog.findProduct("6")).willThrow(new IllegalStateException("500 from the product API"));

		assertThat(service.findSimilarProducts("4")).containsExactly(DRESS);
	}
}
