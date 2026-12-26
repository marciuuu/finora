package com.finora.infrastructure.web.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.finora.application.finance.CreateTransactionResult;
import com.finora.application.finance.CreateTransactionUseCase;
import com.finora.application.finance.DeleteTransactionUseCase;
import com.finora.application.finance.FieldPatch;
import com.finora.application.finance.GetTransactionUseCase;
import com.finora.application.finance.IdempotencyConflictException;
import com.finora.application.finance.InvalidIdempotencyKeyException;
import com.finora.application.finance.ListTransactionsQuery;
import com.finora.application.finance.ListTransactionsUseCase;
import com.finora.application.finance.TransactionCategoryView;
import com.finora.application.finance.TransactionNotFoundException;
import com.finora.application.finance.TransactionPageView;
import com.finora.application.finance.TransactionValidationException;
import com.finora.application.finance.TransactionView;
import com.finora.application.finance.UpdateTransactionCommand;
import com.finora.application.finance.UpdateTransactionUseCase;
import com.finora.application.finance.ValidationFailure;
import com.finora.domain.finance.IncompatibleCategoryTypeException;
import com.finora.domain.finance.TransactionType;
import com.finora.infrastructure.security.AuthenticatedUser;
import com.finora.infrastructure.security.CookieService;
import com.finora.infrastructure.web.GlobalExceptionHandler;
import com.finora.infrastructure.web.ProblemDetailFactory;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.http.converter.json.ProblemDetailJacksonMixin;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

class TransactionControllerTest {

    private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID TX_ID = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");

    private CreateTransactionUseCase createUseCase;
    private ListTransactionsUseCase listUseCase;
    private GetTransactionUseCase getUseCase;
    private UpdateTransactionUseCase updateUseCase;
    private DeleteTransactionUseCase deleteUseCase;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        createUseCase = mock(CreateTransactionUseCase.class);
        listUseCase = mock(ListTransactionsUseCase.class);
        getUseCase = mock(GetTransactionUseCase.class);
        updateUseCase = mock(UpdateTransactionUseCase.class);
        deleteUseCase = mock(DeleteTransactionUseCase.class);
        CookieService cookieService = mock(CookieService.class);

        TransactionController controller = new TransactionController(
                createUseCase,
                listUseCase,
                getUseCase,
                updateUseCase,
                deleteUseCase
        );
        GlobalExceptionHandler exceptionHandler = new GlobalExceptionHandler(new ProblemDetailFactory(), cookieService);

        ObjectMapper objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        objectMapper.addMixIn(ProblemDetail.class, ProblemDetailJacksonMixin.class);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(exceptionHandler)
                .setCustomArgumentResolvers(new FixedAuthenticatedUserResolver())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(objectMapper))
                .build();
    }

    @Test
    void returns201CreatedWithoutReplayedHeaderOnFirstCreation() throws Exception {
        TransactionView view = sampleView();
        when(createUseCase.execute(any())).thenReturn(new CreateTransactionResult(view, false));

        mockMvc.perform(post("/api/v1/transactions")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "EXPENSE",
                                  "amount": "45.90",
                                  "categoryId": "%s",
                                  "occurredAt": "2026-04-12",
                                  "description": "Almoço"
                                }
                                """.formatted(CATEGORY_ID)))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Idempotency-Replayed"))
                .andExpect(jsonPath("$.id").value(TX_ID.toString()))
                .andExpect(jsonPath("$.amount").value("45.90"))
                .andExpect(jsonPath("$.currency").value("BRL"))
                .andExpect(jsonPath("$.category.name").value("Alimentação"));
    }

    @Test
    void returns201CreatedWithIdempotencyReplayedHeaderOnReplay() throws Exception {
        TransactionView view = sampleView();
        when(createUseCase.execute(any())).thenReturn(new CreateTransactionResult(view, true));

        mockMvc.perform(post("/api/v1/transactions")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "EXPENSE",
                                  "amount": "45.90",
                                  "categoryId": "%s",
                                  "occurredAt": "2026-04-12",
                                  "description": "Almoço"
                                }
                                """.formatted(CATEGORY_ID)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotency-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(TX_ID.toString()));
    }

    @Test
    void mapsValidationConflictAndIncompatibleCategoryToProblemDetail() throws Exception {
        doThrow(new TransactionValidationException(
                List.of(new ValidationFailure("amount", "Informe um valor maior que zero."))
        )).when(createUseCase).execute(any());

        mockMvc.perform(post("/api/v1/transactions")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("amount"))
                .andExpect(jsonPath("$.errors[0].message").value("Informe um valor maior que zero."));

        doThrow(new IncompatibleCategoryTypeException(
                "Categoria incompatível com o tipo de transação informado."
        )).when(createUseCase).execute(any());

        mockMvc.perform(post("/api/v1/transactions")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INCOMPATIBLE_CATEGORY_TYPE"));

        doThrow(IdempotencyConflictException.inProgress()).when(createUseCase).execute(any());

        mockMvc.perform(post("/api/v1/transactions")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_IN_PROGRESS"));

        doThrow(IdempotencyConflictException.differentPayload()).when(createUseCase).execute(any());

        mockMvc.perform(post("/api/v1/transactions")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD"));

        doThrow(new InvalidIdempotencyKeyException(
                "Cabeçalho Idempotency-Key inválido. Informe um UUID v4 válido."
        )).when(createUseCase).execute(any());

        mockMvc.perform(post("/api/v1/transactions")
                        .header("Idempotency-Key", "invalid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_IDEMPOTENCY_KEY"));
    }

    @Test
    void listsTransactionsForwardingAuthenticatedUserAndQueryParams() throws Exception {
        when(listUseCase.execute(any()))
                .thenReturn(new TransactionPageView(List.of(sampleView()), 1, 10, 15, 2));

        mockMvc.perform(get("/api/v1/transactions")
                        .param("from", "2026-04-01")
                        .param("to", "2026-04-30")
                        .param("categoryId", CATEGORY_ID.toString())
                        .param("type", "EXPENSE")
                        .param("page", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(TX_ID.toString()))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.totalElements").value(15))
                .andExpect(jsonPath("$.totalPages").value(2));

        ArgumentCaptor<ListTransactionsQuery> captor = ArgumentCaptor.forClass(ListTransactionsQuery.class);
        verify(listUseCase).execute(captor.capture());
        assertThat(captor.getValue()).isEqualTo(new ListTransactionsQuery(
                USER_ID, "2026-04-01", "2026-04-30", CATEGORY_ID.toString(), "EXPENSE", 1, 10
        ));
    }

    @Test
    void getsTransactionByIdAndMapsNotFoundTo404ProblemDetail() throws Exception {
        when(getUseCase.execute(USER_ID, TX_ID)).thenReturn(sampleView());

        mockMvc.perform(get("/api/v1/transactions/{id}", TX_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(TX_ID.toString()))
                .andExpect(jsonPath("$.amount").value("45.90"));

        UUID otherId = UUID.randomUUID();
        when(getUseCase.execute(USER_ID, otherId)).thenThrow(new TransactionNotFoundException());

        mockMvc.perform(get("/api/v1/transactions/{id}", otherId))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void patchesTransactionDistinguishingOmittedFieldsFromExplicitNull() throws Exception {
        when(updateUseCase.execute(any())).thenReturn(sampleView());

        mockMvc.perform(patch("/api/v1/transactions/{id}", TX_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": "99.50",
                                  "description": null
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(TX_ID.toString()));

        ArgumentCaptor<UpdateTransactionCommand> captor = ArgumentCaptor.forClass(UpdateTransactionCommand.class);
        verify(updateUseCase).execute(captor.capture());
        UpdateTransactionCommand command = captor.getValue();
        assertThat(command.userId()).isEqualTo(USER_ID);
        assertThat(command.transactionId()).isEqualTo(TX_ID);
        assertThat(command.type()).isEqualTo(FieldPatch.absent());
        assertThat(command.amount()).isEqualTo(FieldPatch.of("99.50"));
        assertThat(command.categoryId()).isEqualTo(FieldPatch.absent());
        assertThat(command.occurredAt()).isEqualTo(FieldPatch.absent());
        assertThat(command.description()).isEqualTo(FieldPatch.of(null));
    }

    @Test
    void deletesTransactionReturning204AndMapsMissingTo404() throws Exception {
        doNothing().when(deleteUseCase).execute(USER_ID, TX_ID);

        mockMvc.perform(delete("/api/v1/transactions/{id}", TX_ID))
                .andExpect(status().isNoContent());

        UUID missingId = UUID.randomUUID();
        doThrow(new TransactionNotFoundException()).when(deleteUseCase).execute(eq(USER_ID), eq(missingId));

        mockMvc.perform(delete("/api/v1/transactions/{id}", missingId))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void serializesContractFieldsWithoutInternalUserOrSoftDeleteMetadata() throws Exception {
        TransactionView view = sampleView();
        when(createUseCase.execute(any())).thenReturn(new CreateTransactionResult(view, false));

        mockMvc.perform(post("/api/v1/transactions")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "EXPENSE",
                                  "amount": "45.90",
                                  "categoryId": "%s",
                                  "occurredAt": "2026-04-12",
                                  "description": "Almoço"
                                }
                                """.formatted(CATEGORY_ID)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.occurredAt").value("2026-04-12"))
                .andExpect(jsonPath("$.category.iconKey").value("utensils"))
                .andExpect(jsonPath("$.userId").doesNotExist())
                .andExpect(jsonPath("$.deletedAt").doesNotExist());
    }

    @Test
    void mapsInvalidPathUuidListValidationAndPatchErrorsToProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/transactions/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        mockMvc.perform(patch("/api/v1/transactions/not-a-uuid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":\"10.00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        mockMvc.perform(delete("/api/v1/transactions/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        when(listUseCase.execute(any())).thenThrow(new TransactionValidationException(
                List.of(new ValidationFailure("size", "O tamanho da página deve estar entre 1 e 50."))
        ));
        mockMvc.perform(get("/api/v1/transactions").param("size", "51"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("size"));

        doThrow(new TransactionNotFoundException()).when(updateUseCase).execute(any());
        mockMvc.perform(patch("/api/v1/transactions/{id}", TX_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":\"10.00\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

        doThrow(new IncompatibleCategoryTypeException("Categoria incompatível com o tipo de transação informado."))
                .when(updateUseCase).execute(any());
        mockMvc.perform(patch("/api/v1/transactions/{id}", TX_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"INCOME\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INCOMPATIBLE_CATEGORY_TYPE"));
    }

    @Test
    void listsTransactionsWithoutLeakingUserIdOrDeletedAtFields() throws Exception {
        when(listUseCase.execute(any()))
                .thenReturn(new TransactionPageView(List.of(sampleView()), 0, 20, 1, 1));

        mockMvc.perform(get("/api/v1/transactions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].occurredAt").value("2026-04-12"))
                .andExpect(jsonPath("$.items[0].userId").doesNotExist())
                .andExpect(jsonPath("$.items[0].deletedAt").doesNotExist());
    }

    private TransactionView sampleView() {
        Instant now = Instant.parse("2026-04-12T15:30:00Z");
        return new TransactionView(
                TX_ID,
                TransactionType.EXPENSE,
                "45.90",
                "BRL",
                new TransactionCategoryView(CATEGORY_ID, "Alimentação", "utensils"),
                LocalDate.of(2026, 4, 12),
                "Almoço",
                now,
                now
        );
    }

    private static final class FixedAuthenticatedUserResolver implements HandlerMethodArgumentResolver {
        @Override
        public boolean supportsParameter(MethodParameter parameter) {
            return parameter.hasParameterAnnotation(AuthenticationPrincipal.class)
                    && AuthenticatedUser.class.isAssignableFrom(parameter.getParameterType());
        }

        @Override
        public Object resolveArgument(
                MethodParameter parameter,
                ModelAndViewContainer mavContainer,
                NativeWebRequest webRequest,
                WebDataBinderFactory binderFactory
        ) {
            return new AuthenticatedUser(USER_ID, "lucas@finora.app");
        }
    }
}
