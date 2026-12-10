package dev.jsp.similarproducts.application;

import dev.jsp.similarproducts.domain.ProductDetail;

import java.util.List;
import java.util.Optional;

public interface ProductCatalog {

	/**
	 * Ids of the products similar to the given one, ordered by similarity.
	 * Empty when the product does not exist.
	 */
	Optional<List<String>> findSimilarIds(String productId);

	Optional<ProductDetail> findProduct(String productId);
}
