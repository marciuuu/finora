package com.finora.infrastructure.web;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;

@Component
public class ProblemDetailFactory {

    private static final String ERROR_TYPE_BASE = "https://finora.app/errors/";

    public record ProblemSpec(HttpStatus status, String typeSlug, String code, String title, String detail) {
    }

    public ProblemDetail create(ProblemSpec spec, HttpServletRequest request) {
        return create(spec, request, List.of());
    }

    public ProblemDetail create(
            ProblemSpec spec,
            HttpServletRequest request,
            List<FieldErrorDetail> fieldErrors
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(spec.status(), spec.detail());
        problem.setType(URI.create(ERROR_TYPE_BASE + spec.typeSlug()));
        problem.setTitle(spec.title());
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", spec.code());
        problem.setProperty("correlationId", resolveCorrelationId(request));
        if (!fieldErrors.isEmpty()) {
            problem.setProperty("errors", fieldErrors);
        }
        return problem;
    }

    public String resolveCorrelationId(HttpServletRequest request) {
        Object attribute = request.getAttribute(CorrelationIdFilter.REQUEST_ATTRIBUTE);
        if (attribute instanceof String value && !value.isBlank()) {
            return value;
        }
        String mdcValue = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (mdcValue != null && !mdcValue.isBlank()) {
            return mdcValue;
        }
        return UUID.randomUUID().toString();
    }
}
