package dev.jsp.similarproducts;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.notFound;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The catalog cache outlives each test, so every test asks for its own product
 * and the ids shared between tests always get the same stub.
 */
@SpringBootTest(properties = "similar-products.timeout=500ms")
@AutoConfigureMockMvc
class SimilarProductsApiTest {

	@RegisterExtension
	static WireMockExtension productApi = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort())
			.build();

	@DynamicPropertySource
	static void productApiProperties(DynamicPropertyRegistry registry) {
		registry.add("product-api.base-url", productApi::baseUrl);
	}

	@Autowired
	private MockMvcTester mvc;

	@Test
	void returnsTheDetailOfTheSimilarProducts() {
		productApi.stubFor(get("/product/1/similarids").willReturn(okJson("[2,3]")));
		stubProduct("2", "Dress", "19.99", true);
		stubProduct("3", "Blazer", "29.99", false);

		assertThat(mvc.get().uri("/product/1/similar"))
				.hasStatusOk()
				.bodyJson().isStrictlyEqualTo("""
						[
						  {"id":"2","name":"Dress","price":19.99,"availability":true},
						  {"id":"3","name":"Blazer","price":29.99,"availability":false}
						]""");
	}

	@Test
	void skipsSimilarProductsThatCannotBeLoaded() {
		productApi.stubFor(get("/product/4/similarids").willReturn(okJson("[2,5,6]")));
		stubProduct("2", "Dress", "19.99", true);
		productApi.stubFor(get("/product/5").willReturn(notFound()));
		productApi.stubFor(get("/product/6").willReturn(serverError()));

		assertThat(mvc.get().uri("/product/4/similar"))
				.hasStatusOk()
				.bodyJson().isStrictlyEqualTo("""
						[{"id":"2","name":"Dress","price":19.99,"availability":true}]""");
	}

	@Test
	void leavesOutSimilarProductsThatAreTooSlow() {
		productApi.stubFor(get("/product/2/similarids").willReturn(okJson("[3,1000]")));
		stubProduct("3", "Blazer", "29.99", false);
		productApi.stubFor(get("/product/1000").willReturn(okJson("""
				{"id":"1000","name":"Coat","price":89.99,"availability":true}""").withFixedDelay(2_000)));

		assertThat(mvc.get().uri("/product/2/similar"))
				.hasStatusOk()
				.bodyJson().isStrictlyEqualTo("""
						[{"id":"3","name":"Blazer","price":29.99,"availability":false}]""");
	}

	@Test
	void servesASlowProductOnceItHasArrived() throws InterruptedException {
		productApi.stubFor(get("/product/3/similarids").willReturn(okJson("[100]")));
		productApi.stubFor(get("/product/100").willReturn(okJson("""
				{"id":"100","name":"Trousers","price":49.99,"availability":false}""").withFixedDelay(1_000)));

		assertThat(mvc.get().uri("/product/3/similar")).hasStatusOk().bodyJson().isStrictlyEqualTo("[]");

		Thread.sleep(1_500);

		assertThat(mvc.get().uri("/product/3/similar"))
				.hasStatusOk()
				.bodyJson().isStrictlyEqualTo("""
						[{"id":"100","name":"Trousers","price":49.99,"availability":false}]""");
		productApi.verify(1, getRequestedFor(urlEqualTo("/product/100")));
	}

	@Test
	void returnsNotFoundForAnUnknownProduct() {
		productApi.stubFor(get("/product/99/similarids").willReturn(notFound()));

		assertThat(mvc.get().uri("/product/99/similar")).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void returnsBadGatewayWhenTheProductApiFails() {
		productApi.stubFor(get("/product/7/similarids").willReturn(serverError()));

		assertThat(mvc.get().uri("/product/7/similar")).hasStatus(HttpStatus.BAD_GATEWAY);
	}

	private static void stubProduct(String id, String name, String price, boolean availability) {
		productApi.stubFor(get("/product/" + id).willReturn(okJson("""
				{"id":"%s","name":"%s","price":%s,"availability":%s}""".formatted(id, name, price, availability))));
	}
}
