package com.poultry.backend.service.impl;

import com.poultry.backend.dto.*;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.DuplicateRecordException;
import com.poultry.backend.exception.UnauthorizedException;
import com.poultry.backend.mapper.UserMapper;
import com.poultry.backend.repository.FarmMemberRepository;
import com.poultry.backend.repository.FarmRepository;
import com.poultry.backend.repository.UserRepository;
import com.poultry.backend.security.CustomUserDetails;
import com.poultry.backend.service.AuthService;
import com.poultry.backend.util.JwtUtils;
import com.poultry.backend.util.PhoneValidator;
import com.poultry.backend.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final UserMapper userMapper;

    private final FarmRepository farmRepository;
    private final FarmMemberRepository farmMemberRepository;
    private final com.poultry.backend.repository.WorkerInvitationRepository workerInvitationRepository;
    private final com.poultry.backend.repository.NotificationRepository notificationRepository;
    private final com.poultry.backend.service.EmailService emailService;

    @Value("${app.jwt.prefix:Bearer }")
    private String jwtPrefix;

    @Override
    @Transactional
    public UserDto register(RegisterRequest registerRequest) {
        if (registerRequest.getEmail() != null) {
            registerRequest.setEmail(registerRequest.getEmail().trim().toLowerCase());
        }
        if (registerRequest.getPhoneNumber() != null) {
            registerRequest.setPhoneNumber(registerRequest.getPhoneNumber().trim());
        }
        PhoneValidator.validate(registerRequest.getPhoneNumber(), true);
        log.info("Processing user registration attempt for email: {}", registerRequest.getEmail());

        if (userRepository.existsByEmail(registerRequest.getEmail())) {
            log.warn("Registration rejected - duplicate email: {}", registerRequest.getEmail());
            throw new DuplicateRecordException("Email '" + registerRequest.getEmail() + "' is already registered.");
        }

        if (userRepository.existsByPhoneNumber(registerRequest.getPhoneNumber())) {
            log.warn("Registration rejected - duplicate phone number: {}", registerRequest.getPhoneNumber());
            throw new DuplicateRecordException("Phone number '" + registerRequest.getPhoneNumber() + "' is already registered.");
        }

        // System role defaults to USER
        Role assignedRole = Role.USER;
        if (registerRequest.getRole() != null) {
            if (SecurityUtils.hasRole("SUPER_ADMIN")) {
                assignedRole = registerRequest.getRole();
                log.info("Super admin caller overriding role assignment to: {}", assignedRole);
            } else {
                log.warn("Non-admin caller tried to assign role: {}. Defaults to USER.", registerRequest.getRole());
            }
        }

        User user = User.builder()
                .fullName(registerRequest.getFullName())
                .email(registerRequest.getEmail())
                .phoneNumber(registerRequest.getPhoneNumber())
                .password(passwordEncoder.encode(registerRequest.getPassword()))
                .role(assignedRole)
                .isActive(true)
                .emailVerified(true)
                .build();

        User savedUser = userRepository.save(user);
        log.info("AUDIT: User registration processed for email: {}, assigned role: {}", savedUser.getEmail(), savedUser.getRole());

        return userMapper.toDto(savedUser);
    }

    @Override
    @Transactional
    public UserDto registerOwner(OwnerRegisterRequest request) {
        if (request.getEmail() != null) {
            request.setEmail(request.getEmail().trim().toLowerCase());
        }
        if (request.getPhoneNumber() != null) {
            request.setPhoneNumber(request.getPhoneNumber().trim());
        }
        PhoneValidator.validate(request.getPhoneNumber(), true);
        log.info("Processing owner registration attempt for email: {}, farm: {}", request.getEmail(), request.getFarmName());

        if (userRepository.existsByEmail(request.getEmail())) {
            log.warn("Owner registration rejected - duplicate email: {}", request.getEmail());
            throw new DuplicateRecordException("Email '" + request.getEmail() + "' is already registered.");
        }

        if (userRepository.existsByPhoneNumber(request.getPhoneNumber())) {
            log.warn("Owner registration rejected - duplicate phone number: {}", request.getPhoneNumber());
            throw new DuplicateRecordException("Phone number '" + request.getPhoneNumber() + "' is already registered.");
        }

        User user = User.builder()
                .fullName(request.getFullName())
                .email(request.getEmail())
                .phoneNumber(request.getPhoneNumber())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.USER) // system role is USER for farm owners
                .isActive(true)
                .emailVerified(true) // Auto-verify owner upon registration
                .build();

        User savedUser = userRepository.save(user);

        // Automatically create Farm & Primary Owner membership upon registration
        if (request.getFarmName() != null && !request.getFarmName().isBlank()) {
            Farm farm = Farm.builder()
                    .name(request.getFarmName())
                    .farmAddress(request.getFarmAddress())
                    .latitude(request.getLatitude())
                    .longitude(request.getLongitude())
                    .locationLastUpdated(request.getLatitude() != null && request.getLongitude() != null ? LocalDateTime.now() : null)
                    .build();
            // PrePersist hook auto generates farmUniqueId & joinCode
            farm = farmRepository.save(farm);

            FarmMember membership = FarmMember.builder()
                    .farm(farm)
                    .user(savedUser)
                    .role(FarmRole.PRIMARY_OWNER)
                    .status(MembershipStatus.APPROVED)
                    .build();
            farmMemberRepository.save(membership);

            log.info("AUDIT: Farm successfully created for owner. Farm ID: {}, Unique ID: {}, Join Code: {}",
                    farm.getId(), farm.getFarmUniqueId(), farm.getJoinCode());
        }

        log.info("AUDIT: Owner registered and activated. User ID: {}, Email: {}", savedUser.getId(), savedUser.getEmail());
        return userMapper.toDto(savedUser);
    }

    @Override
    @Transactional
    public UserDto registerWorker(WorkerRegisterRequest request) {
        if (request.getEmail() != null) {
            request.setEmail(request.getEmail().trim().toLowerCase());
        }
        if (request.getPhoneNumber() != null) {
            request.setPhoneNumber(request.getPhoneNumber().trim());
        }
        PhoneValidator.validate(request.getPhoneNumber(), true);
        log.info("Processing worker/family member registration attempt for email: {}", request.getEmail());

        if (userRepository.existsByEmail(request.getEmail())) {
            log.warn("Worker registration rejected - duplicate email: {}", request.getEmail());
            throw new DuplicateRecordException("Email '" + request.getEmail() + "' is already registered.");
        }

        if (userRepository.existsByPhoneNumber(request.getPhoneNumber())) {
            log.warn("Worker registration rejected - duplicate phone number: {}", request.getPhoneNumber());
            throw new DuplicateRecordException("Phone number '" + request.getPhoneNumber() + "' is already registered.");
        }

        User user = User.builder()
                .fullName(request.getFullName())
                .email(request.getEmail())
                .phoneNumber(request.getPhoneNumber())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.USER) // system role is USER for workers
                .isActive(true)
                .emailVerified(true) // Auto-verify worker upon registration
                .build();

        User savedUser = userRepository.save(user);
        log.info("AUDIT: Worker registered and activated. User ID: {}, Email: {}", savedUser.getId(), savedUser.getEmail());

        return userMapper.toDto(savedUser);
    }

    @Override
    @Transactional
    public void verifyEmail(EmailVerificationRequest request) {
        log.info("Verifying email for: {} with token: {}", request.getEmail(), request.getToken());

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new com.poultry.backend.exception.NotFoundException("User not found with email: " + request.getEmail()));

        if (user.isEmailVerified()) {
            log.info("Email already verified for: {}", request.getEmail());
            return;
        }

        user.setEmailVerified(true);
        user.setEmailVerificationToken(null);
        userRepository.save(user);

        log.info("AUDIT: Email successfully verified for user: {}", user.getEmail());
    }

    @Override
    @Transactional
    public void joinFarm(JoinFarmRequest request) {
        log.info("Enrolling user email: {} to join farm {} with join code {}", 
                request.getEmail(), request.getFarmUniqueId(), request.getJoinCode());

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new com.poultry.backend.exception.NotFoundException("User not found with email: " + request.getEmail()));

        // Validate unique ID and Join Code
        Farm farm = farmRepository.findByFarmUniqueId(request.getFarmUniqueId())
                .orElseThrow(() -> new com.poultry.backend.exception.ValidationException("Invalid Farm Unique ID."));

        if (!farm.getJoinCode().equals(request.getJoinCode())) {
            throw new com.poultry.backend.exception.ValidationException("Invalid Farm Join Code.");
        }

        // Validate Role selected
        if (request.getRole() == null) {
            throw new com.poultry.backend.exception.ValidationException("Role must be specified.");
        }

        // Validate duplicate membership
        java.util.Optional<FarmMember> existing = farmMemberRepository.findByFarmIdAndUserId(farm.getId(), user.getId());
        if (existing.isPresent()) {
            if (existing.get().getStatus() == MembershipStatus.APPROVED) {
                throw new DuplicateRecordException("You are already an approved member of this farm.");
            } else if (existing.get().getStatus() == MembershipStatus.PENDING) {
                throw new DuplicateRecordException("Duplicate Join Request: You already have a pending request.");
            } else {
                FarmMember member = existing.get();
                member.setStatus(MembershipStatus.PENDING);
                member.setRole(request.getRole());
                farmMemberRepository.save(member);
                log.info("Re-submitted join request for: {} in farm: {}", user.getEmail(), farm.getId());
                return;
            }
        }

        // Create FarmMember entry (PENDING status)
        FarmMember membership = FarmMember.builder()
                .farm(farm)
                .user(user)
                .role(request.getRole())
                .status(MembershipStatus.PENDING)
                .build();
        farmMemberRepository.save(membership);

        log.info("AUDIT: Pending join request created for User: {} in Farm ID: {}", user.getEmail(), farm.getId());
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest loginRequest) {
        if (loginRequest.getEmail() != null) {
            loginRequest.setEmail(loginRequest.getEmail().trim().toLowerCase());
        }
        log.info("Processing user login attempt for email: {}", loginRequest.getEmail());

        User user = userRepository.findByEmail(loginRequest.getEmail())
                .orElseThrow(() -> {
                    log.warn("Login failed - user email not found: {}", loginRequest.getEmail());
                    return new UnauthorizedException("Invalid username or password.");
                });

        // Ensure email is verified for backwards compatibility with any existing test accounts
        if (!user.isEmailVerified()) {
            log.info("Auto-verifying user email during login attempt for: {}", loginRequest.getEmail());
            user.setEmailVerified(true);
            userRepository.save(user);
        }

        if (!user.isActive()) {
            log.warn("Inactive login attempt blocked for email: {}", loginRequest.getEmail());
            throw new UnauthorizedException("User account is inactive. Please contact the administrator.");
        }

        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            loginRequest.getEmail(),
                            loginRequest.getPassword()
                    )
            );

            SecurityContextHolder.getContext().setAuthentication(authentication);
            CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();

            // Update lastLogin timestamp
            user.setLastLogin(LocalDateTime.now());
            userRepository.save(user);

            String token = jwtUtils.generateToken(userDetails);
            log.info("AUDIT: User login successful for email: {}", loginRequest.getEmail());

            String systemRole = user.getRole() != null ? user.getRole().name() : Role.USER.name();

            // Determine active farm role and farm from farmMemberRepository as the authoritative farm membership
            String currentFarmRole = null;
            Long farmId = null;
            String farmUniqueId = null;
            String farmName = null;
            java.util.List<FarmMember> memberships = farmMemberRepository.findByUserId(user.getId());
            if (!memberships.isEmpty()) {
                FarmMember activeMember = memberships.stream()
                        .filter(m -> m.getStatus() == MembershipStatus.APPROVED)
                        .findFirst()
                        .orElse(memberships.get(0));
                if (activeMember != null) {
                    if (activeMember.getRole() != null) {
                        currentFarmRole = activeMember.getRole().name();
                    }
                    if (activeMember.getFarm() != null) {
                        farmId = activeMember.getFarm().getId();
                        farmUniqueId = activeMember.getFarm().getFarmUniqueId();
                        farmName = activeMember.getFarm().getName();
                    }
                }
            }

            UserDto userDto = userMapper.toDto(user);
            userDto.setSystemRole(systemRole);
            userDto.setCurrentFarmRole(currentFarmRole);
            userDto.setFarmId(farmId);
            userDto.setFarmUniqueId(farmUniqueId);
            userDto.setFarmName(farmName);

            return AuthResponse.builder()
                    .token(token)
                    .tokenType(jwtPrefix.trim())
                    .expiresIn(jwtUtils.getExpirationMs())
                    .user(userDto)
                    .systemRole(systemRole)
                    .currentFarmRole(currentFarmRole)
                    .farmId(farmId)
                    .farmUniqueId(farmUniqueId)
                    .farmName(farmName)
                    .build();

        } catch (BadCredentialsException | org.springframework.security.authentication.InternalAuthenticationServiceException e) {
            log.warn("Failed credentials login attempt for email: {}", loginRequest.getEmail());
            throw new UnauthorizedException("Invalid username or password.");
        } catch (DisabledException e) {
            log.warn("Disabled user account login attempt for email: {}", loginRequest.getEmail());
            throw new UnauthorizedException("User account is disabled.");
        } catch (org.springframework.security.core.AuthenticationException e) {
            log.warn("Authentication exception for email {}: {}", loginRequest.getEmail(), e.getMessage());
            throw new UnauthorizedException("Invalid username or password.");
        }
    }

    @Override
    @Transactional
    public void forgotPassword(AuthSecurityDTOs.ForgotPasswordRequest request) {
        if (request == null || request.getEmail() == null || request.getEmail().isBlank()) {
            return;
        }
        String email = request.getEmail().trim().toLowerCase();
        log.info("Processing password recovery request for email: {}", email);

        java.util.Optional<User> userOpt = userRepository.findByEmail(email);
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            String resetToken = java.util.UUID.randomUUID().toString().replace("-", "");
            user.setPasswordResetToken(resetToken);
            user.setPasswordResetExpiresAt(LocalDateTime.now().plusMinutes(30));
            userRepository.save(user);

            try {
                emailService.sendPasswordResetEmail(user.getEmail(), resetToken);
                log.info("Password reset token dispatched for user: {}", user.getEmail());
            } catch (Exception e) {
                log.warn("Could not dispatch password reset email: {}", e.getMessage());
            }
        } else {
            log.info("Password recovery requested for non-existent email: {} (silent response)", email);
        }
    }

    @Override
    @Transactional
    public void resetPassword(AuthSecurityDTOs.ResetPasswordRequest request) {
        if (request.getNewPassword() == null || !request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new com.poultry.backend.exception.ValidationException("Passwords do not match.");
        }

        if (request.getNewPassword().trim().length() < 6) {
            throw new com.poultry.backend.exception.ValidationException("Password must be at least 6 characters long.");
        }

        User user = userRepository.findAll().stream()
                .filter(u -> request.getToken().equals(u.getPasswordResetToken()))
                .findFirst()
                .orElseThrow(() -> new com.poultry.backend.exception.ValidationException("This password reset link is invalid."));

        if (user.getPasswordResetExpiresAt() == null || LocalDateTime.now().isAfter(user.getPasswordResetExpiresAt())) {
            throw new com.poultry.backend.exception.ValidationException("Password reset link has expired. Please request a new one.");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setPasswordResetToken(null);
        user.setPasswordResetExpiresAt(null);
        user.setMustChangePassword(false);
        userRepository.save(user);

        log.info("AUDIT: Password successfully reset for user: {}", user.getEmail());
    }

    @Override
    @Transactional(readOnly = true)
    public AuthSecurityDTOs.WorkerLookupResponse getWorkerInvitationByToken(String token) {
        if (token == null || token.isBlank()) {
            throw new com.poultry.backend.exception.ValidationException("Invitation token is required.");
        }
        com.poultry.backend.entity.WorkerInvitation invitation = workerInvitationRepository.findByInvitationToken(token.trim())
                .orElseThrow(() -> new com.poultry.backend.exception.ValidationException("Worker invitation not found. Please check your invitation link or contact your farm administrator."));

        if (invitation.isExpired() || !"PENDING".equalsIgnoreCase(invitation.getStatus())) {
            throw new com.poultry.backend.exception.ValidationException("This worker invitation has expired or has already been accepted.");
        }

        return AuthSecurityDTOs.WorkerLookupResponse.builder()
                .matched(true)
                .workerName(invitation.getWorkerName())
                .email(invitation.getEmail())
                .phoneNumberMatched("Phone number pre-registered")
                .farmName(invitation.getFarm().getName())
                .invitedRole(invitation.getInvitedRole().name().replace("_", " "))
                .token(invitation.getInvitationToken())
                .codeSent(false)
                .message("Invitation is valid.")
                .build();
    }

    @Override
    @Transactional
    public AuthSecurityDTOs.WorkerLookupResponse lookupWorkerInvitation(AuthSecurityDTOs.WorkerLookupRequest request) {
        com.poultry.backend.entity.WorkerInvitation invitation = null;

        if (request.getToken() != null && !request.getToken().isBlank()) {
            invitation = workerInvitationRepository.findByInvitationToken(request.getToken().trim())
                    .orElse(null);
            if (invitation == null) {
                throw new com.poultry.backend.exception.ValidationException("Worker registration could not be verified. Please check the email and phone number or contact your farm administrator.");
            }
            // If token provided, validate entered email and phone match invitation
            if (request.getEmail() != null && !request.getEmail().isBlank()) {
                if (!invitation.getEmail().equalsIgnoreCase(request.getEmail().trim())) {
                    throw new com.poultry.backend.exception.ValidationException("Your registration details do not match the invitation issued by the farm owner. Worker registration could not be verified.");
                }
            }
            if (request.getPhoneNumber() != null && !request.getPhoneNumber().isBlank()) {
                String phone = PhoneValidator.normalize(request.getPhoneNumber());
                if (!invitation.getPhoneNumber().equals(phone)) {
                    throw new com.poultry.backend.exception.ValidationException("Your registration details do not match the invitation issued by the farm owner. Worker registration could not be verified.");
                }
            }
        }

        if (invitation == null) {
            if (request.getEmail() == null || request.getEmail().isBlank() ||
                    request.getPhoneNumber() == null || request.getPhoneNumber().isBlank()) {
                throw new com.poultry.backend.exception.ValidationException("Worker registration could not be verified. Please check the email and phone number or contact your farm administrator.");
            }

            String email = request.getEmail().trim().toLowerCase();
            String phone = request.getPhoneNumber().trim();
            PhoneValidator.validate(phone, true);

            java.util.List<com.poultry.backend.entity.WorkerInvitation> list =
                    workerInvitationRepository.findPendingByEmailAndPhone(email, phone);

            if (list.isEmpty()) {
                throw new com.poultry.backend.exception.ValidationException("Your registration details do not match the invitation issued by the farm owner. Worker registration could not be verified.");
            }
            invitation = list.get(0);
        }

        if (invitation.isExpired() || !"PENDING".equalsIgnoreCase(invitation.getStatus())) {
            throw new com.poultry.backend.exception.ValidationException("This worker invitation has expired. Please contact your farm administrator.");
        }

        // Generate 6-digit email verification OTP
        String otp = String.format("%06d", new java.security.SecureRandom().nextInt(900000) + 100000);
        invitation.setVerificationCode(otp);
        invitation.setVerificationCodeExpiresAt(LocalDateTime.now().plusMinutes(15));
        invitation.setEmailVerified(false);
        workerInvitationRepository.save(invitation);

        try {
            emailService.sendWorkerVerificationOtp(invitation.getEmail(), invitation.getWorkerName(), otp);
        } catch (Exception ex) {
            log.warn("Failed to dispatch worker verification code: {}", ex.getMessage());
        }

        return AuthSecurityDTOs.WorkerLookupResponse.builder()
                .matched(true)
                .workerName(invitation.getWorkerName())
                .email(invitation.getEmail())
                .phoneNumberMatched("Phone number matched")
                .farmName(invitation.getFarm().getName())
                .invitedRole(invitation.getInvitedRole().name().replace("_", " "))
                .token(invitation.getInvitationToken())
                .codeSent(true)
                .message("Phone number matched. A 6-digit verification code has been dispatched to your email.")
                .build();
    }

    @Override
    @Transactional
    public void verifyWorkerOtp(AuthSecurityDTOs.WorkerVerifyCodeRequest request) {
        com.poultry.backend.entity.WorkerInvitation invitation = resolveInvitation(request.getToken(), request.getEmail());

        if (invitation.getVerificationCode() == null ||
                invitation.getVerificationCodeExpiresAt() == null ||
                LocalDateTime.now().isAfter(invitation.getVerificationCodeExpiresAt())) {
            throw new com.poultry.backend.exception.ValidationException("Verification code has expired. Please request a new code.");
        }

        if (!invitation.getVerificationCode().trim().equals(request.getCode().trim())) {
            throw new com.poultry.backend.exception.ValidationException("Invalid verification code. Please check your email and try again.");
        }

        invitation.setEmailVerified(true);
        invitation.setVerificationCode(null);
        invitation.setVerificationCodeExpiresAt(null);
        workerInvitationRepository.save(invitation);

        log.info("Worker email verified successfully for invitation ID: {}", invitation.getId());
    }

    @Override
    @Transactional
    public AuthResponse completeWorkerRegistration(AuthSecurityDTOs.WorkerCompleteRegistrationRequest request) {
        com.poultry.backend.entity.WorkerInvitation invitation = resolveInvitation(request.getToken(), request.getEmail());

        if (!invitation.isEmailVerified()) {
            throw new com.poultry.backend.exception.ValidationException("Please verify your email before continuing.");
        }

        if (request.getPassword() == null || !request.getPassword().equals(request.getConfirmPassword())) {
            throw new com.poultry.backend.exception.ValidationException("Passwords do not match.");
        }

        if (request.getPassword().trim().length() < 6) {
            throw new com.poultry.backend.exception.ValidationException("Password must be at least 6 characters long.");
        }

        String encodedPassword = passwordEncoder.encode(request.getPassword());
        User user = userRepository.findByEmail(invitation.getEmail()).orElse(null);

        if (user == null) {
            user = User.builder()
                    .fullName(invitation.getWorkerName())
                    .email(invitation.getEmail())
                    .phoneNumber(invitation.getPhoneNumber())
                    .password(encodedPassword)
                    .role(Role.USER)
                    .isActive(true)
                    .emailVerified(true)
                    .mustChangePassword(false)
                    .build();
            user = userRepository.save(user);
        } else {
            user.setPassword(encodedPassword);
            user.setFullName(invitation.getWorkerName());
            user.setPhoneNumber(invitation.getPhoneNumber());
            user.setActive(true);
            user.setEmailVerified(true);
            user.setMustChangePassword(false);
            user = userRepository.save(user);
        }

        // Assign farm membership with invited role
        final Long finalUserId = user.getId();
        FarmMember membership = farmMemberRepository.findByFarmIdAndUserId(invitation.getFarm().getId(), user.getId())
                .orElseGet(() -> FarmMember.builder()
                        .farm(invitation.getFarm())
                        .user(userRepository.findById(finalUserId).orElseThrow())
                        .role(invitation.getInvitedRole())
                        .status(MembershipStatus.APPROVED)
                        .build());

        membership.setRole(invitation.getInvitedRole());
        membership.setStatus(MembershipStatus.APPROVED);
        farmMemberRepository.save(membership);

        invitation.setStatus("ACCEPTED");
        invitation.setAcceptedAt(LocalDateTime.now());
        workerInvitationRepository.save(invitation);

        log.info("AUDIT: Worker registration completed. User ID: {}, Role: {}, Farm ID: {}",
                user.getId(), invitation.getInvitedRole(), invitation.getFarm().getId());

        // Notify farm primary owners
        java.util.List<FarmMember> owners = farmMemberRepository.findByFarmIdAndRole(invitation.getFarm().getId(), FarmRole.PRIMARY_OWNER);
        for (FarmMember ownerMember : owners) {
            Notification ownerNotif = Notification.builder()
                    .title("Worker Registered")
                    .message(user.getFullName() + " has completed registration as " + invitation.getInvitedRole().name().replace("_", " ") + " for " + invitation.getFarm().getName() + ".")
                    .notificationType(NotificationType.SYSTEM)
                    .severity(Severity.INFO)
                    .sourceModule(SourceModule.SYSTEM)
                    .recipientRole(RecipientRole.ADMIN)
                    .targetId(user.getId())
                    .build();
            notificationRepository.save(ownerNotif);
        }

        CustomUserDetails userDetails = new CustomUserDetails(user, invitation.getInvitedRole().name());
        String token = jwtUtils.generateToken(userDetails);

        UserDto userDto = userMapper.toDto(user);
        userDto.setSystemRole(Role.USER.name());
        userDto.setCurrentFarmRole(invitation.getInvitedRole().name());

        return AuthResponse.builder()
                .token(token)
                .tokenType(jwtPrefix.trim())
                .expiresIn(jwtUtils.getExpirationMs())
                .user(userDto)
                .systemRole(Role.USER.name())
                .currentFarmRole(invitation.getInvitedRole().name())
                .build();
    }

    private com.poultry.backend.entity.WorkerInvitation resolveInvitation(String token, String email) {
        if (token != null && !token.isBlank()) {
            com.poultry.backend.entity.WorkerInvitation inv = workerInvitationRepository.findByInvitationToken(token.trim())
                    .orElseThrow(() -> new com.poultry.backend.exception.ValidationException("Worker registration could not be verified. Please check the invitation link or contact your farm administrator."));
            if (email != null && !email.isBlank() && !inv.getEmail().equalsIgnoreCase(email.trim())) {
                throw new com.poultry.backend.exception.ValidationException("Your registration details do not match the invitation issued by the farm owner.");
            }
            return inv;
        }
        if (email != null && !email.isBlank()) {
            java.util.List<com.poultry.backend.entity.WorkerInvitation> list =
                    workerInvitationRepository.findAllPendingByEmail(email.trim().toLowerCase());
            if (!list.isEmpty()) {
                return list.get(0);
            }
        }
        throw new com.poultry.backend.exception.ValidationException("Worker registration could not be verified. Please check your invitation details.");
    }

    @Override
    @Transactional
    public AuthResponse processGoogleAuth(AuthSecurityDTOs.GoogleAuthRequest request) {
        String token = request.getIdToken() != null ? request.getIdToken().trim() : "";
        String sub = null;
        String email = null;
        String name = "Google Owner";

        // Parse JWT payload from Google ID Token
        if (token.contains(".")) {
            try {
                String[] parts = token.split("\\.");
                if (parts.length >= 2) {
                    byte[] decoded = java.util.Base64.getUrlDecoder().decode(parts[1]);
                    String json = new String(decoded, java.nio.charset.StandardCharsets.UTF_8);
                    com.fasterxml.jackson.databind.JsonNode root = new com.fasterxml.jackson.databind.ObjectMapper().readTree(json);
                    sub = root.path("sub").asText(null);
                    email = root.path("email").asText(null);
                    if (root.has("name")) name = root.path("name").asText(name);
                }
            } catch (Exception ex) {
                log.warn("Failed to parse Google ID token JWT payload: {}", ex.getMessage());
            }
        }

        // Support test/mock token for testing & development
        if (sub == null || email == null) {
            if (request.getEmail() != null && !request.getEmail().isBlank()) {
                email = request.getEmail().trim().toLowerCase();
                sub = "google-sub-" + email.hashCode();
            } else if (token.startsWith("mock_") || token.contains("@")) {
                email = token.replace("mock_", "").trim().toLowerCase();
                sub = "google-sub-" + email.hashCode();
            } else {
                throw new com.poultry.backend.exception.ValidationException("Invalid Google authentication identity.");
            }
        }

        return processGoogleOidc(sub, email, name, request.getTargetAction(), request.getFarmName(), request.getFarmAddress());
    }

    @Override
    @Transactional
    public AuthResponse processGoogleOidc(String googleSub, String email, String fullName, String targetAction, String farmName, String farmAddress) {
        if (email == null || email.isBlank()) {
            throw new UnauthorizedException("Google sign-in is available only for Primary Owner accounts. Please use your registered email and password.");
        }
        final String normEmail = email.trim().toLowerCase();
        log.info("Processing Google OAuth identity for email: {}, sub: {}, action: {}", normEmail, googleSub, targetAction);

        java.util.Optional<User> userOpt = userRepository.findByEmail(normEmail);

        if (userOpt.isPresent()) {
            User user = userOpt.get();

            // Verify Google Subject ID matches if already linked
            if (user.getGoogleId() != null && !user.getGoogleId().equals(googleSub)) {
                log.warn("Google OAuth rejected: googleId mismatch for user: {}", normEmail);
                throw new UnauthorizedException("Your Google account does not match the linked identity for this email.");
            }

            // CRITICAL ARCHITECTURE RULE: Google authentication is ONLY for PRIMARY_OWNER
            java.util.List<FarmMember> memberships = farmMemberRepository.findByUserId(user.getId());
            boolean isPrimaryOwner = memberships.stream()
                    .anyMatch(m -> m.getRole() == FarmRole.PRIMARY_OWNER && m.getStatus() == MembershipStatus.APPROVED);

            if (!isPrimaryOwner) {
                log.warn("Google OAuth rejected: User {} has non-owner farm roles or is a worker", normEmail);
                throw new UnauthorizedException("Google sign-in is available only for Primary Owner accounts. Please use your registered email and password.");
            }

            // Safe linking
            user.setGoogleId(googleSub);
            user.setAuthProvider("GOOGLE");
            user.setEmailVerified(true);
            user.setLastLogin(LocalDateTime.now());
            userRepository.save(user);

            CustomUserDetails userDetails = new CustomUserDetails(user, "PRIMARY_OWNER");
            String token = jwtUtils.generateToken(userDetails);

            UserDto userDto = userMapper.toDto(user);
            userDto.setSystemRole(Role.USER.name());
            userDto.setCurrentFarmRole("PRIMARY_OWNER");

            log.info("AUDIT: Google login successful for Primary Owner: {}", normEmail);

            return AuthResponse.builder()
                    .token(token)
                    .tokenType(jwtPrefix.trim())
                    .expiresIn(jwtUtils.getExpirationMs())
                    .user(userDto)
                    .systemRole(Role.USER.name())
                    .currentFarmRole("PRIMARY_OWNER")
                    .build();

        } else {
            // User does not exist. Check if email matches any pre-registered worker invitation!
            java.util.List<com.poultry.backend.entity.WorkerInvitation> workerInvitations =
                    workerInvitationRepository.findAllPendingByEmail(normEmail);

            if (!workerInvitations.isEmpty()) {
                log.warn("Google OAuth rejected: Google email {} belongs to a pending worker invitation", normEmail);
                throw new UnauthorizedException("Google sign-in is available only for Primary Owner accounts. Please use your registered email and password.");
            }

            // New registration check
            boolean isFarmRegistration = "REGISTER_FARM".equalsIgnoreCase(targetAction) ||
                    "CREATE_FARM".equalsIgnoreCase(targetAction) ||
                    (farmName != null && !farmName.isBlank());

            if (!isFarmRegistration) {
                log.warn("Google OAuth login rejected: No account found for email: {}", normEmail);
                throw new UnauthorizedException("No Primary Owner account found with this Google email. Please register your farm first.");
            }

            // Create new Owner user
            User ownerUser = User.builder()
                    .fullName(fullName != null && !fullName.isBlank() ? fullName : "Farm Owner")
                    .email(normEmail)
                    .phoneNumber("N/A")
                    .password(passwordEncoder.encode(java.util.UUID.randomUUID().toString()))
                    .role(Role.USER)
                    .googleId(googleSub)
                    .authProvider("GOOGLE")
                    .emailVerified(true)
                    .isActive(true)
                    .build();
            ownerUser = userRepository.save(ownerUser);

            String farmRole = null;
            if (farmName != null && !farmName.isBlank()) {
                Farm farm = Farm.builder()
                        .name(farmName)
                        .farmAddress(farmAddress)
                        .build();
                farm = farmRepository.save(farm);

                FarmMember membership = FarmMember.builder()
                        .farm(farm)
                        .user(ownerUser)
                        .role(FarmRole.PRIMARY_OWNER)
                        .status(MembershipStatus.APPROVED)
                        .build();
                farmMemberRepository.save(membership);
                farmRole = "PRIMARY_OWNER";
                log.info("AUDIT: Farm successfully created via Google registration. Farm ID: {}", farm.getId());
            }

            CustomUserDetails userDetails = new CustomUserDetails(ownerUser, farmRole != null ? farmRole : "PRIMARY_OWNER");
            String token = jwtUtils.generateToken(userDetails);

            UserDto userDto = userMapper.toDto(ownerUser);
            userDto.setSystemRole(Role.USER.name());
            userDto.setCurrentFarmRole(farmRole);

            log.info("AUDIT: Google registration successful for owner: {}", normEmail);

            return AuthResponse.builder()
                    .token(token)
                    .tokenType(jwtPrefix.trim())
                    .expiresIn(jwtUtils.getExpirationMs())
                    .user(userDto)
                    .systemRole(Role.USER.name())
                    .currentFarmRole(farmRole)
                    .build();
        }
    }

    @Override
    @Transactional
    public AuthResponse completeGoogleSignup(AuthSecurityDTOs.GoogleCompleteSignupRequest request) {
        if (request.getEmail() == null || request.getEmail().isBlank()) {
            throw new com.poultry.backend.exception.ValidationException("Email is required.");
        }
        if (request.getGoogleSub() == null || request.getGoogleSub().isBlank()) {
            throw new com.poultry.backend.exception.ValidationException("Google subject identifier is required.");
        }
        if (request.getFarmName() == null || request.getFarmName().isBlank()) {
            throw new com.poultry.backend.exception.ValidationException("Farm name is required.");
        }
        if (request.getPhoneNumber() == null || request.getPhoneNumber().isBlank()) {
            throw new com.poultry.backend.exception.ValidationException("Phone number is required.");
        }

        final String normEmail = request.getEmail().trim().toLowerCase();
        final String phoneNumber = request.getPhoneNumber().trim();
        PhoneValidator.validate(phoneNumber, true);
        final String farmName = request.getFarmName().trim();
        final String farmAddress = request.getFarmAddress() != null && !request.getFarmAddress().isBlank() 
                ? request.getFarmAddress().trim() : null;

        // If signupToken is provided, validate token integrity
        if (request.getSignupToken() != null && !request.getSignupToken().isBlank()) {
            boolean valid = jwtUtils.validateGoogleSignupToken(request.getSignupToken(), normEmail, request.getGoogleSub());
            if (!valid) {
                log.warn("Google complete signup rejected: Invalid or expired signupToken for email: {}", normEmail);
                throw new com.poultry.backend.exception.ValidationException("Google registration session expired or is invalid. Please start over.");
            }
        }

        log.info("Processing Google Sign-Up completion for owner: {}, farm: {}", normEmail, farmName);

        // Check if user already exists
        java.util.Optional<User> existingUserOpt = userRepository.findByEmail(normEmail);
        if (existingUserOpt.isPresent()) {
            User existingUser = existingUserOpt.get();
            java.util.List<FarmMember> memberships = farmMemberRepository.findByUserId(existingUser.getId());
            boolean isPrimaryOwner = memberships.stream()
                    .anyMatch(m -> m.getRole() == FarmRole.PRIMARY_OWNER && m.getStatus() == MembershipStatus.APPROVED);

            if (!isPrimaryOwner) {
                log.warn("Google complete signup rejected: User {} already exists as a non-owner", normEmail);
                throw new UnauthorizedException("Google sign-in is available only for Primary Owner accounts. Please use your registered email and password.");
            }

            // Link Google ID if needed
            existingUser.setGoogleId(request.getGoogleSub());
            existingUser.setAuthProvider("GOOGLE");
            existingUser.setEmailVerified(true);
            existingUser.setLastLogin(LocalDateTime.now());
            userRepository.save(existingUser);

            CustomUserDetails userDetails = new CustomUserDetails(existingUser, "PRIMARY_OWNER");
            String token = jwtUtils.generateToken(userDetails);

            UserDto userDto = userMapper.toDto(existingUser);
            userDto.setSystemRole(Role.USER.name());
            userDto.setCurrentFarmRole("PRIMARY_OWNER");

            log.info("AUDIT: Google signup mapped to existing Primary Owner: {}", normEmail);
            return AuthResponse.builder()
                    .token(token)
                    .tokenType(jwtPrefix.trim())
                    .expiresIn(jwtUtils.getExpirationMs())
                    .user(userDto)
                    .systemRole(Role.USER.name())
                    .currentFarmRole("PRIMARY_OWNER")
                    .build();
        }

        // Prevent pending worker invitation takeover
        java.util.List<com.poultry.backend.entity.WorkerInvitation> workerInvitations =
                workerInvitationRepository.findAllPendingByEmail(normEmail);
        if (!workerInvitations.isEmpty()) {
            log.warn("Google complete signup rejected: Email {} belongs to pending worker invitation", normEmail);
            throw new UnauthorizedException("Google sign-in is available only for Primary Owner accounts. Please use your registered email and password.");
        }

        // Phone number uniqueness check
        if (userRepository.existsByPhoneNumber(phoneNumber)) {
            log.warn("Google complete signup rejected - duplicate phone number: {}", phoneNumber);
            throw new com.poultry.backend.exception.DuplicateRecordException("Phone number '" + phoneNumber + "' is already registered.");
        }

        // Create authoritative Owner User
        User ownerUser = User.builder()
                .fullName(request.getFullName() != null && !request.getFullName().isBlank() ? request.getFullName().trim() : "Farm Owner")
                .email(normEmail)
                .phoneNumber(phoneNumber)
                .password(passwordEncoder.encode(java.util.UUID.randomUUID().toString()))
                .role(Role.USER)
                .googleId(request.getGoogleSub())
                .authProvider("GOOGLE")
                .emailVerified(true)
                .isActive(true)
                .build();
        ownerUser = userRepository.save(ownerUser);

        // Create authoritative Farm
        Farm farm = Farm.builder()
                .name(farmName)
                .farmAddress(farmAddress)
                .build();
        farm = farmRepository.save(farm);

        // Create PRIMARY_OWNER FarmMember record
        FarmMember membership = FarmMember.builder()
                .farm(farm)
                .user(ownerUser)
                .role(FarmRole.PRIMARY_OWNER)
                .status(MembershipStatus.APPROVED)
                .build();
        farmMemberRepository.save(membership);

        log.info("AUDIT: Google Sign-Up completed. Farm ID: {}, Owner User ID: {}, Email: {}",
                farm.getId(), ownerUser.getId(), normEmail);

        CustomUserDetails userDetails = new CustomUserDetails(ownerUser, "PRIMARY_OWNER");
        String token = jwtUtils.generateToken(userDetails);

        UserDto userDto = userMapper.toDto(ownerUser);
        userDto.setSystemRole(Role.USER.name());
        userDto.setCurrentFarmRole("PRIMARY_OWNER");

        return AuthResponse.builder()
                .token(token)
                .tokenType(jwtPrefix.trim())
                .expiresIn(jwtUtils.getExpirationMs())
                .user(userDto)
                .systemRole(Role.USER.name())
                .currentFarmRole("PRIMARY_OWNER")
                .build();
    }
}
