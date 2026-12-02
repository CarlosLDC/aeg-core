package com.aeg.core.security;

import com.aeg.core.mail.EmailDeliveryException;
import com.aeg.core.mail.EmailSendResult;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import com.aeg.core.branch.Branch;
import com.aeg.core.branch.BranchOrganizationRole;
import com.aeg.core.branch.BranchRepository;
import com.aeg.core.distributor.Distributor;
import com.aeg.core.distributor.DistributorRepository;
import com.aeg.core.modificationrequest.ModificationRequestRepository;
import com.aeg.core.servicecenter.ServiceCenterRepository;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Slf4j
public class UserController {

    private final UserRepository userRepository;
    private final DistributorRepository distributorRepository;
    private final BranchRepository branchRepository;
    private final ServiceCenterRepository serviceCenterRepository;
    private final ModificationRequestRepository modificationRequestRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserRoleAssignmentService userRoleAssignmentService;
    private final UserAccountLifecycleService userAccountLifecycleService;
    private final UserActionTokenRepository userActionTokenRepository;

    @PostMapping
    public ResponseEntity<UserResponse> createUser(@RequestBody UserRegistrationRequest request) {
        String name = normalizeName(request.getName());
        String email = normalizeEmail(request.getEmail());
        boolean sendInvite = Boolean.TRUE.equals(request.getSendInvite());
        if (name == null || email == null) {
            return ResponseEntity.badRequest().build();
        }
        if (!sendInvite && (request.getPassword() == null || request.getPassword().isBlank())) {
            return ResponseEntity.badRequest().build();
        }
        if (userRepository.findByUsername(email).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }

        UserRoleAssignmentService.RoleResolution roleResolution =
                userRoleAssignmentService.resolveForCreate(request);
        if (roleResolution.hasError()) {
            return ResponseEntity.status(roleResolution.errorStatus()).build();
        }
        Role role = roleResolution.role();

        ProfileAssignment profile = resolveProfileAssignment(role, request, null);
        if (profile.errorStatus() != null) {
            return ResponseEntity.status(profile.errorStatus()).build();
        }

        if (sendInvite) {
            User invitedUser = User.builder()
                    .username(email)
                    .name(name)
                    .role(role)
                    .branchId(profile.branchId())
                    .branch(profile.branch())
                    .distributorId(profile.distributorId())
                    .distributor(profile.distributor())
                    .nationalId(profile.nationalId())
                    .build();

            UserAccountLifecycleService.IssuedUserToken issued =
                    userAccountLifecycleService.createInvitedUserWithToken(invitedUser);
            String inviteUrl = userAccountLifecycleService.buildInvitationUrl(issued.rawToken());
            String emailStatus;
            try {
                EmailSendResult sendResult =
                        userAccountLifecycleService.sendInvitationEmail(issued.user(), issued.rawToken());
                emailStatus = sendResult.name();
            } catch (EmailDeliveryException e) {
                log.error("Error enviando invitación por correo a {}", email, e);
                emailStatus = "FAILED";
            }
            URI location = URI.create("/api/admin/users/" + issued.user().getId());
            return ResponseEntity.created(location).body(toResponse(issued.user(), emailStatus, inviteUrl));
        }

        User user = User.builder()
                .username(email)
                .name(name)
                .password(passwordEncoder.encode(request.getPassword()))
                .role(role)
                .branchId(profile.branchId())
                .branch(profile.branch())
                .distributorId(profile.distributorId())
                .distributor(profile.distributor())
                .nationalId(profile.nationalId())
                .enabled(true)
                .invitationPending(false)
                .build();

        User saved = userRepository.save(user);
        URI location = URI.create("/api/admin/users/" + saved.getId());
        return ResponseEntity.created(location).body(toResponse(saved));
    }

    @PostMapping("/{id}/resend-invite")
    public ResponseEntity<UserResponse> resendInvite(@PathVariable Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado."));
        if (!user.isInvitationPending()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "El usuario ya activó su cuenta y no tiene una invitación pendiente."
            );
        }
        UserAccountLifecycleService.IssuedUserToken issued =
                userAccountLifecycleService.reissueInvitationToken(user);
        String inviteUrl = userAccountLifecycleService.buildInvitationUrl(issued.rawToken());
        String emailStatus;
        try {
            EmailSendResult result =
                    userAccountLifecycleService.sendInvitationEmail(issued.user(), issued.rawToken());
            emailStatus = result.name();
        } catch (EmailDeliveryException e) {
            log.error("Error reenviando invitación por correo a {}", issued.user().getUsername(), e);
            emailStatus = "FAILED";
        }
        return ResponseEntity.ok(toResponse(issued.user(), emailStatus, inviteUrl));
    }

    @PostMapping("/{id}/send-password-reset")
    public ResponseEntity<Map<String, String>> sendPasswordReset(@PathVariable Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado."));
        if (!user.isEnabled() || user.isInvitationPending()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Solo se puede enviar restablecimiento a cuentas activas."
            );
        }
        String rawToken = userAccountLifecycleService.issuePasswordResetToken(user);
        String resetUrl = userAccountLifecycleService.buildPasswordResetUrl(rawToken);
        String emailStatus;
        try {
            EmailSendResult result = userAccountLifecycleService.sendPasswordResetEmail(user, rawToken);
            emailStatus = result.name();
        } catch (EmailDeliveryException e) {
            log.error("Error enviando restablecimiento por correo a {}", user.getUsername(), e);
            emailStatus = "FAILED";
        }
        return ResponseEntity.ok(Map.of(
                "emailStatus", emailStatus,
                "message", "Enlace de restablecimiento generado.",
                "resetUrl", resetUrl
        ));
    }

    @GetMapping
    public ResponseEntity<List<UserResponse>> getAllUsers() {
        List<UserResponse> users = userRepository.findAll().stream().map(this::toResponse).collect(Collectors.toList());
        return ResponseEntity.ok(users);
    }

    @GetMapping("/{id}")
    public ResponseEntity<UserResponse> getUserById(@PathVariable Long id) {
        return userRepository.findById(id)
                .map(u -> ResponseEntity.ok(toResponse(u)))
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}")
    public ResponseEntity<UserResponse> updateUser(@PathVariable Long id, @RequestBody UserUpdateRequest request) {
        var maybe = userRepository.findById(id);
        if (maybe.isEmpty()) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.NOT_FOUND).build();
        }

        User existing = maybe.get();
        boolean emailChanged = false;
        boolean passwordChanged = request.getPassword() != null && !request.getPassword().isBlank();
        if (request.getName() != null && !request.getName().isBlank()) {
            existing.setName(request.getName().trim());
        }
        if (request.getEmail() != null && !request.getEmail().isBlank()) {
            String email = normalizeEmail(request.getEmail());
            if (email == null) {
                return ResponseEntity.badRequest().build();
            }
            var found = userRepository.findByUsername(email);
            if (found.isPresent() && !found.get().getId().equals(existing.getId())) {
                return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT).build();
            }
            emailChanged = !email.equals(existing.getUsername());
            existing.setUsername(email);
        }
        if (passwordChanged) {
            existing.setPassword(passwordEncoder.encode(request.getPassword()));
            if (existing.isInvitationPending()) {
                existing.setInvitationPending(false);
                if (existing.getActivatedAt() == null) {
                    existing.setActivatedAt(OffsetDateTime.now());
                }
            }
        }
        UserRoleAssignmentService.RoleResolution roleResolution =
                userRoleAssignmentService.resolveForUpdate(request, existing);
        if (roleResolution.hasError()) {
            return ResponseEntity.status(roleResolution.errorStatus()).build();
        }
        Role role = roleResolution.role();
        existing.setRole(role);

        ProfileAssignment profile = resolveProfileAssignment(role, request, existing);
        if (profile.errorStatus() != null) {
            return ResponseEntity.status(profile.errorStatus()).build();
        }

        existing.setNationalId(profile.nationalId());
        existing.setDistributorId(profile.distributorId());
        existing.setDistributor(profile.distributor());
        existing.setBranchId(profile.branchId());
        existing.setBranch(profile.branch());

        if (request.getEnabled() != null) {
            existing.setEnabled(request.getEnabled());
        }

        boolean wasInvitationPendingBeforeSave = existing.isInvitationPending();
        User saved = userRepository.save(existing);
        if (passwordChanged || (emailChanged && wasInvitationPendingBeforeSave)) {
            userAccountLifecycleService.invalidatePendingInvitations(saved.getId());
        }
        return ResponseEntity.ok(toResponse(saved));
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> deleteUser(@PathVariable Long id) {
        return userRepository.findById(id).map(u -> {
            userActionTokenRepository.deleteByUser_Id(id);
            modificationRequestRepository.deleteByRequestedBy_Id(id);
            userRepository.delete(u);
            return ResponseEntity.noContent().<Void>build();
        }).orElse(ResponseEntity.notFound().build());
    }

    private ProfileAssignment resolveProfileAssignment(
            Role role,
            UserRegistrationRequest createRequest,
            User existing) {
        UserUpdateRequest updateRequest = existing != null ? toUpdateRequest(createRequest, existing) : null;
        return resolveProfileAssignment(role, createRequest, updateRequest, existing);
    }

    private ProfileAssignment resolveProfileAssignment(
            Role role,
            UserUpdateRequest updateRequest,
            User existing) {
        return resolveProfileAssignment(role, null, updateRequest, existing);
    }

    private ProfileAssignment resolveProfileAssignment(
            Role role,
            UserRegistrationRequest createRequest,
            UserUpdateRequest updateRequest,
            User existing) {
        if (role == Role.ADMIN) {
            String nationalId = resolveNationalIdFromRequest(createRequest, updateRequest, existing);
            ProfileAssignment nationalIdConflict = assertNationalIdAvailable(nationalId, existing);
            if (nationalIdConflict != null) {
                return nationalIdConflict;
            }
            return new ProfileAssignment(nationalId, null, null, null, null, null);
        }
        if (role == Role.SENIAT || role == Role.FINANCE || role == Role.SUPPORT) {
            return ProfileAssignment.global();
        }
        if (Role.isDistributorScoped(role)) {
            String nationalId = resolveNationalIdFromRequest(createRequest, updateRequest, existing);
            Long distributorId = updateRequest != null && updateRequest.getDistributorId() != null
                    ? updateRequest.getDistributorId()
                    : createRequest != null
                            ? createRequest.getDistributorId()
                            : existing != null ? existing.getDistributorId() : null;
            if (distributorId == null) {
                return ProfileAssignment.error(org.springframework.http.HttpStatus.BAD_REQUEST);
            }
            ProfileAssignment nationalIdConflict = assertNationalIdAvailable(nationalId, existing);
            if (nationalIdConflict != null) {
                return nationalIdConflict;
            }
            if (distributorRepository.findById(distributorId).isEmpty()) {
                return ProfileAssignment.error(org.springframework.http.HttpStatus.NOT_FOUND);
            }
            Distributor distributor = distributorRepository.findById(distributorId).orElse(null);
            return new ProfileAssignment(nationalId, distributorId, distributor, null, null, null);
        }
        if (role == Role.TECHNICIAN) {
            Long branchId = updateRequest != null && updateRequest.getBranchId() != null
                    ? updateRequest.getBranchId()
                    : createRequest != null
                            ? createRequest.getBranchId()
                            : existing != null ? existing.getBranchId() : null;
            if (branchId == null) {
                return ProfileAssignment.error(org.springframework.http.HttpStatus.BAD_REQUEST);
            }
            Branch branch = branchRepository.findById(branchId).orElse(null);
            if (branch == null || branch.getOrganizationRole() != BranchOrganizationRole.SERVICE_CENTER) {
                return ProfileAssignment.error(org.springframework.http.HttpStatus.BAD_REQUEST);
            }
            if (serviceCenterRepository.findByBranch_Id(branchId).isEmpty()) {
                return ProfileAssignment.error(org.springframework.http.HttpStatus.BAD_REQUEST);
            }
            String nationalId = resolveNationalIdFromRequest(createRequest, updateRequest, existing);
            ProfileAssignment nationalIdConflict = assertNationalIdAvailable(nationalId, existing);
            if (nationalIdConflict != null) {
                return nationalIdConflict;
            }
            return new ProfileAssignment(nationalId, null, null, branchId, branch, null);
        }
        return ProfileAssignment.error(org.springframework.http.HttpStatus.BAD_REQUEST);
    }

    private String resolveNationalIdFromRequest(
            UserRegistrationRequest createRequest,
            UserUpdateRequest updateRequest,
            User existing) {
        if (updateRequest != null && updateRequest.getNationalId() != null) {
            return normalizeNationalId(updateRequest.getNationalId());
        }
        if (createRequest != null) {
            return normalizeNationalId(createRequest.getNationalId());
        }
        return existing != null ? existing.getNationalId() : null;
    }

    private ProfileAssignment assertNationalIdAvailable(String nationalId, User existing) {
        if (nationalId == null) {
            return null;
        }
        Long excludeId = existing != null ? existing.getId() : null;
        if (excludeId != null
                ? userRepository.existsByNationalIdAndIdNot(nationalId, excludeId)
                : userRepository.findByNationalId(nationalId).isPresent()) {
            return ProfileAssignment.error(org.springframework.http.HttpStatus.CONFLICT);
        }
        return null;
    }

    private UserUpdateRequest toUpdateRequest(UserRegistrationRequest createRequest, User existing) {
        UserUpdateRequest update = new UserUpdateRequest();
        update.setNationalId(createRequest.getNationalId());
        update.setDistributorId(createRequest.getDistributorId());
        update.setBranchId(createRequest.getBranchId());
        if (createRequest.getNationalId() == null) {
            update.setNationalId(existing.getNationalId());
        }
        if (createRequest.getDistributorId() == null) {
            update.setDistributorId(existing.getDistributorId());
        }
        if (createRequest.getBranchId() == null) {
            update.setBranchId(existing.getBranchId());
        }
        return update;
    }

    private record ProfileAssignment(
            String nationalId,
            Long distributorId,
            Distributor distributor,
            Long branchId,
            Branch branch,
            org.springframework.http.HttpStatus errorStatus) {
        static ProfileAssignment global() {
            return new ProfileAssignment(null, null, null, null, null, null);
        }

        static ProfileAssignment error(org.springframework.http.HttpStatus status) {
            return new ProfileAssignment(null, null, null, null, null, status);
        }
    }

    @Data
    public static class UserRegistrationRequest {
        private String name;
        private String email;
        private String password;
        private Boolean sendInvite;
        private String role;
        private Long distributorId;
        private Long branchId;
        private String nationalId;
    }

    @Data
    public static class UserUpdateRequest {
        private String name;
        private String email;
        private String password;
        private String role;
        private Long distributorId;
        private Long branchId;
        private String nationalId;
        private Boolean enabled;
    }

    @Data
    public static class UserResponse {
        private Long id;
        private String name;
        private String email;
        private Role role;
        private Long branchId;
        private Long distributorId;
        private String nationalId;
        private Boolean enabled;
        private Boolean invitationPending;
        private OffsetDateTime invitedAt;
        private OffsetDateTime activatedAt;
        private String emailStatus;
        private String inviteUrl;

        public UserResponse(Long id, String name, String email, Role role, Long branchId,
                Long distributorId, String nationalId, Boolean enabled) {
            this(id, name, email, role, branchId, distributorId, nationalId, enabled,
                    false, null, null, null, null);
        }

        public UserResponse(Long id, String name, String email, Role role, Long branchId,
                Long distributorId, String nationalId, Boolean enabled,
                Boolean invitationPending, OffsetDateTime invitedAt, OffsetDateTime activatedAt,
                String emailStatus) {
            this(id, name, email, role, branchId, distributorId, nationalId, enabled,
                    invitationPending, invitedAt, activatedAt, emailStatus, null);
        }

        public UserResponse(Long id, String name, String email, Role role, Long branchId,
                Long distributorId, String nationalId, Boolean enabled,
                Boolean invitationPending, OffsetDateTime invitedAt, OffsetDateTime activatedAt,
                String emailStatus, String inviteUrl) {
            this.id = id;
            this.name = name;
            this.email = email;
            this.role = role;
            this.branchId = branchId;
            this.distributorId = distributorId;
            this.nationalId = nationalId;
            this.enabled = enabled;
            this.invitationPending = invitationPending;
            this.invitedAt = invitedAt;
            this.activatedAt = activatedAt;
            this.emailStatus = emailStatus;
            this.inviteUrl = inviteUrl;
        }
    }

    private UserResponse toResponse(User u) {
        return toResponse(u, null, null);
    }

    private UserResponse toResponse(User u, String emailStatus, String inviteUrl) {
        return new UserResponse(
                u.getId(),
                u.getName(),
                u.getUsername(),
                u.getRole(),
                u.getBranchId(),
                u.getDistributorId(),
                u.getNationalId(),
                u.isEnabled(),
                u.isInvitationPending(),
                u.getInvitedAt(),
                u.getActivatedAt(),
                emailStatus,
                inviteUrl);
    }

    private String normalizeEmail(String rawEmail) {
        if (rawEmail == null) return null;
        String email = rawEmail.trim().toLowerCase(Locale.ROOT);
        if (email.isBlank() || !email.contains("@")) return null;
        return email;
    }

    private String normalizeName(String rawName) {
        if (rawName == null) return null;
        String name = rawName.trim();
        return name.isBlank() ? null : name;
    }

    private String normalizeNationalId(String rawNationalId) {
        if (rawNationalId == null) return null;
        String nationalId = rawNationalId.trim().replaceAll("\\s+", "");
        return nationalId.isBlank() ? null : nationalId;
    }
}
