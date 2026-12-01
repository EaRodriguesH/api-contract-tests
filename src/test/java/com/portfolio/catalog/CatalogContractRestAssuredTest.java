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

import java.util.Map;

import static io.restassured.RestAssured.given;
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
