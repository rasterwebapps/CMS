package com.cms.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cms.config.PermSecurityBean;
import com.cms.dto.AppUserResponse;
import com.cms.dto.CreateUserRequest;
import com.cms.dto.RenameUserRequest;
import com.cms.dto.UpdateUserRequest;
import com.cms.exception.ResourceNotFoundException;
import com.cms.model.AppUser;
import com.cms.repository.AppUserRepository;
import com.cms.service.AppUserService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/user-management")
@PreAuthorize("@perm.has('USER_VIEW')")
public class UserManagementController {

    private final AppUserService appUserService;
    private final AppUserRepository appUserRepository;
    private final PermSecurityBean perm;

    public UserManagementController(AppUserService appUserService,
                                    AppUserRepository appUserRepository,
                                    PermSecurityBean perm) {
        this.appUserService = appUserService;
        this.appUserRepository = appUserRepository;
        this.perm = perm;
    }

    /**
     * Lists all users whose role level is strictly greater than the current user's level —
     * or every user, when the requester holds {@code USER_RENAME}, so a user at/above their own
     * level (e.g. a seeded DEV_ADMIN/SUPPORT_ADMIN account) can still be found to rename.
     */
    @GetMapping
    public ResponseEntity<List<AppUserResponse>> listManageableUsers(
            @AuthenticationPrincipal Jwt jwt) {
        int requesterLevel = resolveHierarchyLevel(jwt);
        boolean includeAll = perm.has("USER_RENAME");
        return ResponseEntity.ok(appUserService.findManageable(requesterLevel, includeAll));
    }

    /**
     * Renames any user's display name regardless of hierarchy level — a narrower, dedicated
     * capability from {@link #updateUser}, which stays hierarchy-gated for every other field.
     */
    @PutMapping("/{id}/name")
    @PreAuthorize("@perm.has('USER_RENAME')")
    public ResponseEntity<AppUserResponse> renameUser(
            @PathVariable Long id,
            @Valid @RequestBody RenameUserRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        String actor = jwt.getClaimAsString("preferred_username");
        AppUserResponse updated = appUserService.renameAny(id, request, actor);
        return ResponseEntity.ok(updated);
    }

    /** Creates a new user. The assigned role must be below the requester's level. */
    @PostMapping
    @PreAuthorize("@perm.has('USER_CREATE')")
    public ResponseEntity<AppUserResponse> createUser(
            @Valid @RequestBody CreateUserRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        String createdBy = jwt.getClaimAsString("preferred_username");
        int requesterLevel = resolveHierarchyLevel(jwt);
        AppUserResponse created = appUserService.create(request, createdBy, requesterLevel);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /** Updates user details. Only works on users below the requester's level. */
    @PutMapping("/{id}")
    @PreAuthorize("@perm.has('USER_EDIT')")
    public ResponseEntity<AppUserResponse> updateUser(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        String actor = jwt.getClaimAsString("preferred_username");
        int requesterLevel = resolveHierarchyLevel(jwt);
        AppUserResponse updated = appUserService.update(id, request, requesterLevel, actor);
        return ResponseEntity.ok(updated);
    }

    /** Deactivates a user. Only works on users below the requester's level. */
    @PutMapping("/{id}/deactivate")
    @PreAuthorize("@perm.has('USER_DEACTIVATE')")
    public ResponseEntity<Void> deactivateUser(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {
        String actor = jwt.getClaimAsString("preferred_username");
        int requesterLevel = resolveHierarchyLevel(jwt);
        appUserService.deactivate(id, requesterLevel, actor);
        return ResponseEntity.noContent().build();
    }

    /** Reactivates a previously deactivated user. */
    @PutMapping("/{id}/reactivate")
    @PreAuthorize("@perm.has('USER_DEACTIVATE')")
    public ResponseEntity<Void> reactivateUser(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {
        String actor = jwt.getClaimAsString("preferred_username");
        int requesterLevel = resolveHierarchyLevel(jwt);
        appUserService.reactivate(id, requesterLevel, actor);
        return ResponseEntity.noContent().build();
    }

    // -------------------------------------------------------------------------

    private int resolveHierarchyLevel(Jwt jwt) {
        String username = jwt.getClaimAsString("preferred_username");
        AppUser user = appUserRepository.findByKeycloakUsernameWithRole(username)
            .orElseThrow(() -> new ResourceNotFoundException(
                "No app user record found for username: " + username));
        return user.getAppRole() != null ? user.getAppRole().getHierarchyLevel() : Integer.MAX_VALUE;
    }
}
