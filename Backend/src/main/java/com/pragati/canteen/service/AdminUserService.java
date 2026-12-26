package com.pragati.canteen.service;

import com.pragati.canteen.dto.UserDto;
import com.pragati.canteen.entity.User;
import com.pragati.canteen.enums.Role;
import com.pragati.canteen.exception.InvalidOperationException;
import com.pragati.canteen.exception.ResourceNotFoundException;
import com.pragati.canteen.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin-only service for viewing and managing Student and Faculty accounts.
 * Strictly prohibits role escalation and never returns password hashes or secrets.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final UserRepository userRepository;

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

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getName() != null && auth.getName().equalsIgnoreCase(user.getRegistrationId())) {
            throw new InvalidOperationException("Administrators cannot deactivate their own account.");
        }

        user.setActive(active);
        User saved = userRepository.save(user);
        log.info("Admin updated user '{}' (id={}, role={}) active={}",
                saved.getRegistrationId(), saved.getId(), saved.getRole(), saved.isActive());

        return UserDto.fromEntity(saved);
    }
}
