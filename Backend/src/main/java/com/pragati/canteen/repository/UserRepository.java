package com.pragati.canteen.repository;

import com.pragati.canteen.entity.User;
import com.pragati.canteen.enums.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA Repository for User persistence.
 */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByRegistrationId(String registrationId);

    Optional<User> findByRegistrationIdIgnoreCase(String registrationId);

    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByRegistrationIdIgnoreCaseOrEmailIgnoreCase(String registrationId, String email);

    boolean existsByRegistrationIdIgnoreCase(String registrationId);

    boolean existsByEmailIgnoreCase(String email);

    List<User> findByRole(Role role);

    long countByRole(Role role);

    long countByRoleAndActiveTrue(Role role);

    @Query("SELECT u FROM User u WHERE " +
           "((:role IS NOT NULL AND u.role = :role) OR (:role IS NULL AND u.role IN (com.pragati.canteen.enums.Role.STUDENT, com.pragati.canteen.enums.Role.FACULTY))) AND " +
           "(:active IS NULL OR u.active = :active) AND " +
           "(:search IS NULL OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
           " LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
           " LOWER(u.registrationId) LIKE LOWER(CONCAT('%', :search, '%')))")
    Page<User> searchUsersAdmin(
            @Param("role") Role role,
            @Param("active") Boolean active,
            @Param("search") String search,
            Pageable pageable
    );
}

