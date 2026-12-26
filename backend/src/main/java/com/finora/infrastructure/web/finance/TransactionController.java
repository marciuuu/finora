package com.finora.infrastructure.web.finance;

import com.finora.application.finance.CreateTransactionCommand;
import com.finora.application.finance.CreateTransactionResult;
import com.finora.application.finance.CreateTransactionUseCase;
import com.finora.application.finance.DeleteTransactionUseCase;
import com.finora.application.finance.GetTransactionUseCase;
import com.finora.application.finance.ListTransactionsQuery;
import com.finora.application.finance.ListTransactionsUseCase;
import com.finora.application.finance.TransactionPageView;
import com.finora.application.finance.TransactionView;
import com.finora.application.finance.UpdateTransactionCommand;
import com.finora.application.finance.UpdateTransactionUseCase;
import com.finora.infrastructure.security.AuthenticatedUser;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {

    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    public static final String IDEMPOTENCY_REPLAYED_HEADER = "Idempotency-Replayed";

    private final CreateTransactionUseCase createTransactionUseCase;
    private final ListTransactionsUseCase listTransactionsUseCase;
    private final GetTransactionUseCase getTransactionUseCase;
    private final UpdateTransactionUseCase updateTransactionUseCase;
    private final DeleteTransactionUseCase deleteTransactionUseCase;

    public TransactionController(
            CreateTransactionUseCase createTransactionUseCase,
            ListTransactionsUseCase listTransactionsUseCase,
            GetTransactionUseCase getTransactionUseCase,
            UpdateTransactionUseCase updateTransactionUseCase,
            DeleteTransactionUseCase deleteTransactionUseCase
    ) {
        this.createTransactionUseCase = createTransactionUseCase;
        this.listTransactionsUseCase = listTransactionsUseCase;
        this.getTransactionUseCase = getTransactionUseCase;
        this.updateTransactionUseCase = updateTransactionUseCase;
        this.deleteTransactionUseCase = deleteTransactionUseCase;
    }

    @PostMapping
    public ResponseEntity<TransactionResponse> createTransaction(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey,
            @RequestBody CreateTransactionRequest request
    ) {
        CreateTransactionCommand command = new CreateTransactionCommand(
                principal.userId(),
                idempotencyKey,
                request.type(),
                request.amount(),
                request.categoryId(),
                request.occurredAt(),
                request.description()
        );
        CreateTransactionResult result = createTransactionUseCase.execute(command);
        ResponseEntity.BodyBuilder responseBuilder = ResponseEntity.status(HttpStatus.CREATED);
        if (result.replayed()) {
            responseBuilder.header(IDEMPOTENCY_REPLAYED_HEADER, "true");
        }
        return responseBuilder.body(TransactionResponse.from(result.transaction()));
    }

    @GetMapping
    public ResponseEntity<TransactionPageResponse> listTransactions(
            @AuthenticationPrincipal AuthenticatedUser principal,
            TransactionListParams params
    ) {
        ListTransactionsQuery query = new ListTransactionsQuery(
                principal.userId(),
                params.from(),
                params.to(),
                params.categoryId(),
                params.type(),
                params.page(),
                params.size()
        );
        TransactionPageView page = listTransactionsUseCase.execute(query);
        return ResponseEntity.ok(TransactionPageResponse.from(page));
    }

    @GetMapping("/{id}")
    public ResponseEntity<TransactionResponse> getTransaction(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id
    ) {
        TransactionView view = getTransactionUseCase.execute(principal.userId(), id);
        return ResponseEntity.ok(TransactionResponse.from(view));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<TransactionResponse> updateTransaction(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id,
            @RequestBody UpdateTransactionRequest request
    ) {
        UpdateTransactionCommand command = new UpdateTransactionCommand(
                principal.userId(),
                id,
                request.type(),
                request.amount(),
                request.categoryId(),
                request.occurredAt(),
                request.description()
        );
        TransactionView updated = updateTransactionUseCase.execute(command);
        return ResponseEntity.ok(TransactionResponse.from(updated));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTransaction(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id
    ) {
        deleteTransactionUseCase.execute(principal.userId(), id);
        return ResponseEntity.noContent().build();
    }
}
