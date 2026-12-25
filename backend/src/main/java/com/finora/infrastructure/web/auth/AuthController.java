package com.finora.infrastructure.web.auth;

import com.finora.application.auth.AuthSessionResult;
import com.finora.application.auth.AuthenticateUserCommand;
import com.finora.application.auth.AuthenticateUserUseCase;
import com.finora.application.auth.LogoutUseCase;
import com.finora.application.auth.RefreshSessionUseCase;
import com.finora.application.auth.RegisterUserCommand;
import com.finora.application.auth.RegisterUserUseCase;
import com.finora.infrastructure.security.CookieService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    public static final String REQUESTED_WITH_HEADER = "X-Requested-With";
    public static final String EXPECTED_REQUESTED_WITH_VALUE = "finora-web";

    private final RegisterUserUseCase registerUserUseCase;
    private final AuthenticateUserUseCase authenticateUserUseCase;
    private final RefreshSessionUseCase refreshSessionUseCase;
    private final LogoutUseCase logoutUseCase;
    private final CookieService cookieService;

    public AuthController(
            RegisterUserUseCase registerUserUseCase,
            AuthenticateUserUseCase authenticateUserUseCase,
            RefreshSessionUseCase refreshSessionUseCase,
            LogoutUseCase logoutUseCase,
            CookieService cookieService
    ) {
        this.registerUserUseCase = registerUserUseCase;
        this.authenticateUserUseCase = authenticateUserUseCase;
        this.refreshSessionUseCase = refreshSessionUseCase;
        this.logoutUseCase = logoutUseCase;
        this.cookieService = cookieService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        AuthSessionResult result = registerUserUseCase.execute(
                new RegisterUserCommand(request.name(), request.email(), request.password())
        );
        ResponseCookie cookie = cookieService.createRefreshCookie(result.rawRefreshToken());
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(AuthResponse.from(result));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthSessionResult result = authenticateUserUseCase.execute(
                new AuthenticateUserCommand(request.email(), request.password())
        );
        ResponseCookie cookie = cookieService.createRefreshCookie(result.rawRefreshToken());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(AuthResponse.from(result));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(HttpServletRequest request) {
        requireRequestedWithHeader(request);
        String rawRefreshToken = cookieService.extractRefreshToken(request).orElse(null);
        AuthSessionResult result = refreshSessionUseCase.execute(rawRefreshToken);
        ResponseCookie rotatedCookie = cookieService.createRefreshCookie(result.rawRefreshToken());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, rotatedCookie.toString())
                .body(AuthResponse.from(result));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        requireRequestedWithHeader(request);
        String rawRefreshToken = cookieService.extractRefreshToken(request).orElse(null);
        logoutUseCase.execute(rawRefreshToken);
        ResponseCookie clearedCookie = cookieService.clearRefreshCookie();
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, clearedCookie.toString())
                .build();
    }

    private void requireRequestedWithHeader(HttpServletRequest request) {
        String headerValue = request.getHeader(REQUESTED_WITH_HEADER);
        if (!EXPECTED_REQUESTED_WITH_VALUE.equals(headerValue)) {
            throw new MissingRequestedWithHeaderException();
        }
    }
}
