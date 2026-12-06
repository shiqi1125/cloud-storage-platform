package com.cloudstore.auth.api;

import com.cloudstore.auth.api.Dtos.ChangePasswordRequest;
import com.cloudstore.auth.api.Dtos.LoginRequest;
import com.cloudstore.auth.api.Dtos.RefreshRequest;
import com.cloudstore.auth.api.Dtos.RegisterRequest;
import com.cloudstore.auth.api.Dtos.TokenResponse;
import com.cloudstore.auth.api.Dtos.UserView;
import com.cloudstore.auth.service.AuthService;
import com.cloudstore.auth.service.TenantService;
import com.cloudstore.auth.service.TokenService;
import com.cloudstore.common.tenant.TenantContext;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService auth;
    private final TokenService tokens;
    private final TenantService tenants;

    public AuthController(AuthService auth, TokenService tokens, TenantService tenants) {
        this.auth = auth;
        this.tokens = tokens;
        this.tenants = tenants;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public TokenResponse register(@Valid @RequestBody RegisterRequest req) {
        return auth.register(req);
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest req) {
        return auth.login(req);
    }

    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest req) {
        return tokens.refresh(req.refreshToken());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshRequest req) {
        tokens.revoke(req.refreshToken());
    }

    @GetMapping("/me")
    public UserView me() {
        return tenants.me(TenantContext.userId());
    }

    @PutMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@Valid @RequestBody ChangePasswordRequest req) {
        auth.changePassword(TenantContext.userId(), req);
    }
}
