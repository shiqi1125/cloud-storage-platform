package com.cloudstore.auth.api;

import com.cloudstore.auth.api.Dtos.ChangeRoleRequest;
import com.cloudstore.auth.api.Dtos.CreateUserRequest;
import com.cloudstore.auth.api.Dtos.TenantView;
import com.cloudstore.auth.api.Dtos.UpdateTenantRequest;
import com.cloudstore.auth.api.Dtos.UserView;
import com.cloudstore.auth.service.TenantService;
import com.cloudstore.common.security.Role;
import com.cloudstore.common.tenant.TenantContext;
import com.cloudstore.common.web.RequireRole;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/tenants/current")
public class TenantController {

    private final TenantService tenants;

    public TenantController(TenantService tenants) {
        this.tenants = tenants;
    }

    @GetMapping
    public TenantView get() {
        return tenants.get(TenantContext.tenantId());
    }

    @PatchMapping
    @RequireRole(Role.ADMIN)
    public TenantView rename(@Valid @RequestBody UpdateTenantRequest req) {
        return tenants.rename(TenantContext.tenantId(), req.name());
    }

    @GetMapping("/users")
    @RequireRole(Role.ADMIN)
    public List<UserView> users() {
        return tenants.listUsers(TenantContext.tenantId());
    }

    @PostMapping("/users")
    @RequireRole(Role.ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    public UserView createUser(@Valid @RequestBody CreateUserRequest req) {
        return tenants.createUser(TenantContext.tenantId(), req);
    }

    @PatchMapping("/users/{userId}/role")
    @RequireRole(Role.OWNER)
    public UserView changeRole(@PathVariable UUID userId, @Valid @RequestBody ChangeRoleRequest req) {
        return tenants.changeRole(TenantContext.tenantId(), userId, req.role());
    }

    @DeleteMapping("/users/{userId}")
    @RequireRole(Role.ADMIN)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disable(@PathVariable UUID userId) {
        tenants.disable(TenantContext.tenantId(), userId, TenantContext.userId());
    }
}
