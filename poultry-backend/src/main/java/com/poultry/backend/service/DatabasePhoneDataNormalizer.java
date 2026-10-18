package com.poultry.backend.service;

import com.poultry.backend.entity.Customer;
import com.poultry.backend.entity.Farm;
import com.poultry.backend.entity.FeedSupplier;
import com.poultry.backend.entity.User;
import com.poultry.backend.entity.WorkerInvitation;
import com.poultry.backend.repository.CustomerRepository;
import com.poultry.backend.repository.FarmRepository;
import com.poultry.backend.repository.FeedSupplierRepository;
import com.poultry.backend.repository.UserRepository;
import com.poultry.backend.repository.WorkerInvitationRepository;
import com.poultry.backend.util.PhoneValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Order(100)
public class DatabasePhoneDataNormalizer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final FarmRepository farmRepository;
    private final WorkerInvitationRepository workerInvitationRepository;
    private final CustomerRepository customerRepository;
    private final FeedSupplierRepository feedSupplierRepository;

    @Override
    @Transactional
    public void run(String... args) {
        normalizeAllDatabasePhoneNumbers();
    }

    @Transactional
    public void normalizeAllDatabasePhoneNumbers() {
        log.info("[Phone Normalization] Starting safe audit and normalization of phone numbers across all tables...");

        // 1. Users table
        try {
            List<User> users = userRepository.findAll();
            for (User user : users) {
                String original = user.getPhoneNumber();
                if (original != null && !PhoneValidator.isValid(original)) {
                    String normalized = PhoneValidator.safelyNormalize(original);
                    if (PhoneValidator.isValid(normalized)) {
                        // Check if another user already has this normalized phone number (unique constraint)
                        boolean alreadyTaken = userRepository.existsByPhoneNumber(normalized);
                        if (!alreadyTaken) {
                            user.setPhoneNumber(normalized);
                            userRepository.save(user);
                            log.info("[Phone Normalization] Successfully normalized User [id={}, email={}] phone from '{}' to '{}'",
                                    user.getId(), user.getEmail(), original, normalized);
                        } else {
                            log.warn("[Phone Normalization] Cannot auto-normalize User [id={}, email={}] phone '{}' -> '{}' because phone number is already registered by another user. Flagged for manual update.",
                                    user.getId(), user.getEmail(), original, normalized);
                        }
                    } else {
                        log.warn("[Phone Normalization] User [id={}, email={}] has non-convertible phone '{}'. Preserved as-is and flagged for manual update.",
                                user.getId(), user.getEmail(), original);
                    }
                }
            }
        } catch (Exception e) {
            log.error("[Phone Normalization] Error during users phone normalization: {}", e.getMessage());
        }

        // 2. Farms table
        try {
            List<Farm> farms = farmRepository.findAll();
            for (Farm farm : farms) {
                String original = farm.getPhone();
                if (original != null && !PhoneValidator.isValid(original)) {
                    String normalized = PhoneValidator.safelyNormalize(original);
                    if (PhoneValidator.isValid(normalized)) {
                        farm.setPhone(normalized);
                        farmRepository.save(farm);
                        log.info("[Phone Normalization] Successfully normalized Farm [id={}, name={}] phone from '{}' to '{}'",
                                farm.getId(), farm.getName(), original, normalized);
                    } else {
                        log.warn("[Phone Normalization] Farm [id={}, name={}] has non-convertible phone '{}'. Flagged for manual update.",
                                farm.getId(), farm.getName(), original);
                    }
                }
            }
        } catch (Exception e) {
            log.error("[Phone Normalization] Error during farms phone normalization: {}", e.getMessage());
        }

        // 3. Worker Invitations table
        try {
            List<WorkerInvitation> invitations = workerInvitationRepository.findAll();
            for (WorkerInvitation inv : invitations) {
                String original = inv.getPhoneNumber();
                if (original != null && !PhoneValidator.isValid(original)) {
                    String normalized = PhoneValidator.safelyNormalize(original);
                    if (PhoneValidator.isValid(normalized)) {
                        inv.setPhoneNumber(normalized);
                        workerInvitationRepository.save(inv);
                        log.info("[Phone Normalization] Successfully normalized WorkerInvitation [id={}, email={}] phone from '{}' to '{}'",
                                inv.getId(), inv.getEmail(), original, normalized);
                    }
                }
            }
        } catch (Exception e) {
            log.error("[Phone Normalization] Error during invitations phone normalization: {}", e.getMessage());
        }

        // 4. Customers table
        try {
            List<Customer> customers = customerRepository.findAll();
            for (Customer c : customers) {
                String original = c.getPhoneNumber();
                if (original != null && !PhoneValidator.isValid(original)) {
                    String normalized = PhoneValidator.safelyNormalize(original);
                    if (PhoneValidator.isValid(normalized)) {
                        c.setPhoneNumber(normalized);
                        customerRepository.save(c);
                        log.info("[Phone Normalization] Successfully normalized Customer [id={}, name={}] phone from '{}' to '{}'",
                                c.getId(), c.getCustomerName(), original, normalized);
                    }
                }
            }
        } catch (Exception e) {
            log.error("[Phone Normalization] Error during customers phone normalization: {}", e.getMessage());
        }

        // 5. Feed Suppliers table
        try {
            List<FeedSupplier> suppliers = feedSupplierRepository.findAll();
            for (FeedSupplier s : suppliers) {
                String original = s.getPhoneNumber();
                if (original != null && !PhoneValidator.isValid(original)) {
                    String normalized = PhoneValidator.safelyNormalize(original);
                    if (PhoneValidator.isValid(normalized)) {
                        s.setPhoneNumber(normalized);
                        feedSupplierRepository.save(s);
                        log.info("[Phone Normalization] Successfully normalized FeedSupplier [id={}, name={}] phone from '{}' to '{}'",
                                s.getId(), s.getSupplierName(), original, normalized);
                    }
                }
            }
        } catch (Exception e) {
            log.error("[Phone Normalization] Error during suppliers phone normalization: {}", e.getMessage());
        }

        log.info("[Phone Normalization] Phone number audit and normalization completed.");
    }
}
