package com.pragati.canteen.service;

import com.pragati.canteen.dto.AdminCreateUserRequest;
import com.pragati.canteen.dto.AdminUpdateUserRequest;
import com.pragati.canteen.dto.UserDto;
import com.pragati.canteen.entity.User;
import com.pragati.canteen.enums.Role;
import com.pragati.canteen.exception.DuplicateResourceException;
import com.pragati.canteen.exception.InvalidOperationException;
import com.pragati.canteen.exception.ResourceNotFoundException;
import com.pragati.canteen.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin-only service for viewing, creating, editing, and managing Student and Faculty accounts.
 * Strictly prohibits Admin creation/role escalation and never returns password hashes or secrets.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public Page<UserDto> searchUsers(Role role, Boolean active, String search, Pageable pageable) {
        String cleanSearch = (search != null && !search.trim().isEmpty()) ? search.trim() : null;
        return userRepository.searchUsersAdmin(role, active, cleanSearch, pageable)
                .map(UserDto::fromEntity);
    }

    @Transactional(readOnly = true)
    public UserDto getUserById(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User with ID " + userId + " not found."));
        return UserDto.fromEntity(user);
    }

    /**
     * Creates a new Student or Faculty account using BCrypt password hashing.
     * Acting admin identity is derived from the authenticated SecurityContext.
     */
    @Transactional
    public UserDto createUser(AdminCreateUserRequest request) {
        if (request == null) {
            throw new InvalidOperationException("User creation request is required.");
        }

        if (request.getRole() != Role.STUDENT && request.getRole() != Role.FACULTY) {
            throw new InvalidOperationException("Only STUDENT or FACULTY accounts can be created through this portal.");
        }

        if (request.getConfirmPassword() != null && !request.getPassword().equals(request.getConfirmPassword())) {
            throw new InvalidOperationException("Password and Confirm Password do not match.");
        }

        String regId = request.getRegistrationId().trim().toUpperCase();
        String email = request.getEmail().trim().toLowerCase();

        if (userRepository.existsByRegistrationIdIgnoreCase(regId)) {
            throw new DuplicateResourceException("A user with College ID / Registration Number '" + regId + "' already exists.");
        }

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("A user with email '" + email + "' already exists.");
        }

        String phone = (request.getPhone() != null && !request.getPhone().trim().isEmpty())
                ? request.getPhone().trim()
                : null;
        String department = (request.getDepartment() != null && !request.getDepartment().trim().isEmpty())
                ? request.getDepartment().trim()
                : null;

        User user = User.builder()
                .fullName(request.getFullName().trim())
                .registrationId(regId)
                .email(email)
                .password(passwordEncoder.encode(request.getPassword()))
                .phone(phone)
                .department(department)
                .role(request.getRole())
                .active(true)
                .build();

        User saved = userRepository.save(user);
        String actingAdmin = getActingAdminIdentity();
        log.info("Admin '{}' created {} account: id={}, registrationId='{}'",
                actingAdmin, saved.getRole(), saved.getId(), saved.getRegistrationId());

        return UserDto.fromEntity(saved);
    }

    /**
     * Updates a Student or Faculty user's profile information.
     * Prevents modifying Admin accounts or escalating any account to ADMIN.
     */
    @Transactional
    public UserDto updateUser(Long userId, AdminUpdateUserRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User with ID " + userId + " not found."));

        if (user.getRole() == Role.ADMIN) {
            throw new InvalidOperationException("Cannot modify an ADMIN account through the user directory.");
        }

        if (request.getRole() != null) {
            if (request.getRole() != Role.STUDENT && request.getRole() != Role.FACULTY) {
                throw new InvalidOperationException("Role must be STUDENT or FACULTY. Promotion to ADMIN is not allowed.");
            }
            user.setRole(request.getRole());
        }

        String nextEmail = request.getEmail().trim().toLowerCase();
        if (!nextEmail.equalsIgnoreCase(user.getEmail()) && userRepository.existsByEmailIgnoreCase(nextEmail)) {
            throw new DuplicateResourceException("Another user with email '" + nextEmail + "' already exists.");
        }

        user.setFullName(request.getFullName().trim());
        user.setEmail(nextEmail);
        user.setPhone(request.getPhone() != null && !request.getPhone().trim().isEmpty() ? request.getPhone().trim() : null);
        user.setDepartment(request.getDepartment() != null && !request.getDepartment().trim().isEmpty() ? request.getDepartment().trim() : null);

        User saved = userRepository.save(user);
        String actingAdmin = getActingAdminIdentity();
        log.info("Admin '{}' updated user '{}' (id={}, role={})",
                actingAdmin, saved.getRegistrationId(), saved.getId(), saved.getRole());

        return UserDto.fromEntity(saved);
    }

    /**
     * Activates or deactivates a Student or Faculty account.
     * Prevents disabling Admin accounts or self-deactivation.
     */
    @Transactional
    public UserDto updateUserStatus(Long userId, boolean active) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User with ID " + userId + " not found."));

        if (user.getRole() == Role.ADMIN) {
            throw new InvalidOperationException("Cannot modify active status of an ADMIN account.");
        }

        String actingAdmin = getActingAdminIdentity();
        if (actingAdmin != null && actingAdmin.equalsIgnoreCase(user.getRegistrationId())) {
            throw new InvalidOperationException("Administrators cannot deactivate their own account.");
        }

        user.setActive(active);
        User saved = userRepository.save(user);
        log.info("Admin '{}' updated user '{}' (id={}, role={}) active={}",
                actingAdmin, saved.getRegistrationId(), saved.getId(), saved.getRole(), saved.isActive());

        return UserDto.fromEntity(saved);
    }

    private String getActingAdminIdentity() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return (auth != null && auth.getName() != null) ? auth.getName() : "UNKNOWN_ADMIN";
    }
}
