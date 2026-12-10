package dev.jsp.similarproducts.infrastructure;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import dev.jsp.similarproducts.domain.ProductDetail;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.notFound;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductApiClientTest {

	@RegisterExtension
	static WireMockExtension productApi = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort())
			.build();

	private ProductApiClient client;

	@BeforeEach
	void setUp() {
		var properties = new ProductApiProperties(productApi.baseUrl(), Duration.ofSeconds(1), Duration.ofMillis(500));
		client = new ProductApiClient(RestClient.builder(), properties);
	}

	@Test
	void readsSimilarIdsEvenWhenTheyComeAsNumbers() {
		productApi.stubFor(get("/product/1/similarids").willReturn(okJson("[2,3,4]")));

		assertThat(client.findSimilarIds("1")).contains(List.of("2", "3", "4"));
	}

	@Test
	void readsProductDetail() {
		productApi.stubFor(get("/product/1").willReturn(okJson("""
				{"id":"1","name":"Shirt","price":9.99,"availability":true}""")));

		assertThat(client.findProduct("1"))
				.contains(new ProductDetail("1", "Shirt", new BigDecimal("9.99"), true));
	}

	@Test
	void returnsEmptyWhenTheProductDoesNotExist() {
		productApi.stubFor(get("/product/5").willReturn(notFound()));
		productApi.stubFor(get("/product/5/similarids").willReturn(notFound()));

		assertThat(client.findProduct("5")).isEmpty();
		assertThat(client.findSimilarIds("5")).isEmpty();
	}

	@Test
	void failsWhenTheProductApiFails() {
		productApi.stubFor(get("/product/6").willReturn(serverError()));

		assertThatThrownBy(() -> client.findProduct("6")).isInstanceOf(HttpServerErrorException.class);
	}

	@Test
	void givesUpWhenTheProductApiTakesLongerThanTheReadTimeout() {
		productApi.stubFor(get("/product/10000").willReturn(okJson("""
				{"id":"10000","name":"Leather jacket","price":89.99,"availability":true}""")
				.withFixedDelay(2_000)));

		assertThatThrownBy(() -> client.findProduct("10000")).isInstanceOf(ResourceAccessException.class);
	}
}
