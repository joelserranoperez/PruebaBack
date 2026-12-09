package dev.jsp.similarproducts.domain;

public class ProductNotFoundException extends RuntimeException {

	public ProductNotFoundException(String productId) {
		super("Product " + productId + " not found");
	}
}
