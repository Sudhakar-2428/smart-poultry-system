package com.poultry.backend.service.impl;

import com.poultry.backend.dto.*;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.DuplicateRecordException;
import com.poultry.backend.exception.NotFoundException;
import com.poultry.backend.exception.ValidationException;
import com.poultry.backend.util.PhoneValidator;
import com.poultry.backend.repository.ChickenRepository;
import com.poultry.backend.repository.FarmMemberRepository;
import com.poultry.backend.repository.FarmRepository;
import com.poultry.backend.repository.UserRepository;
import com.poultry.backend.service.FarmService;
import com.poultry.backend.service.WeatherService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class FarmServiceImpl implements FarmService {

    private final FarmRepository farmRepository;
    private final FarmMemberRepository farmMemberRepository;
    private final UserRepository userRepository;
    private final WeatherService weatherService;
    private final ChickenRepository chickenRepository;

    @Override
    @Transactional
    public FarmResponse createFarm(FarmRequest request, String currentUserEmail) {
        log.info("Creating a new farm: {} for creator email: {}", request.getName(), currentUserEmail);

        User user = userRepository.findByEmail(currentUserEmail)
                .orElseThrow(() -> new NotFoundException("User not found with email: " + currentUserEmail));

        // Create Farm with coordinates and owner contact info if provided
        Farm farm = Farm.builder()
                .name(request.getName())
                .farmAddress(request.getFarmAddress())
                .phone(user.getPhoneNumber())
                .email(user.getEmail())
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .locationLastUpdated(request.getLatitude() != null && request.getLongitude() != null ? LocalDateTime.now() : null)
                .build();
        farm = farmRepository.save(farm);

        // Add creator as Primary Owner
        FarmMember membership = FarmMember.builder()
                .farm(farm)
                .user(user)
                .role(FarmRole.PRIMARY_OWNER)
                .status(MembershipStatus.APPROVED)
                .build();
        farmMemberRepository.save(membership);

        log.info("AUDIT: Farm successfully created. Farm ID: {}, Unique ID: {}, Join Code: {}, Lat: {}, Lon: {}", 
                farm.getId(), farm.getFarmUniqueId(), farm.getJoinCode(), farm.getLatitude(), farm.getLongitude());

        return mapToResponse(farm);
    }

    @Override
    @Transactional(readOnly = true)
    public FarmResponse getFarmById(Long id) {
        log.info("Fetching farm details for ID: {}", id);
        Farm farm = farmRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Farm not found with ID: " + id));
        return mapToResponse(farm);
    }

    @Override
    @Transactional(readOnly = true)
    public FarmResponse getFarmByUniqueId(String farmUniqueId) {
        log.info("Fetching farm details for unique ID: {}", farmUniqueId);
        Farm farm = farmRepository.findByFarmUniqueId(farmUniqueId)
                .orElseThrow(() -> new NotFoundException("Farm not found with unique ID: " + farmUniqueId));
        return mapToResponse(farm);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FarmResponse> getMyFarms(String currentUserEmail) {
        log.info("Fetching all active farms for user: {}", currentUserEmail);
        User user = userRepository.findByEmail(currentUserEmail)
                .orElseThrow(() -> new NotFoundException("User not found with email: " + currentUserEmail));

        List<FarmMember> memberships = farmMemberRepository.findByUserIdAndStatus(user.getId(), MembershipStatus.APPROVED);

        return memberships.stream()
                .map(FarmMember::getFarm)
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public String regenerateJoinCode(String farmUniqueId, String currentUserEmail) {
        log.info("Regenerating join code for farm: {} by user: {}", farmUniqueId, currentUserEmail);
        Farm farm = farmRepository.findByFarmUniqueId(farmUniqueId)
                .orElseThrow(() -> new NotFoundException("Farm not found with unique ID: " + farmUniqueId));

        validatePrimaryOwnerAccess(farm.getId(), currentUserEmail);

        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        java.security.SecureRandom random = new java.security.SecureRandom();
        StringBuilder sb = new StringBuilder(8);
        for (int i = 0; i < 8; i++) {
            sb.append(chars.charAt(random.nextInt(chars.length())));
        }
        String newCode = sb.toString();
        farm.setJoinCode(newCode);
        farmRepository.save(farm);

        log.info("AUDIT: Join code regenerated successfully. Farm ID: {}, New Join Code: {}", farm.getId(), newCode);
        return newCode;
    }

    @Override
    @Transactional
    public FarmResponse updateFarmLocation(Long farmId, FarmLocationUpdateRequest request, String currentUserEmail) {
        UpdateFarmLocationRequest dedicatedReq = UpdateFarmLocationRequest.builder()
                .farmAddress(request.getFarmAddress())
                .village(request.getVillage())
                .district(request.getDistrict())
                .state(request.getState())
                .country(request.getCountry())
                .pinCode(request.getPinCode())
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .locationAccuracyMeters(request.getLocationAccuracyMeters())
                .build();
        return updateFarmLocation(farmId, dedicatedReq, currentUserEmail);
    }

    @Override
    @Transactional
    public FarmResponse updateFarmLocation(Long farmId, UpdateFarmLocationRequest request, String currentUserEmail) {
        log.info("Updating location coordinates for Farm ID: {} by User: {}", farmId, currentUserEmail);

        Farm farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found with ID: " + farmId));

        // Strict Security Check: ONLY PRIMARY_OWNER can update farm location
        validatePrimaryOwnerAccess(farm.getId(), currentUserEmail);

        validateCoordinates(request.getLatitude(), request.getLongitude());

        if (request.getFarmAddress() != null) farm.setFarmAddress(request.getFarmAddress().trim());
        if (request.getVillage() != null) farm.setVillage(request.getVillage().trim());
        if (request.getDistrict() != null) farm.setDistrict(request.getDistrict().trim());
        if (request.getState() != null) farm.setState(request.getState().trim());
        if (request.getCountry() != null) farm.setCountry(request.getCountry().trim());
        if (request.getPinCode() != null) farm.setPinCode(request.getPinCode().trim());
        if (request.getLatitude() != null) farm.setLatitude(request.getLatitude());
        if (request.getLongitude() != null) farm.setLongitude(request.getLongitude());
        if (request.getLocationAccuracyMeters() != null) farm.setLocationAccuracyMeters(request.getLocationAccuracyMeters());
        farm.setLocationLastUpdated(LocalDateTime.now());

        farm = farmRepository.save(farm);

        // Immediately refresh cached weather for this farm
        try {
            weatherService.refreshFarmWeather(farmId);
            log.info("Refreshed weather for Farm ID: {} following location update", farmId);
        } catch (Exception e) {
            log.warn("Non-blocking exception refreshing weather post location update for Farm ID {}: {}", farmId, e.getMessage());
        }

        log.info("AUDIT: Farm location successfully updated for Farm ID: {}. Lat: {}, Lon: {}, Accuracy: {}", 
                farmId, farm.getLatitude(), farm.getLongitude(), farm.getLocationAccuracyMeters());
        return mapToResponse(farm);
    }

    private FarmResponse mapToResponse(Farm farm) {
        return FarmResponse.builder()
                .id(farm.getId())
                .name(farm.getName())
                .farmUniqueId(farm.getFarmUniqueId())
                .joinCode(farm.getJoinCode())
                .farmAddress(farm.getFarmAddress())
                .latitude(farm.getLatitude())
                .longitude(farm.getLongitude())
                .locationLastUpdated(farm.getLocationLastUpdated())
                .createdAt(farm.getCreatedAt())
                .updatedAt(farm.getUpdatedAt())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public FarmProfileResponse getFarmProfile(Long farmId, String currentUserEmail) {
        log.info("Fetching farm profile for farm ID: {} by user: {}", farmId, currentUserEmail);
        Farm farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found with ID: " + farmId));

        List<FarmMember> members = farmMemberRepository.findByFarmId(farm.getId());

        // Validate membership: caller must be an approved member of this farm (or super admin)
        User caller = userRepository.findByEmail(currentUserEmail).orElse(null);
        if (caller != null) {
            boolean isApprovedMember = members.stream().anyMatch(m ->
                    m.getUser() != null && m.getUser().getId().equals(caller.getId()) && m.getStatus() == MembershipStatus.APPROVED);
            boolean isSuperAdmin = caller.getRole() == Role.SUPER_ADMIN;
            if (!isApprovedMember && !isSuperAdmin) {
                log.warn("Access Denied: User {} is not an approved member of Farm ID {}", currentUserEmail, farmId);
                throw new AccessDeniedException("Access denied: You are not authorized to view this farm profile.");
            }
        }

        // Authoritative Primary Owner Resolution:
        // 1. If the current authenticated user is an approved PRIMARY_OWNER of this farm, they are the authoritative owner
        FarmMember ownerMember = members.stream()
                .filter(m -> m.getRole() == FarmRole.PRIMARY_OWNER && m.getStatus() == MembershipStatus.APPROVED)
                .filter(m -> m.getUser() != null && m.getUser().getEmail() != null && m.getUser().getEmail().equalsIgnoreCase(currentUserEmail))
                .findFirst()
                .orElse(null);

        // 2. If caller is another role (e.g., worker), resolve the approved PRIMARY_OWNER (ignoring legacy demo accounts)
        if (ownerMember == null) {
            ownerMember = members.stream()
                    .filter(m -> m.getRole() == FarmRole.PRIMARY_OWNER && m.getStatus() == MembershipStatus.APPROVED)
                    .filter(m -> m.getUser() != null && !isLegacyDemoUser(m.getUser().getEmail()))
                    .findFirst()
                    .orElse(null);
        }

        // 3. Fallback to any approved PRIMARY_OWNER
        if (ownerMember == null) {
            ownerMember = members.stream()
                    .filter(m -> m.getRole() == FarmRole.PRIMARY_OWNER && m.getStatus() == MembershipStatus.APPROVED)
                    .findFirst()
                    .orElse(null);
        }

        User ownerUser = ownerMember != null ? ownerMember.getUser() : null;
        String ownerName = ownerUser != null && ownerUser.getFullName() != null && !ownerUser.getFullName().isBlank()
                ? ownerUser.getFullName()
                : (ownerUser != null ? ownerUser.getEmail() : "Primary Owner");
        String ownerEmail = ownerUser != null && ownerUser.getEmail() != null && !ownerUser.getEmail().isBlank()
                ? ownerUser.getEmail()
                : (farm.getEmail() != null && !isLegacyDemoUser(farm.getEmail()) ? farm.getEmail() : null);
        String ownerPhone = ownerUser != null && ownerUser.getPhoneNumber() != null && !ownerUser.getPhoneNumber().isBlank()
                ? ownerUser.getPhoneNumber()
                : (farm.getPhone() != null && !farm.getPhone().isBlank() ? farm.getPhone() : null);

        long totalWorkers = members.stream()
                .filter(m -> m.getStatus() != MembershipStatus.REMOVED && m.getRole() != FarmRole.PRIMARY_OWNER)
                .count();

        long totalChickens = chickenRepository.count();

        String authProvider = ownerUser != null && ownerUser.getAuthProvider() != null
                ? ownerUser.getAuthProvider()
                : "LOCAL";

        String locationSource = farm.getLocationSource() != null
                ? farm.getLocationSource()
                : (farm.getLatitude() != null ? "Device GPS" : "Not configured");

        return FarmProfileResponse.builder()
                .farmId(farm.getId())
                .farmUniqueId(farm.getFarmUniqueId())
                .farmName(farm.getName())
                .logoUrl(farm.getLogoUrl())
                .ownerName(ownerName)
                .email(ownerEmail)
                .phone(ownerPhone)
                .farmAddress(farm.getFarmAddress())
                .village(farm.getVillage())
                .district(farm.getDistrict())
                .state(farm.getState())
                .country(farm.getCountry())
                .pinCode(farm.getPinCode())
                .latitude(farm.getLatitude())
                .longitude(farm.getLongitude())
                .locationAccuracyMeters(farm.getLocationAccuracyMeters())
                .locationSource(locationSource)
                .locationLastUpdated(farm.getLocationLastUpdated())
                .authProvider(authProvider)
                .farmStatus("Active")
                .totalWorkers(totalWorkers)
                .totalChickens(totalChickens)
                .createdAt(farm.getCreatedAt())
                .updatedAt(farm.getUpdatedAt())
                .build();
    }

    private boolean isLegacyDemoUser(String email) {
        if (email == null) return false;
        String lower = email.toLowerCase();
        return lower.contains("localdev@poultry.com") || lower.contains("workerdev@poultry.com");
    }

    @Override
    @Transactional
    public FarmProfileResponse updateFarmProfile(Long farmId, FarmProfileUpdateRequest request, String currentUserEmail) {
        log.info("Updating farm profile for farm ID: {} by user: {}", farmId, currentUserEmail);
        Farm farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found with ID: " + farmId));

        // Strict Security Check: ONLY PRIMARY_OWNER can update farm profile/location
        validatePrimaryOwnerAccess(farm.getId(), currentUserEmail);

        // 1. Update Farm Name
        if (request.getFarmName() != null) {
            String farmName = request.getFarmName().trim();
            if (farmName.isBlank()) {
                throw new ValidationException("Farm name is required and cannot be blank.");
            }
            farm.setName(farmName);
        }

        // 2. Identify Authoritative Primary Owner user (prioritize caller who is authenticated PRIMARY_OWNER)
        List<FarmMember> members = farmMemberRepository.findByFarmId(farm.getId());
        FarmMember ownerMember = members.stream()
                .filter(m -> m.getRole() == FarmRole.PRIMARY_OWNER && m.getStatus() == MembershipStatus.APPROVED)
                .filter(m -> m.getUser() != null && m.getUser().getEmail() != null && m.getUser().getEmail().equalsIgnoreCase(currentUserEmail))
                .findFirst()
                .orElse(null);

        if (ownerMember == null) {
            ownerMember = members.stream()
                    .filter(m -> m.getRole() == FarmRole.PRIMARY_OWNER && m.getStatus() == MembershipStatus.APPROVED)
                    .filter(m -> m.getUser() != null && !isLegacyDemoUser(m.getUser().getEmail()))
                    .findFirst()
                    .orElse(null);
        }

        if (ownerMember == null) {
            ownerMember = members.stream()
                    .filter(m -> m.getRole() == FarmRole.PRIMARY_OWNER)
                    .findFirst()
                    .orElse(null);
        }
        User ownerUser = ownerMember != null ? ownerMember.getUser() : null;

        // 3. Update Primary Owner Name
        if (request.getOwnerName() != null && ownerUser != null) {
            String ownerName = request.getOwnerName().trim();
            if (ownerName.isBlank()) {
                throw new ValidationException("Primary owner name is required and cannot be blank.");
            }
            ownerUser.setFullName(ownerName);
        }

        // 4. Update Primary Owner Phone
        if (request.getPhone() != null && ownerUser != null) {
            String phone = request.getPhone().trim();
            if (!phone.isBlank()) {
                PhoneValidator.validate(phone, true);
                if (!phone.equals(ownerUser.getPhoneNumber())) {
                    boolean existsOther = userRepository.findAll().stream()
                            .anyMatch(u -> !u.getId().equals(ownerUser.getId()) && phone.equals(u.getPhoneNumber()));
                    if (existsOther) {
                        throw new DuplicateRecordException("Phone number '" + phone + "' is already registered by another user.");
                    }
                }
                ownerUser.setPhoneNumber(phone);
                farm.setPhone(phone);
            }
        }

        // 5. Safe Primary Owner Email Update
        if (request.getEmail() != null && ownerUser != null) {
            String newEmail = request.getEmail().trim().toLowerCase();
            if (!newEmail.isBlank() && !newEmail.equalsIgnoreCase(ownerUser.getEmail())) {
                if (!newEmail.matches("^[A-Za-z0-9+_.-]+@(.+)$")) {
                    throw new ValidationException("Invalid email format.");
                }
                java.util.Optional<User> existingUser = userRepository.findByEmail(newEmail);
                if (existingUser.isPresent() && !existingUser.get().getId().equals(ownerUser.getId())) {
                    throw new ValidationException("Email is already registered to another account.");
                }
                ownerUser.setEmail(newEmail);
                farm.setEmail(newEmail);
                log.info("Primary owner email safely updated to: {} for user ID: {}", newEmail, ownerUser.getId());
            }
        }

        if (ownerUser != null) {
            userRepository.save(ownerUser);
        }

        // 6. Validate Coordinates & Update Location
        validateCoordinates(request.getLatitude(), request.getLongitude());

        if (request.getFarmAddress() != null) {
            farm.setFarmAddress(request.getFarmAddress().trim());
        }
        if (request.getVillage() != null) {
            farm.setVillage(request.getVillage().trim());
        }
        if (request.getDistrict() != null) {
            farm.setDistrict(request.getDistrict().trim());
        }
        if (request.getState() != null) {
            farm.setState(request.getState().trim());
        }
        if (request.getCountry() != null) {
            farm.setCountry(request.getCountry().trim());
        }
        if (request.getPinCode() != null) {
            farm.setPinCode(request.getPinCode().trim());
        }
        if (request.getLatitude() != null) {
            farm.setLatitude(request.getLatitude());
        }
        if (request.getLongitude() != null) {
            farm.setLongitude(request.getLongitude());
        }
        if (request.getLocationAccuracyMeters() != null) {
            farm.setLocationAccuracyMeters(request.getLocationAccuracyMeters());
        }
        if (request.getLocationSource() != null && !request.getLocationSource().isBlank()) {
            farm.setLocationSource(request.getLocationSource().trim());
        } else if (request.getLatitude() != null && farm.getLocationSource() == null) {
            farm.setLocationSource("Device GPS");
        }
        farm.setLocationLastUpdated(LocalDateTime.now());

        farm = farmRepository.save(farm);
        log.info("Successfully persisted farm profile for farm ID: {}", farmId);

        // Refresh cached weather
        try {
            weatherService.refreshFarmWeather(farmId);
        } catch (Exception e) {
            log.warn("Non-blocking exception refreshing weather post profile update for Farm ID {}: {}", farmId, e.getMessage());
        }

        return getFarmProfile(farmId, currentUserEmail);
    }

    @Override
    @Transactional
    public FarmProfileResponse updateFarmLocationProfile(Long farmId, UpdateFarmLocationRequest request, String currentUserEmail) {
        FarmProfileUpdateRequest profileReq = FarmProfileUpdateRequest.builder()
                .farmName(request.getFarmName())
                .ownerName(request.getOwnerName())
                .email(request.getEmail())
                .phone(request.getPhone())
                .farmAddress(request.getFarmAddress())
                .village(request.getVillage())
                .district(request.getDistrict())
                .state(request.getState())
                .country(request.getCountry())
                .pinCode(request.getPinCode())
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .locationAccuracyMeters(request.getLocationAccuracyMeters())
                .locationSource(request.getLocationSource())
                .build();
        return updateFarmProfile(farmId, profileReq, currentUserEmail);
    }

    @Override
    @Transactional
    public FarmProfileResponse uploadFarmLogo(Long farmId, MultipartFile file, String currentUserEmail) {
        log.info("Uploading farm logo for farm ID: {} by user: {}", farmId, currentUserEmail);
        Farm farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found with ID: " + farmId));

        validatePrimaryOwnerAccess(farm.getId(), currentUserEmail);

        if (file == null || file.isEmpty()) {
            throw new ValidationException("File cannot be empty.");
        }

        if (file.getSize() > 5 * 1024 * 1024) {
            throw new ValidationException("Logo file size cannot exceed 5 MB.");
        }

        String filename = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase() : "";
        String contentType = file.getContentType() != null ? file.getContentType().toLowerCase() : "";

        boolean isValidExt = filename.endsWith(".jpg") || filename.endsWith(".jpeg") || filename.endsWith(".png") || filename.endsWith(".webp");
        boolean isValidMime = contentType.contains("image/jpeg") || contentType.contains("image/jpg") || contentType.contains("image/png") || contentType.contains("image/webp");

        if (!isValidExt && !isValidMime) {
            throw new ValidationException("Invalid file format. Allowed formats: JPG, JPEG, PNG, WEBP.");
        }

        try {
            String base64 = java.util.Base64.getEncoder().encodeToString(file.getBytes());
            String mime = contentType.isBlank() ? "image/png" : contentType;
            String dataUrl = "data:" + mime + ";base64," + base64;
            farm.setLogoUrl(dataUrl);
            farmRepository.save(farm);
            log.info("Successfully uploaded farm logo for farm ID: {}", farmId);
        } catch (Exception e) {
            log.error("Failed to read logo file bytes", e);
            throw new ValidationException("Could not process uploaded image file.");
        }

        return getFarmProfile(farmId, currentUserEmail);
    }

    @Override
    @Transactional
    public FarmProfileResponse deleteFarmLogo(Long farmId, String currentUserEmail) {
        log.info("Deleting farm logo for farm ID: {} by user: {}", farmId, currentUserEmail);
        Farm farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found with ID: " + farmId));

        validatePrimaryOwnerAccess(farm.getId(), currentUserEmail);

        farm.setLogoUrl(null);
        farmRepository.save(farm);
        log.info("Successfully deleted farm logo for farm ID: {}", farmId);

        return getFarmProfile(farmId, currentUserEmail);
    }

    private void validateCoordinates(Double latitude, Double longitude) {
        if (latitude != null) {
            if (latitude < -90.0 || latitude > 90.0) {
                throw new ValidationException("Latitude must be between -90 and 90 degrees");
            }
        }
        if (longitude != null) {
            if (longitude < -180.0 || longitude > 180.0) {
                throw new ValidationException("Longitude must be between -180 and 180 degrees");
            }
        }
    }

    private void validatePrimaryOwnerAccess(Long farmId, String currentUserEmail) {
        User caller = userRepository.findByEmail(currentUserEmail)
                .orElseThrow(() -> new NotFoundException("User not found with email: " + currentUserEmail));

        FarmMember callerMembership = farmMemberRepository.findByFarmIdAndUserId(farmId, caller.getId())
                .orElseThrow(() -> new AccessDeniedException("You are not a member of this farm."));

        if (callerMembership.getStatus() != MembershipStatus.APPROVED) {
            throw new AccessDeniedException("Your membership status is not approved.");
        }

        if (callerMembership.getRole() != FarmRole.PRIMARY_OWNER) {
            log.warn("Access Denied: User {} with role {} attempted to update Farm {} profile/location",
                    currentUserEmail, callerMembership.getRole(), farmId);
            throw new AccessDeniedException("Only the Primary Farm Owner can edit farm profile and location information.");
        }
    }
}
