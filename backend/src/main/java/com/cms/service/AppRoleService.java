package com.cms.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import com.cms.dto.WidgetConfigDto;
import com.cms.model.RoleDashboardWidgetConfig;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.cms.dto.AppRoleRequest;
import com.cms.dto.AppRoleResponse;
import com.cms.exception.ResourceNotFoundException;
import com.cms.model.AppRole;
import com.cms.model.Permission;
import com.cms.repository.AppRoleRepository;
import com.cms.repository.PermissionRepository;

@Service
@Transactional(readOnly = true)
public class AppRoleService {

    /**
     * Role names that cannot be created manually — they are pre-seeded system roles
     * reserved exclusively for the development / platform support teams.
     */
    private static final Set<String> RESERVED_ROLE_NAMES = Set.of("DEVADMIN", "SUPPORTADMIN");

    /**
     * Role names whose permission set is absolutely immutable — nobody (not even
     * DEV_ADMIN) can alter what DEV_ADMIN can do.
     * SUPPORT_ADMIN is intentionally excluded: a DEV_ADMIN must be able to adjust
     * the support team's access level when needed.
     */
    private static final Set<String> TRULY_IMMUTABLE_ROLE_NAMES = Set.of("DEVADMIN");

    private final AppRoleRepository appRoleRepository;
    private final PermissionRepository permissionRepository;
    private final UserPermissionService userPermissionService;
    private final AuditLogService auditLogService;

    @PersistenceContext
    private EntityManager entityManager;

    public AppRoleService(AppRoleRepository appRoleRepository,
                          PermissionRepository permissionRepository,
                          UserPermissionService userPermissionService,
                          AuditLogService auditLogService) {
        this.appRoleRepository = appRoleRepository;
        this.permissionRepository = permissionRepository;
        this.userPermissionService = userPermissionService;
        this.auditLogService = auditLogService;
    }

    /** Returns roles with hierarchy_level strictly greater than the requester's level. */
    public List<AppRoleResponse> findAssignableRoles(int requesterLevel) {
        return appRoleRepository.findByHierarchyLevelGreaterThan(requesterLevel).stream()
            .map(this::toResponse)
            .toList();
    }

    public AppRoleResponse findById(Long id) {
        AppRole role = appRoleRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Role not found with id: " + id));
        return toResponse(role);
    }

    public List<AppRoleResponse> findAll() {
        return appRoleRepository.findAllByOrderByHierarchyLevelAsc().stream()
            .map(this::toResponse)
            .toList();
    }

    /** Role names have no rename flow (set once at creation), so this never needs an excludeId --
     *  kept as a plain name check rather than matching the excludeId-shaped signature other
     *  masters' *Exists methods use, since there is no edit case to exclude. */
    public boolean nameExists(String name) {
        String value = name != null ? name.trim() : null;
        if (value == null || value.isEmpty()) return false;
        return appRoleRepository.existsByName(value);
    }

    /**
     * Creates a new (non-system) role. The role is assigned a hierarchy_level one greater
     * than the requester's level, placing it just below the requester.
     *
     * <p>Permission codes supplied at creation time go through the same "no privilege
     * escalation" and tier-delegation checks as {@link #updatePermissions}: the requester
     * may only hand the new role permissions they themselves hold and are authorized to
     * delegate. Without this, creating a role was a second, unguarded path to grant any
     * permission (including Tier-1 "Dev Only" ones) regardless of the requester's level.
     */
    @Transactional
    public AppRoleResponse create(AppRoleRequest request, int requesterLevel,
                                  Set<String> requesterPermissions, String actor) {
        String normalizedName = normalizeRoleName(request.name());
        if (RESERVED_ROLE_NAMES.contains(normalizedName)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Role '" + request.name() + "' is reserved and cannot be created manually");
        }

        if (appRoleRepository.findByName(request.name()).isPresent()) {
            throw new IllegalArgumentException("A role with name '" + request.name() + "' already exists");
        }

        // New custom roles are placed at the level directly beneath the requester
        int newLevel = requesterLevel + 1;

        AppRole role = new AppRole(request.name(), request.displayName(), newLevel, false, request.description());

        if (request.permissionCodes() != null && !request.permissionCodes().isEmpty()) {
            List<Permission> permissions = permissionRepository.findByCodeIn(request.permissionCodes());

            for (Permission p : permissions) {
                if (!requesterPermissions.contains(p.getCode())) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "You do not hold permission '" + p.getCode() + "' and cannot assign it");
                }
                if (!Permission.tierAllowsDelegate(p.getTier(), requesterLevel)) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "You cannot delegate permission '" + p.getCode()
                            + "' — it is above your delegation authority (tier " + p.getTier() + ")");
                }
            }

            role.getPermissions().addAll(permissions);
        }

        if (request.dashboardWidgets() != null) {
            int order = 0;
            for (String key : request.dashboardWidgets()) {
                role.getWidgetConfigs().add(new RoleDashboardWidgetConfig(role, key, order++, 1, 1));
            }
        }

        AppRole saved = appRoleRepository.save(role);
        auditLogService.record(actor, "ROLE_CREATED", "AppRole",
            String.valueOf(saved.getId()),
            "Created role '" + saved.getName() + "' at level " + newLevel);
        return toResponse(saved);
    }

    /**
     * Backwards-compatible overload — actor defaults to "system", requester holds no
     * permissions (so any permissionCodes on the request will be rejected by the
     * delegation check unless empty).
     * @deprecated Prefer {@link #create(AppRoleRequest, int, Set, String)}.
     */
    @Deprecated
    @Transactional
    public AppRoleResponse create(AppRoleRequest request, int requesterLevel) {
        return create(request, requesterLevel, Set.of(), "system");
    }

    /**
     * Replaces the permission set of a role. The requester may only assign permissions
     * that they themselves hold (no privilege escalation), and may only modify roles
     * that are strictly below their own hierarchy level.
     *
     * <p>Escalation checks apply only to codes actually being <em>added</em> relative to
     * the role's current set — codes the role already holds pass through untouched even
     * if they now sit outside the requester's own delegation reach (e.g. a permission's
     * tier was tightened after the role was granted it). Without this, a requester could
     * never save an unrelated change to a role without first being forced to also decide
     * on permissions they can't even see, since the picker UI only ever shows their own
     * delegatable subset.
     */
    @Transactional
    public AppRoleResponse updatePermissions(Long roleId, List<String> permissionCodes,
                                             Set<String> requesterPermissions, String actor,
                                             int requesterLevel) {
        AppRole role = appRoleRepository.findById(roleId)
            .orElseThrow(() -> new ResourceNotFoundException("Role not found with id: " + roleId));

        ensureRoleIsEditable(role, requesterLevel);

        if (permissionCodes != null) {
            Set<String> currentCodes = role.getPermissions().stream()
                .map(Permission::getCode)
                .collect(Collectors.toSet());
            Set<String> addedCodes = new HashSet<>(permissionCodes);
            addedCodes.removeAll(currentCodes);

            for (String code : addedCodes) {
                if (!requesterPermissions.contains(code)) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "You do not hold permission '" + code + "' and cannot assign it");
                }
            }

            List<Permission> addedPermissions = addedCodes.isEmpty()
                ? List.of()
                : permissionRepository.findByCodeIn(new ArrayList<>(addedCodes));

            // Tier enforcement: requester can only delegate NEW permissions within their tier authority.
            // Tier 1 → level 1 only; Tier 2 & 3 → level ≤ 2; Tier 4 → anyone.
            for (Permission p : addedPermissions) {
                if (!Permission.tierAllowsDelegate(p.getTier(), requesterLevel)) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "You cannot delegate permission '" + p.getCode()
                            + "' — it is above your delegation authority (tier " + p.getTier() + ")");
                }
            }

            List<Permission> permissions = permissionCodes.isEmpty()
                ? List.of()
                : permissionRepository.findByCodeIn(permissionCodes);

            role.getPermissions().clear();
            role.getPermissions().addAll(permissions);
        }

        AppRole updated = appRoleRepository.save(role);
        userPermissionService.evictAll();
        auditLogService.record(actor, "PERMISSIONS_UPDATED", "AppRole",
            String.valueOf(updated.getId()),
            "Permissions set to: " + permissionCodes);
        return toResponse(updated);
    }

    /**
     * Backwards-compatible overload — requester level defaults to 0 (bypasses hierarchy
     * check; immutability guard for DEV_ADMIN is still enforced).
     * @deprecated Prefer {@link #updatePermissions(Long, List, Set, String, int)}.
     */
    @Deprecated
    @Transactional
    public AppRoleResponse updatePermissions(Long roleId, List<String> permissionCodes,
                                             Set<String> requesterPermissions, String actor) {
        return updatePermissions(roleId, permissionCodes, requesterPermissions, actor, 0);
    }

    /** Replaces the dashboard widget list for a role in the given order. */
    @Transactional
    public AppRoleResponse updateDashboardWidgets(Long roleId, List<String> widgetKeys, String actor,
                                                  int requesterLevel) {
        AppRole role = appRoleRepository.findById(roleId)
            .orElseThrow(() -> new ResourceNotFoundException("Role not found with id: " + roleId));

        ensureRoleIsEditable(role, requesterLevel);

        // Bulk DELETE executes immediately in SQL order.
        // entityManager.clear() then discards the stale L1 cache so the subsequent
        // findById() loads a clean role with an empty widgetConfigs collection,
        // avoiding the unique-constraint violation Hibernate causes with clear()+add().
        entityManager.createQuery("DELETE FROM RoleDashboardWidgetConfig c WHERE c.role.id = :roleId")
            .setParameter("roleId", roleId).executeUpdate();
        entityManager.clear();

        role = appRoleRepository.findById(roleId)
            .orElseThrow(() -> new ResourceNotFoundException("Role not found with id: " + roleId));

        if (widgetKeys != null) {
            int order = 0;
            for (String key : widgetKeys) {
                role.getWidgetConfigs().add(new RoleDashboardWidgetConfig(role, key, order++, 1, 1));
            }
        }

        AppRole updated = appRoleRepository.save(role);
        auditLogService.record(actor, "DASHBOARD_WIDGETS_UPDATED", "AppRole",
            String.valueOf(updated.getId()),
            "Dashboard widgets set to: " + widgetKeys);
        return toResponse(updated);
    }

    /**
     * Backwards-compatible overload — requester level defaults to 0.
     * @deprecated Prefer {@link #updateDashboardWidgets(Long, List, String, int)}.
     */
    @Deprecated
    @Transactional
    public AppRoleResponse updateDashboardWidgets(Long roleId, List<String> widgetKeys, String actor) {
        return updateDashboardWidgets(roleId, widgetKeys, actor, 0);
    }

    /** Full-metadata update used by the dynamic widget picker. */
    @Transactional
    public AppRoleResponse updateDashboardWidgetConfigs(Long roleId, List<WidgetConfigDto> configs,
                                                        String actor, int requesterLevel) {
        AppRole role = appRoleRepository.findById(roleId)
            .orElseThrow(() -> new ResourceNotFoundException("Role not found with id: " + roleId));

        ensureRoleIsEditable(role, requesterLevel);

        entityManager.createQuery("DELETE FROM RoleDashboardWidgetConfig c WHERE c.role.id = :roleId")
            .setParameter("roleId", roleId).executeUpdate();
        entityManager.clear();

        role = appRoleRepository.findById(roleId)
            .orElseThrow(() -> new ResourceNotFoundException("Role not found with id: " + roleId));

        if (configs != null) {
            int order = 0;
            for (WidgetConfigDto dto : configs) {
                RoleDashboardWidgetConfig cfg =
                    new RoleDashboardWidgetConfig(role, dto.key(), order++, dto.colSpan(), dto.rowSpan());
                cfg.setConfigJson(dto.configJson());
                role.getWidgetConfigs().add(cfg);
            }
        }

        AppRole updated = appRoleRepository.save(role);
        auditLogService.record(actor, "DASHBOARD_WIDGET_CONFIGS_UPDATED", "AppRole",
            String.valueOf(updated.getId()),
            "Dashboard widget configs updated: " + (configs != null ? configs.size() : 0) + " widgets");
        return toResponse(updated);
    }

    public List<String> getPermissions(Long roleId) {
        AppRole role = appRoleRepository.findById(roleId)
            .orElseThrow(() -> new ResourceNotFoundException("Role not found with id: " + roleId));
        return role.getPermissions().stream()
            .map(Permission::getCode)
            .sorted()
            .toList();
    }


    private void ensureRoleIsEditable(AppRole role, int requesterLevel) {
        // DEV_ADMIN is absolutely immutable — nobody can change its permissions.
        if (TRULY_IMMUTABLE_ROLE_NAMES.contains(normalizeRoleName(role.getName()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Role '" + role.getName() + "' is immutable and cannot be modified");
        }
        // A role can only be modified by someone strictly above it in the hierarchy.
        // This prevents SUPPORT_ADMIN or lower from editing roles at their own level.
        if (role.getHierarchyLevel() <= requesterLevel) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "You cannot modify a role at or above your own hierarchy level");
        }
    }

    private String normalizeRoleName(String roleName) {
        return roleName.replace("_", "").toUpperCase(Locale.ROOT);
    }

    private AppRoleResponse toResponse(AppRole role) {
        List<String> codes = role.getPermissions().stream()
            .map(Permission::getCode)
            .sorted()
            .toList();
        List<WidgetConfigDto> widgetConfigs = role.getWidgetConfigs().stream()
            .sorted(java.util.Comparator.comparingInt(RoleDashboardWidgetConfig::getWidgetOrder))
            .map(c -> new WidgetConfigDto(c.getWidgetKey(), c.getWidgetOrder(),
                                         c.getColSpan(), c.getRowSpan(), c.getConfigJson()))
            .toList();
        return new AppRoleResponse(
            role.getId(),
            role.getName(),
            role.getDisplayName(),
            role.getHierarchyLevel(),
            role.isSystemRole(),
            role.getDescription(),
            codes,
            widgetConfigs
        );
    }
}
