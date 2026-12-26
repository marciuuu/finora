package com.finora.infrastructure.web;

import com.finora.application.auth.AuthenticatedUserNotFoundException;
import com.finora.application.auth.EmailAlreadyRegisteredException;
import com.finora.application.auth.InvalidCredentialsException;
import com.finora.application.auth.InvalidRefreshTokenException;
import com.finora.application.finance.IdempotencyConflictException;
import com.finora.application.finance.InvalidIdempotencyKeyException;
import com.finora.application.finance.TransactionNotFoundException;
import com.finora.application.finance.TransactionValidationException;
import com.finora.domain.DomainValidationException;
import com.finora.domain.finance.IncompatibleCategoryTypeException;
import com.finora.infrastructure.security.CookieService;
import com.finora.infrastructure.web.ProblemDetailFactory.ProblemSpec;
import com.finora.infrastructure.web.auth.MissingRequestedWithHeaderException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final ProblemDetailFactory problemDetailFactory;
    private final CookieService cookieService;

    public GlobalExceptionHandler(ProblemDetailFactory problemDetailFactory, CookieService cookieService) {
        this.problemDetailFactory = problemDetailFactory;
        this.cookieService = cookieService;
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        List<FieldErrorDetail> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(this::toFieldErrorDetail)
                .toList();
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.BAD_REQUEST,
                "validation-error",
                "VALIDATION_ERROR",
                "Dados inválidos",
                "Verifique os campos destacados."
        );
        return toObjectResponse(problemDetailFactory.create(spec, toServletRequest(request), errors), headers);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.BAD_REQUEST,
                "bad-request",
                "BAD_REQUEST",
                "Requisição inválida",
                "Não foi possível processar os dados informados."
        );
        return toObjectResponse(problemDetailFactory.create(spec, toServletRequest(request)), headers);
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(
            NoResourceFoundException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        return handleNotFoundInternal(headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleNoHandlerFoundException(
            NoHandlerFoundException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        return handleNotFoundInternal(headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpRequestMethodNotSupported(
            HttpRequestMethodNotSupportedException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.METHOD_NOT_ALLOWED,
                "method-not-allowed",
                "METHOD_NOT_ALLOWED",
                "Método não permitido",
                "O método HTTP utilizado não é suportado para esta rota."
        );
        return toObjectResponse(problemDetailFactory.create(spec, toServletRequest(request)), headers);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "unsupported-media-type",
                "UNSUPPORTED_MEDIA_TYPE",
                "Tipo de mídia não suportado",
                "O tipo de conteúdo enviado não é suportado por esta rota."
        );
        return toObjectResponse(problemDetailFactory.create(spec, toServletRequest(request)), headers);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex,
            @Nullable Object body,
            HttpHeaders headers,
            HttpStatusCode statusCode,
            WebRequest request
    ) {
        HttpStatus status = HttpStatus.resolve(statusCode.value());
        HttpStatus resolvedStatus = status != null ? status : HttpStatus.BAD_REQUEST;
        ProblemSpec spec = new ProblemSpec(
                resolvedStatus,
                resolvedStatus.name().toLowerCase().replace('_', '-'),
                resolvedStatus.name(),
                resolvedStatus.getReasonPhrase(),
                "Não foi possível processar a requisição."
        );
        return toObjectResponse(problemDetailFactory.create(spec, toServletRequest(request)), headers);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolation(
            ConstraintViolationException ex,
            HttpServletRequest request
    ) {
        List<FieldErrorDetail> errors = ex.getConstraintViolations().stream()
                .map(this::toFieldErrorDetail)
                .toList();
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.BAD_REQUEST,
                "validation-error",
                "VALIDATION_ERROR",
                "Dados inválidos",
                "Verifique os campos destacados."
        );
        return toProblemResponse(problemDetailFactory.create(spec, request, errors));
    }

    @ExceptionHandler({
        MethodArgumentTypeMismatchException.class,
        MissingRequestHeaderException.class
    })
    public ResponseEntity<ProblemDetail> handleBadRequest(
            Exception ex,
            HttpServletRequest request
    ) {
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.BAD_REQUEST,
                "bad-request",
                "BAD_REQUEST",
                "Requisição inválida",
                "Não foi possível processar os dados informados."
        );
        return toProblemResponse(problemDetailFactory.create(spec, request));
    }

    @ExceptionHandler(EmailAlreadyRegisteredException.class)
    public ResponseEntity<ProblemDetail> handleEmailAlreadyRegistered(
            EmailAlreadyRegisteredException ex,
            HttpServletRequest request
    ) {
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.CONFLICT,
                "email-already-registered",
                "EMAIL_ALREADY_REGISTERED",
                "E-mail já cadastrado",
                ex.getMessage()
        );
        return toProblemResponse(problemDetailFactory.create(spec, request));
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ProblemDetail> handleInvalidCredentials(
            InvalidCredentialsException ex,
            HttpServletRequest request
    ) {
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.UNAUTHORIZED,
                "invalid-credentials",
                "INVALID_CREDENTIALS",
                "Credenciais inválidas",
                ex.getMessage()
        );
        return toProblemResponse(problemDetailFactory.create(spec, request));
    }

    @ExceptionHandler(InvalidRefreshTokenException.class)
    public ResponseEntity<ProblemDetail> handleInvalidRefreshToken(
            InvalidRefreshTokenException ex,
            HttpServletRequest request
    ) {
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.UNAUTHORIZED,
                "invalid-refresh-token",
                "INVALID_REFRESH_TOKEN",
                "Sessão inválida",
                ex.getMessage()
        );
        ProblemDetail problem = problemDetailFactory.create(spec, request);
        return ResponseEntity.status(problem.getStatus())
                .header(HttpHeaders.SET_COOKIE, cookieService.clearRefreshCookie().toString())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    @ExceptionHandler(AuthenticatedUserNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleAuthenticatedUserNotFound(
            AuthenticatedUserNotFoundException ex,
            HttpServletRequest request
    ) {
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.UNAUTHORIZED,
                "unauthorized",
                "UNAUTHORIZED",
                "Não autenticado",
                "Sessão inválida."
        );
        return toProblemResponse(problemDetailFactory.create(spec, request));
    }

    @ExceptionHandler(MissingRequestedWithHeaderException.class)
    public ResponseEntity<ProblemDetail> handleMissingRequestedWithHeader(
            MissingRequestedWithHeaderException ex,
            HttpServletRequest request
    ) {
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.FORBIDDEN,
                "csrf-header-required",
                "CSRF_HEADER_REQUIRED",
                "Cabeçalho de segurança ausente",
                ex.getMessage()
        );
        return toProblemResponse(problemDetailFactory.create(spec, request));
    }

    @ExceptionHandler(TransactionNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleTransactionNotFound(
            TransactionNotFoundException ex,
            HttpServletRequest request
    ) {
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.NOT_FOUND,
                "resource-not-found",
                "RESOURCE_NOT_FOUND",
                "Recurso não encontrado",
                ex.getMessage()
        );
        return toProblemResponse(problemDetailFactory.create(spec, request));
    }

    @ExceptionHandler(TransactionValidationException.class)
    public ResponseEntity<ProblemDetail> handleTransactionValidation(
            TransactionValidationException ex,
            HttpServletRequest request
    ) {
        List<FieldErrorDetail> errors = ex.errors().stream()
                .map(error -> new FieldErrorDetail(error.field(), error.message()))
                .toList();
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.BAD_REQUEST,
                "validation-error",
                "VALIDATION_ERROR",
                "Dados inválidos",
                "Verifique os campos destacados."
        );
        return toProblemResponse(problemDetailFactory.create(spec, request, errors));
    }

    @ExceptionHandler(InvalidIdempotencyKeyException.class)
    public ResponseEntity<ProblemDetail> handleInvalidIdempotencyKey(
            InvalidIdempotencyKeyException ex,
            HttpServletRequest request
    ) {
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.BAD_REQUEST,
                "invalid-idempotency-key",
                "INVALID_IDEMPOTENCY_KEY",
                "Chave de idempotência inválida",
                ex.getMessage()
        );
        return toProblemResponse(problemDetailFactory.create(spec, request));
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    public ResponseEntity<ProblemDetail> handleIdempotencyConflict(
            IdempotencyConflictException ex,
            HttpServletRequest request
    ) {
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.CONFLICT,
                ex.typeSlug(),
                ex.code(),
                ex.title(),
                ex.getMessage()
        );
        return toProblemResponse(problemDetailFactory.create(spec, request));
    }

    @ExceptionHandler(IncompatibleCategoryTypeException.class)
    public ResponseEntity<ProblemDetail> handleIncompatibleCategoryType(
            IncompatibleCategoryTypeException ex,
            HttpServletRequest request
    ) {
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "incompatible-category-type",
                "INCOMPATIBLE_CATEGORY_TYPE",
                "Categoria incompatível",
                ex.getMessage()
        );
        return toProblemResponse(problemDetailFactory.create(spec, request));
    }

    @ExceptionHandler(DomainValidationException.class)
    public ResponseEntity<ProblemDetail> handleDomainValidation(
            DomainValidationException ex,
            HttpServletRequest request
    ) {
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.BAD_REQUEST,
                "validation-error",
                "VALIDATION_ERROR",
                "Dados inválidos",
                "Verifique os campos destacados."
        );
        return toProblemResponse(problemDetailFactory.create(spec, request));
    }

    @ExceptionHandler({AccessDeniedException.class, AuthenticationException.class})
    public void rethrowSecurityExceptions(RuntimeException ex) {
        throw ex;
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(
            Exception ex,
            HttpServletRequest request
    ) {
        if (ex instanceof ErrorResponse errorResponse) {
            HttpStatus status = HttpStatus.resolve(errorResponse.getStatusCode().value());
            HttpStatus resolvedStatus = status != null ? status : HttpStatus.INTERNAL_SERVER_ERROR;
            ProblemSpec spec = new ProblemSpec(
                    resolvedStatus,
                    resolvedStatus.name().toLowerCase().replace('_', '-'),
                    resolvedStatus.name(),
                    resolvedStatus.getReasonPhrase(),
                    "Não foi possível processar a requisição."
            );
            return toProblemResponse(problemDetailFactory.create(spec, request));
        }
        LOGGER.error("Unhandled server error on path={}", request.getRequestURI(), ex);
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "internal-error",
                "INTERNAL_SERVER_ERROR",
                "Erro interno do servidor",
                "Ocorreu um erro inesperado. Tente novamente mais tarde."
        );
        return toProblemResponse(problemDetailFactory.create(spec, request));
    }

    private ResponseEntity<Object> handleNotFoundInternal(HttpHeaders headers, WebRequest request) {
        ProblemSpec spec = new ProblemSpec(
                HttpStatus.NOT_FOUND,
                "resource-not-found",
                "RESOURCE_NOT_FOUND",
                "Recurso não encontrado",
                "O recurso solicitado não foi encontrado."
        );
        return toObjectResponse(problemDetailFactory.create(spec, toServletRequest(request)), headers);
    }

    private HttpServletRequest toServletRequest(WebRequest request) {
        if (request instanceof ServletWebRequest servletWebRequest) {
            return servletWebRequest.getRequest();
        }
        throw new IllegalStateException("Expected ServletWebRequest");
    }

    private FieldErrorDetail toFieldErrorDetail(FieldError fieldError) {
        String message = fieldError.getDefaultMessage() != null
                ? fieldError.getDefaultMessage()
                : "Valor inválido.";
        return new FieldErrorDetail(fieldError.getField(), message);
    }

    private FieldErrorDetail toFieldErrorDetail(ConstraintViolation<?> violation) {
        String path = violation.getPropertyPath() != null
                ? violation.getPropertyPath().toString()
                : "param";
        String message = violation.getMessage() != null
                ? violation.getMessage()
                : "Valor inválido.";
        return new FieldErrorDetail(path, message);
    }

    private ResponseEntity<ProblemDetail> toProblemResponse(ProblemDetail problem) {
        return ResponseEntity.status(problem.getStatus())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    private ResponseEntity<Object> toObjectResponse(ProblemDetail problem, HttpHeaders headers) {
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.putAll(headers);
        responseHeaders.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return new ResponseEntity<>(problem, responseHeaders, HttpStatusCode.valueOf(problem.getStatus()));
    }
}
