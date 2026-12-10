package dev.jsp.similarproducts.web;

import dev.jsp.similarproducts.application.SimilarProductsService;
import dev.jsp.similarproducts.domain.ProductDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
class SimilarProductsController {

	private final SimilarProductsService similarProductsService;

	SimilarProductsController(SimilarProductsService similarProductsService) {
		this.similarProductsService = similarProductsService;
	}

	@GetMapping("/product/{productId}/similar")
	List<ProductDetail> similarProducts(@PathVariable String productId) {
		return similarProductsService.findSimilarProducts(productId);
	}
}
