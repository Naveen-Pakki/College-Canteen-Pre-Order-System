package com.pragati.canteen.controller;

import com.pragati.canteen.dto.AdminCreateUserRequest;
import com.pragati.canteen.dto.AdminUpdateUserRequest;
import com.pragati.canteen.dto.ApiResponse;
import com.pragati.canteen.dto.UserDto;
import com.pragati.canteen.dto.UserStatusUpdateRequest;
import com.pragati.canteen.enums.Role;
import com.pragati.canteen.exception.InvalidOperationException;
import com.pragati.canteen.service.AdminUserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Set;

/**
 * REST Controller for Admin user directory management (Students & Faculty).
 * Never exposes password hashes or secrets, and strictly prevents role promotion.
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "createdAt", "fullName", "registrationId", "email", "role", "active"
    );

    private final AdminUserService adminUserService;

    /**
     * Lists and searches Student and Faculty accounts with filtering, pagination, and sorting.
     */
    @GetMapping
    public ResponseEntity<ApiResponse<Page<UserDto>>> listUsers(
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction
    ) {
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidOperationException("Invalid pagination parameters: page must be >= 0 and size between 1 and 100.");
        }
        if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {
            throw new InvalidOperationException("Invalid sortBy field: " + sortBy);
        }

        Sort sort = "asc".equalsIgnoreCase(direction) ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);

        Page<UserDto> users = adminUserService.searchUsers(role, active, search, pageable);
        return ResponseEntity.ok(ApiResponse.success("Users fetched successfully.", users));
    }

    /**
     * Retrieves safe details of an individual user account.
     */
    @GetMapping("/{userId}")
    public ResponseEntity<ApiResponse<UserDto>> getUserById(@PathVariable Long userId) {
        UserDto user = adminUserService.getUserById(userId);
        return ResponseEntity.ok(ApiResponse.success("User details fetched successfully.", user));
    }

    /**
     * Creates a new Student or Faculty user account.
     * ADMIN role creation is strictly rejected by AdminUserService.
     */
    @PostMapping
    public ResponseEntity<ApiResponse<UserDto>> createUser(@Valid @RequestBody AdminCreateUserRequest request) {
        UserDto created = adminUserService.createUser(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("User account created successfully.", created));
    }

    /**
     * Updates a Student or Faculty user account's editable information.
     */
    @PutMapping("/{userId}")
    public ResponseEntity<ApiResponse<UserDto>> updateUser(
            @PathVariable Long userId,
            @Valid @RequestBody AdminUpdateUserRequest request
    ) {
        UserDto updated = adminUserService.updateUser(userId, request);
        return ResponseEntity.ok(ApiResponse.success("User account updated successfully.", updated));
    }

    /**
     * Activates or deactivates a Student or Faculty account.
     */
    @PatchMapping("/{userId}/status")
    public ResponseEntity<ApiResponse<UserDto>> updateUserStatus(
            @PathVariable Long userId,
            @Valid @RequestBody UserStatusUpdateRequest request
    ) {
        UserDto updated = adminUserService.updateUserStatus(userId, request.getActive());
        String msg = updated.isActive() ? "User account activated." : "User account deactivated.";
        return ResponseEntity.ok(ApiResponse.success(msg, updated));
    }
}
