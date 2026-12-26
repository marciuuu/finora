package com.finora.infrastructure.web.finance;

import com.finora.application.finance.CreateTransactionCommand;
import com.finora.application.finance.CreateTransactionResult;
import com.finora.application.finance.CreateTransactionUseCase;
import com.finora.infrastructure.security.AuthenticatedUser;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

    public TransactionController(CreateTransactionUseCase createTransactionUseCase) {
        this.createTransactionUseCase = createTransactionUseCase;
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
}
