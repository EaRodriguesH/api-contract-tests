package com.portfolio.catalog;

import com.atlassian.oai.validator.OpenApiInteractionValidator;
import com.atlassian.oai.validator.model.Request;
import com.atlassian.oai.validator.model.SimpleResponse;
import com.atlassian.oai.validator.report.ValidationReport;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies that the OpenAPI contract validator genuinely fails when API responses
 * diverge from {@code openapi/catalog-api.yaml} (missing field, wrong type, undeclared field, or wrong media type).
 */
class ContractDriftDetectionTest {

    private static OpenApiInteractionValidator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = OpenApiInteractionValidator.createForSpecificationUrl("openapi/catalog-api.yaml").build();
    }

    @Test
    void shouldFailWhenRequiredFieldIsRemovedFromResponse() {
        String missingPriceJson = """
                {
                  "id": 1,
                  "sku": "SKU-100",
                  "name": "Mouse",
                  "category": "Peripherals",
                  "currency": "USD",
                  "active": true,
                  "createdAt": "2026-12-01T10:00:00Z",
                  "updatedAt": "2026-12-01T10:00:00Z"
                }
                """;

        ValidationReport report = validator.validateResponse(
                "/api/v1/products/1",
                Request.Method.GET,
                SimpleResponse.Builder.ok()
                        .withContentType("application/json")
                        .withBody(missingPriceJson)
                        .build());

        assertThat(report.hasErrors()).isTrue();
        assertThat(report.getMessages().toString()).contains("priceCents");
    }

    @Test
    void shouldFailWhenFieldTypeChangesFromIntegerToString() {
        String wrongTypeJson = """
                {
                  "id": 1,
                  "sku": "SKU-100",
                  "name": "Mouse",
                  "category": "Peripherals",
                  "priceCents": "1990",
                  "currency": "USD",
                  "active": true,
                  "createdAt": "2026-12-01T10:00:00Z",
                  "updatedAt": "2026-12-01T10:00:00Z"
                }
                """;

        ValidationReport report = validator.validateResponse(
                "/api/v1/products/1",
                Request.Method.GET,
                SimpleResponse.Builder.ok()
                        .withContentType("application/json")
                        .withBody(wrongTypeJson)
                        .build());

        assertThat(report.hasErrors()).isTrue();
        assertThat(report.getMessages().toString()).contains("priceCents");
    }

    @Test
    void shouldFailWhenUndeclaredFieldIsAddedToResponse() {
        String extraFieldJson = """
                {
                  "id": 1,
                  "sku": "SKU-100",
                  "name": "Mouse",
                  "category": "Peripherals",
                  "priceCents": 1990,
                  "currency": "USD",
                  "active": true,
                  "createdAt": "2026-12-01T10:00:00Z",
                  "updatedAt": "2026-12-01T10:00:00Z",
                  "internalCostCents": 700
                }
                """;

        ValidationReport report = validator.validateResponse(
                "/api/v1/products/1",
                Request.Method.GET,
                SimpleResponse.Builder.ok()
                        .withContentType("application/json")
                        .withBody(extraFieldJson)
                        .build());

        assertThat(report.hasErrors()).isTrue();
        assertThat(report.getMessages().toString()).contains("internalCostCents");
    }

    @Test
    void shouldFailWhenErrorResponseIsNotProblemDetail() {
        String nonProblemJson = """
                {"error": "Not Found"}
                """;

        ValidationReport report = validator.validateResponse(
                "/api/v1/products/999",
                Request.Method.GET,
                SimpleResponse.Builder.notFound()
                        .withContentType("application/json")
                        .withBody(nonProblemJson)
                        .build());

        assertThat(report.hasErrors()).isTrue();
    }
}
