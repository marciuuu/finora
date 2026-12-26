package com.finora;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finora.infrastructure.web.CorrelationIdFilter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest(classes = FinoraApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("bootstrap-test")
@Import(FinoraApplicationBootstrapTest.TestProbeControllerConfig.class)
class FinoraApplicationBootstrapTest {

    @MockitoBean
    private JdbcClient jdbcClient;

    @MockitoBean
    private TransactionOperations transactionOperations;

    @MockitoBean
    private PlatformTransactionManager transactionManager;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void contextLoadsWithoutJpaOrHibernateOnClasspath() {
        ClassLoader classLoader = getClass().getClassLoader();
        assertThat(ClassUtils.isPresent("jakarta.persistence.EntityManagerFactory", classLoader)).isFalse();
        assertThat(ClassUtils.isPresent("org.hibernate.SessionFactory", classLoader)).isFalse();
    }

    @Test
    void actuatorHealthReturnsUpWithoutInternalDetails() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist())
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    @Test
    void correlationIdHeaderIsEchoedWhenValid() throws Exception {
        String expectedCorrelationId = "req-corr-12345";

        mockMvc.perform(get("/actuator/health")
                        .header(CorrelationIdFilter.HEADER_NAME, expectedCorrelationId))
                .andExpect(status().isOk())
                .andExpect(header().string(CorrelationIdFilter.HEADER_NAME, expectedCorrelationId));
    }

    @Test
    void correlationIdHeaderIsGeneratedWhenMissingOrUnsafe() throws Exception {
        MvcResult missingResult = mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andReturn();
        String generatedWhenMissing = missingResult.getResponse().getHeader(CorrelationIdFilter.HEADER_NAME);
        assertThat(generatedWhenMissing).isNotBlank();
        assertThat(UUID.fromString(generatedWhenMissing)).isNotNull();

        MvcResult unsafeResult = mockMvc.perform(get("/actuator/health")
                        .header(CorrelationIdFilter.HEADER_NAME, "bad value with spaces/../../"))
                .andExpect(status().isOk())
                .andReturn();
        String generatedWhenUnsafe = unsafeResult.getResponse().getHeader(CorrelationIdFilter.HEADER_NAME);
        assertThat(generatedWhenUnsafe).isNotBlank();
        assertThat(UUID.fromString(generatedWhenUnsafe)).isNotNull();
    }

    @Test
    void correlationIdHeaderRespectsBoundaryLengthAndTrimsWhitespace() throws Exception {
        String maxValidId = "a".repeat(64);
        String tooLongId = "a".repeat(65);

        mockMvc.perform(get("/actuator/health")
                        .header(CorrelationIdFilter.HEADER_NAME, maxValidId))
                .andExpect(status().isOk())
                .andExpect(header().string(CorrelationIdFilter.HEADER_NAME, maxValidId));

        mockMvc.perform(get("/actuator/health")
                        .header(CorrelationIdFilter.HEADER_NAME, "  req-trim-01  "))
                .andExpect(status().isOk())
                .andExpect(header().string(CorrelationIdFilter.HEADER_NAME, "req-trim-01"));

        MvcResult tooLongResult = mockMvc.perform(get("/actuator/health")
                        .header(CorrelationIdFilter.HEADER_NAME, tooLongId))
                .andExpect(status().isOk())
                .andReturn();
        String generatedWhenTooLong = tooLongResult.getResponse().getHeader(CorrelationIdFilter.HEADER_NAME);
        assertThat(generatedWhenTooLong).isNotEqualTo(tooLongId);
        assertThat(UUID.fromString(generatedWhenTooLong)).isNotNull();

        MvcResult blankResult = mockMvc.perform(get("/actuator/health")
                        .header(CorrelationIdFilter.HEADER_NAME, "   "))
                .andExpect(status().isOk())
                .andReturn();
        String generatedWhenBlank = blankResult.getResponse().getHeader(CorrelationIdFilter.HEADER_NAME);
        assertThat(generatedWhenBlank).isNotBlank();
        assertThat(UUID.fromString(generatedWhenBlank)).isNotNull();
    }

    @Test
    void unauthenticatedRouteReturnsProblemDetailWithCorrelationId() throws Exception {
        String correlationId = "auth-check-001";

        mockMvc.perform(get("/api/v1/nonexistent")
                        .header(CorrelationIdFilter.HEADER_NAME, correlationId))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(CorrelationIdFilter.HEADER_NAME, correlationId))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.correlationId").value(correlationId))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    @WithMockUser
    void unknownRouteReturns404ProblemDetailWithoutStackTrace() throws Exception {
        String correlationId = "not-found-001";

        mockMvc.perform(get("/api/v1/nonexistent")
                        .header(CorrelationIdFilter.HEADER_NAME, correlationId))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(CorrelationIdFilter.HEADER_NAME, correlationId))
                .andExpect(jsonPath("$.type").value("https://finora.app/errors/resource-not-found"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.instance").value("/api/v1/nonexistent"))
                .andExpect(jsonPath("$.correlationId").value(correlationId))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    @WithMockUser
    void validationErrorReturns400ProblemDetailWithFieldErrors() throws Exception {
        String correlationId = "validation-001";

        mockMvc.perform(post("/test-probes/validate")
                        .header(CorrelationIdFilter.HEADER_NAME, correlationId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://finora.app/errors/validation-error"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.correlationId").value(correlationId))
                .andExpect(jsonPath("$.errors[0].field").value("name"))
                .andExpect(jsonPath("$.errors[0].message").value("Informe um nome."))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    @WithMockUser
    void unexpectedExceptionReturns500ProblemDetailWithoutLeakingDetails() throws Exception {
        String correlationId = "server-err-001";

        MvcResult result = mockMvc.perform(get("/test-probes/boom")
                        .header(CorrelationIdFilter.HEADER_NAME, correlationId))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.correlationId").value(correlationId))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContain("sensitive-internal-detail");
        assertThat(body).doesNotContain("IllegalStateException");
    }

    @Test
    @WithMockUser
    void unsupportedMediaTypeReturns415ProblemDetail() throws Exception {
        String correlationId = "media-type-001";

        mockMvc.perform(post("/test-probes/validate")
                        .header(CorrelationIdFilter.HEADER_NAME, correlationId)
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("plain text"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(415))
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"))
                .andExpect(jsonPath("$.correlationId").value(correlationId))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    @WithMockUser
    void accessDeniedReturns403ProblemDetail() throws Exception {
        String correlationId = "forbidden-001";

        mockMvc.perform(get("/test-probes/forbidden")
                        .header(CorrelationIdFilter.HEADER_NAME, correlationId))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.correlationId").value(correlationId))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    @WithMockUser
    void malformedJsonReturns400ProblemDetailWithoutLeakingParserDetails() throws Exception {
        String correlationId = "malformed-json-001";

        MvcResult result = mockMvc.perform(post("/test-probes/validate")
                        .header(CorrelationIdFilter.HEADER_NAME, correlationId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(CorrelationIdFilter.HEADER_NAME, correlationId))
                .andExpect(jsonPath("$.type").value("https://finora.app/errors/bad-request"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.correlationId").value(correlationId))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContain("JsonParseException");
        assertThat(body).doesNotContain("HttpMessageNotReadableException");
    }

    @Test
    @WithMockUser
    void methodNotAllowedReturns405ProblemDetailWithoutStackTrace() throws Exception {
        String correlationId = "method-not-allowed-001";

        mockMvc.perform(get("/test-probes/validate")
                        .header(CorrelationIdFilter.HEADER_NAME, correlationId))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(CorrelationIdFilter.HEADER_NAME, correlationId))
                .andExpect(jsonPath("$.type").value("https://finora.app/errors/method-not-allowed"))
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
                .andExpect(jsonPath("$.correlationId").value(correlationId))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @TestConfiguration
    static class TestProbeControllerConfig {

        @RestController
        static class TestProbeController {

            record SamplePayload(@NotBlank(message = "Informe um nome.") String name) {
            }

            @PostMapping(value = "/test-probes/validate", consumes = MediaType.APPLICATION_JSON_VALUE)
            String validate(@Valid @RequestBody SamplePayload payload) {
                return payload.name();
            }

            @GetMapping("/test-probes/forbidden")
            String forbidden() {
                throw new AccessDeniedException("restricted");
            }

            @GetMapping("/test-probes/boom")
            String boom() {
                throw new IllegalStateException("sensitive-internal-detail");
            }
        }
    }
}
