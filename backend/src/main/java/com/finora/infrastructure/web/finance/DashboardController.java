package com.finora.infrastructure.web.finance;

import com.finora.application.finance.GetDashboardSummaryUseCase;
import com.finora.domain.finance.DashboardSummary;
import com.finora.infrastructure.security.AuthenticatedUser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final GetDashboardSummaryUseCase getDashboardSummaryUseCase;

    public DashboardController(GetDashboardSummaryUseCase getDashboardSummaryUseCase) {
        this.getDashboardSummaryUseCase = getDashboardSummaryUseCase;
    }

    @GetMapping("/summary")
    public ResponseEntity<DashboardSummaryResponse> getSummary(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(name = "month", required = false) String month
    ) {
        DashboardSummary summary = getDashboardSummaryUseCase.execute(principal.userId(), month);
        return ResponseEntity.ok(DashboardSummaryResponse.from(summary));
    }
}
