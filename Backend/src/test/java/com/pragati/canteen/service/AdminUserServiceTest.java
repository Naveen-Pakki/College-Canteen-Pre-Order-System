package com.pragati.canteen.service;

import com.pragati.canteen.dto.UserDto;
import com.pragati.canteen.entity.User;
import com.pragati.canteen.enums.Role;
import com.pragati.canteen.exception.InvalidOperationException;
import com.pragati.canteen.exception.ResourceNotFoundException;
import com.pragati.canteen.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.Proxy;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Module 7 - AdminUserService Unit Tests")
class AdminUserServiceTest {

    private AdminUserService adminUserService;
    private final Map<Long, User> userDb = new LinkedHashMap<>();

    @BeforeEach
    void setUp() {
        userDb.clear();
        userDb.put(1L, User.builder().id(1L).fullName("Sai Vardhan").registrationId("23A91A0501")
                .email("sai@pragati.edu.in").password("$2a$10$secretHash").role(Role.STUDENT).active(true).build());
        userDb.put(2L, User.builder().id(2L).fullName("Dr. S. Prasad").registrationId("FAC1024")
                .email("prasad@pragati.edu.in").password("$2a$10$secretHash").role(Role.FACULTY).active(true).build());
        userDb.put(3L, User.builder().id(3L).fullName("Ananya Rao").registrationId("23A91A0502")
                .email("ananya@pragati.edu.in").password("$2a$10$secretHash").role(Role.STUDENT).active(false).build());
        userDb.put(99L, User.builder().id(99L).fullName("Ramesh Babu").registrationId("ADMIN001")
                .email("admin@pragati.edu.in").password("$2a$10$secretHash").role(Role.ADMIN).active(true).build());

        adminUserService = new AdminUserService(createUserRepositoryProxy());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("ADMIN001", "N/A", List.of())
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Searches Students & Faculty by role, active status, and query keyword")
    void testSearchUsers_FiltersAndExcludesAdminByDefault() {
        Page<UserDto> allCustomers = adminUserService.searchUsers(null, null, null, PageRequest.of(0, 10));
        assertThat(allCustomers.getTotalElements()).isEqualTo(3L);

        Page<UserDto> activeFaculty = adminUserService.searchUsers(Role.FACULTY, true, "prasad", PageRequest.of(0, 10));
        assertThat(activeFaculty.getContent()).hasSize(1);
        assertThat(activeFaculty.getContent().get(0).getRegistrationId()).isEqualTo("FAC1024");

        Page<UserDto> inactiveStudents = adminUserService.searchUsers(Role.STUDENT, false, null, PageRequest.of(0, 10));
        assertThat(inactiveStudents.getContent()).hasSize(1);
        assertThat(inactiveStudents.getContent().get(0).getRegistrationId()).isEqualTo("23A91A0502");
    }

    @Test
    @DisplayName("Activates and deactivates Student/Faculty accounts safely")
    void testUpdateUserStatus_Success() {
        UserDto deactivated = adminUserService.updateUserStatus(1L, false);
        assertThat(deactivated.isActive()).isFalse();

        UserDto reactivated = adminUserService.updateUserStatus(1L, true);
        assertThat(reactivated.isActive()).isTrue();
    }

    @Test
    @DisplayName("Prevents modifying active status of ADMIN accounts")
    void testUpdateUserStatus_AdminAccountBlocked() {
        assertThatThrownBy(() -> adminUserService.updateUserStatus(99L, false))
                .isInstanceOf(InvalidOperationException.class)
                .hasMessageContaining("ADMIN");
    }

    @Test
    @DisplayName("Throws ResourceNotFoundException when user ID does not exist")
    void testGetUserById_NotFound() {
        assertThatThrownBy(() -> adminUserService.getUserById(777L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @SuppressWarnings("unchecked")
    private UserRepository createUserRepositoryProxy() {
        return (UserRepository) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[]{UserRepository.class},
                (p, m, a) -> {
                    String name = m.getName();
                    if ("findById".equals(name)) {
                        return Optional.ofNullable(userDb.get(a[0]));
                    }
                    if ("save".equals(name)) {
                        User u = (User) a[0];
                        userDb.put(u.getId(), u);
                        return u;
                    }
                    if ("searchUsersAdmin".equals(name)) {
                        Role role = (Role) a[0];
                        Boolean active = (Boolean) a[1];
                        String search = (String) a[2];
                        Pageable pageable = (Pageable) a[3];

                        List<User> matched = userDb.values().stream()
                                .filter(u -> role != null ? u.getRole() == role : (u.getRole() == Role.STUDENT || u.getRole() == Role.FACULTY))
                                .filter(u -> active == null || u.isActive() == active)
                                .filter(u -> search == null ||
                                        u.getFullName().toLowerCase().contains(search.toLowerCase()) ||
                                        u.getEmail().toLowerCase().contains(search.toLowerCase()) ||
                                        u.getRegistrationId().toLowerCase().contains(search.toLowerCase()))
                                .toList();
                        return new PageImpl<>(matched, pageable, matched.size());
                    }
                    return null;
                }
        );
    }
}
