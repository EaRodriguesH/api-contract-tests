package com.portfolio.catalog;

import com.atlassian.oai.validator.OpenApiInteractionValidator;
import com.atlassian.oai.validator.report.LevelResolver;
import com.atlassian.oai.validator.report.ValidationReport;
import com.atlassian.oai.validator.restassured.OpenApiValidationFilter;
import com.portfolio.catalog.repository.ProductRepository;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CatalogContractRestAssuredTest {

    private static OpenApiValidationFilter strictContractFilter;
    private static OpenApiValidationFilter responseOnlyContractFilter;

    @LocalServerPort
    private int port;

    @Autowired
    private ProductRepository productRepository;

    @BeforeAll
    static void initValidators() {
        strictContractFilter = new OpenApiValidationFilter(
                OpenApiInteractionValidator.createForSpecificationUrl("openapi/catalog-api.yaml").build());

        responseOnlyContractFilter = new OpenApiValidationFilter(
                OpenApiInteractionValidator.createForSpecificationUrl("openapi/catalog-api.yaml")
                        .withLevelResolver(LevelResolver.create()
                                .withLevel("validation.request", ValidationReport.Level.IGNORE)
                                .build())
                        .build());
    }

    @BeforeEach
    void setUp() {
        RestAssured.port = port;
        productRepository.deleteAll();
    }

    @Test
    void shouldCreateAndRetrieveProductMatchingOpenApiContract() {
        Number id = given()
                .filter(strictContractFilter)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "sku", "kb-mech-01",
                        "name", "Mechanical Keyboard",
                        "category", "Peripherals",
                        "priceCents", 12990,
                        "currency", "USD"))
                .when()
                .post("/api/v1/products")
                .then()
                .statusCode(201)
                .header("Location", containsString("/api/v1/products/"))
                .body("id", notNullValue())
                .body("sku", equalTo("KB-MECH-01"))
                .body("priceCents", equalTo(12990))
                .body("active", equalTo(true))
                .extract()
                .path("id");

        given()
                .filter(strictContractFilter)
                .when()
                .get("/api/v1/products/{id}", id.longValue())
                .then()
                .statusCode(200)
                .body("sku", equalTo("KB-MECH-01"))
                .body("name", equalTo("Mechanical Keyboard"));
    }

    @Test
    void shouldPaginateFilterAndSortProductsMatchingOpenApiContract() {
        seedProduct("SKU-001", "USB-C Cable", "Accessories", 990, "USD");
        seedProduct("SKU-002", "Laptop Stand", "Accessories", 3500, "USD");
        seedProduct("SKU-003", "4K Monitor", "Displays", 29900, "USD");
        seedProduct("SKU-004", "Webcam HD", "Accessories", 5900, "USD");
        seedProduct("SKU-005", "Portable Monitor", "Displays", 18900, "USD");

        given()
                .filter(strictContractFilter)
                .queryParam("page", 0)
                .queryParam("size", 2)
                .queryParam("sortBy", "priceCents")
                .when()
                .get("/api/v1/products")
                .then()
                .statusCode(200)
                .body("content", hasSize(2))
                .body("page", equalTo(0))
                .body("size", equalTo(2))
                .body("totalElements", equalTo(5))
                .body("totalPages", equalTo(3))
                .body("content[0].sku", equalTo("SKU-001"))
                .body("content[1].sku", equalTo("SKU-002"));

        given()
                .filter(strictContractFilter)
                .queryParam("category", "Displays")
                .queryParam("page", 0)
                .queryParam("size", 10)
                .queryParam("sortBy", "priceCents")
                .when()
                .get("/api/v1/products")
                .then()
                .statusCode(200)
                .body("content", hasSize(2))
                .body("totalElements", equalTo(2))
                .body("content[0].sku", equalTo("SKU-005"))
                .body("content[1].sku", equalTo("SKU-003"));
    }

    @Test
    void shouldUpdateAndDeleteProductMatchingOpenApiContract() {
        long id = seedProduct("SKU-UPD-1", "Desk Lamp", "Office", 4500, "USD");

        given()
                .filter(strictContractFilter)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "name", "LED Desk Lamp",
                        "category", "Office",
                        "priceCents", 4990,
                        "active", false))
                .when()
                .put("/api/v1/products/{id}", id)
                .then()
                .statusCode(200)
                .body("name", equalTo("LED Desk Lamp"))
                .body("priceCents", equalTo(4990))
                .body("active", equalTo(false));

        given()
                .filter(strictContractFilter)
                .when()
                .delete("/api/v1/products/{id}", id)
                .then()
                .statusCode(204);

        given()
                .filter(strictContractFilter)
                .when()
                .get("/api/v1/products/{id}", id)
                .then()
                .statusCode(404)
                .contentType(containsString("application/problem+json"))
                .body("title", equalTo("Resource Not Found"))
                .body("status", equalTo(404));
    }

    @Test
    void shouldReturnProblemDetailForDuplicateSkuMatchingContract() {
        seedProduct("SKU-DUP-1", "Mouse Pad", "Accessories", 1500, "USD");

        given()
                .filter(strictContractFilter)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "sku", "SKU-DUP-1",
                        "name", "Another Mouse Pad",
                        "category", "Accessories",
                        "priceCents", 1800,
                        "currency", "USD"))
                .when()
                .post("/api/v1/products")
                .then()
                .statusCode(409)
                .contentType(containsString("application/problem+json"))
                .body("title", equalTo("Duplicate SKU"))
                .body("status", equalTo(409));
    }

    @Test
    void shouldReturnProblemDetailForValidationAndQueryErrors() {
        given()
                .filter(responseOnlyContractFilter)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "sku", "A",
                        "name", "  x  ",
                        "category", "Tech",
                        "priceCents", 0,
                        "currency", "US"))
                .when()
                .post("/api/v1/products")
                .then()
                .statusCode(400)
                .contentType(containsString("application/problem+json"))
                .body("title", equalTo("Validation Error"))
                .body("errors.sku", notNullValue())
                .body("errors.name", notNullValue())
                .body("errors.priceCents", notNullValue());

        given()
                .filter(responseOnlyContractFilter)
                .queryParam("sortBy", "nonExistentColumn")
                .when()
                .get("/api/v1/products")
                .then()
                .statusCode(400)
                .contentType(containsString("application/problem+json"))
                .body("title", equalTo("Invalid Request"));

        given()
                .filter(responseOnlyContractFilter)
                .queryParam("size", 500)
                .when()
                .get("/api/v1/products")
                .then()
                .statusCode(400)
                .contentType(containsString("application/problem+json"))
                .body("status", equalTo(400));
    }

    @Test
    void shouldReturnProblemDetailForClientProtocolErrorsInsteadOf500() {
        given()
                .contentType(ContentType.JSON)
                .body("{malformed-json")
                .when()
                .post("/api/v1/products")
                .then()
                .statusCode(400)
                .contentType(containsString("application/problem+json"))
                .body("title", equalTo("Malformed Request"));

        given()
                .when()
                .delete("/api/v1/products")
                .then()
                .statusCode(405)
                .contentType(containsString("application/problem+json"))
                .body("status", equalTo(405));

        given()
                .contentType(ContentType.TEXT)
                .body("plain text")
                .when()
                .post("/api/v1/products")
                .then()
                .statusCode(415)
                .contentType(containsString("application/problem+json"))
                .body("status", equalTo(415));
    }

    @Test
    void shouldServeOpenApiSpecificationDocument() {
        given()
                .when()
                .get("/openapi.yaml")
                .then()
                .statusCode(200)
                .body(containsString("openapi: 3.0.3"))
                .body(containsString("/api/v1/products"));
    }

    @Test
    void shouldReturn404ProblemDetailForMissingProductOnPutAndDelete() {
        given()
                .filter(strictContractFilter)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "name", "Ghost Product",
                        "category", "Office",
                        "priceCents", 1000,
                        "active", true))
                .when()
                .put("/api/v1/products/{id}", 999999L)
                .then()
                .statusCode(404)
                .contentType(containsString("application/problem+json"))
                .body("title", equalTo("Resource Not Found"));

        given()
                .filter(strictContractFilter)
                .when()
                .delete("/api/v1/products/{id}", 999999L)
                .then()
                .statusCode(404)
                .contentType(containsString("application/problem+json"))
                .body("title", equalTo("Resource Not Found"));

        given()
                .filter(responseOnlyContractFilter)
                .when()
                .delete("/api/v1/products/{id}", 0L)
                .then()
                .statusCode(400)
                .contentType(containsString("application/problem+json"))
                .body("title", equalTo("Invalid Request"));
    }

    @Test
    void shouldRejectContractViolationsInRequestPayloadsAndBoundaries() {
        // Extra undeclared field (additionalProperties: false)
        given()
                .filter(responseOnlyContractFilter)
                .contentType(ContentType.JSON)
                .body("""
                        {"sku":"SKU-EXTRA","name":"Keyboard","category":"Tech","priceCents":1000,"currency":"USD","extraField":"nope"}
                        """)
                .when()
                .post("/api/v1/products")
                .then()
                .statusCode(400)
                .contentType(containsString("application/problem+json"));

        // Float truncated to integer
        given()
                .filter(responseOnlyContractFilter)
                .contentType(ContentType.JSON)
                .body("""
                        {"sku":"SKU-FLOAT","name":"Keyboard","category":"Tech","priceCents":1.99,"currency":"USD"}
                        """)
                .when()
                .post("/api/v1/products")
                .then()
                .statusCode(400)
                .contentType(containsString("application/problem+json"));

        // String coerced to integer
        given()
                .filter(responseOnlyContractFilter)
                .contentType(ContentType.JSON)
                .body("""
                        {"sku":"SKU-STR","name":"Keyboard","category":"Tech","priceCents":"100","currency":"USD"}
                        """)
                .when()
                .post("/api/v1/products")
                .then()
                .statusCode(400)
                .contentType(containsString("application/problem+json"));

        // Lowercase currency violates ^[A-Z]{3}$
        given()
                .filter(responseOnlyContractFilter)
                .contentType(ContentType.JSON)
                .body("""
                        {"sku":"SKU-LOW","name":"Keyboard","category":"Tech","priceCents":1000,"currency":"usd"}
                        """)
                .when()
                .post("/api/v1/products")
                .then()
                .statusCode(400)
                .contentType(containsString("application/problem+json"))
                .body("errors.currency", notNullValue());

        // SKU exceeding maxLength 40
        given()
                .filter(responseOnlyContractFilter)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "sku", "S".repeat(41),
                        "name", "Keyboard",
                        "category", "Tech",
                        "priceCents", 1000,
                        "currency", "USD"))
                .when()
                .post("/api/v1/products")
                .then()
                .statusCode(400)
                .contentType(containsString("application/problem+json"))
                .body("errors.sku", notNullValue());

        // Extreme page number must return 400 instead of 500
        given()
                .filter(responseOnlyContractFilter)
                .queryParam("page", 2147483647)
                .when()
                .get("/api/v1/products")
                .then()
                .statusCode(400)
                .contentType(containsString("application/problem+json"));

        // Number and boolean coerced into string fields must be rejected
        given()
                .filter(responseOnlyContractFilter)
                .contentType(ContentType.JSON)
                .body("""
                        {"sku":123456,"name":12345,"category":true,"priceCents":1000,"currency":"USD"}
                        """)
                .when()
                .post("/api/v1/products")
                .then()
                .statusCode(400)
                .contentType(containsString("application/problem+json"));

        // Currency with surrounding whitespace violates ^[A-Z]{3}$
        given()
                .filter(responseOnlyContractFilter)
                .contentType(ContentType.JSON)
                .body("""
                        {"sku":"SKU-PAD","name":"Keyboard","category":"Tech","priceCents":1000,"currency":" USD "}
                        """)
                .when()
                .post("/api/v1/products")
                .then()
                .statusCode(400)
                .contentType(containsString("application/problem+json"))
                .body("errors.currency", notNullValue());

        // Name exceeding maxLength 120 on PUT must return 400
        long id = seedProduct("SKU-PUT-LIM", "Valid Name", "Office", 1000, "USD");
        given()
                .filter(responseOnlyContractFilter)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "name", "N".repeat(121),
                        "category", "Office",
                        "priceCents", 1000,
                        "active", true))
                .when()
                .put("/api/v1/products/{id}", id)
                .then()
                .statusCode(400)
                .contentType(containsString("application/problem+json"))
                .body("errors.name", notNullValue());
    }

    @Test
    void shouldHandleConcurrentPutUpdatesWith200Or409Never500() throws Exception {
        long id = seedProduct("SKU-CONC-1", "Concurrent Item", "Office", 2000, "USD");

        int threads = 12;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                final int idx = i;
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    return given()
                            .filter(strictContractFilter)
                            .contentType(ContentType.JSON)
                            .body(Map.of(
                                    "name", "Concurrent Item " + idx,
                                    "category", "Office",
                                    "priceCents", 2000 + idx,
                                    "active", true))
                            .when()
                            .put("/api/v1/products/{id}", id)
                            .statusCode();
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> f : futures) {
                statuses.add(f.get(15, TimeUnit.SECONDS));
            }
            assertThat(statuses).allSatisfy(code -> assertThat(code).isIn(200, 409));
            assertThat(statuses).contains(200);
        } finally {
            pool.shutdownNow();
        }
    }

    private long seedProduct(String sku, String name, String category, long priceCents, String currency) {
        Number id = given()
                .filter(strictContractFilter)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "sku", sku,
                        "name", name,
                        "category", category,
                        "priceCents", priceCents,
                        "currency", currency))
                .when()
                .post("/api/v1/products")
                .then()
                .statusCode(201)
                .extract()
                .path("id");
        return id.longValue();
    }
}
