package com.pragati.canteen.repository;

import com.pragati.canteen.entity.Order;
import com.pragati.canteen.enums.OrderStatus;
import com.pragati.canteen.enums.PaymentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findByOrderNumber(String orderNumber);

    Optional<Order> findByRazorpayOrderId(String razorpayOrderId);

    Optional<Order> findByRazorpayPaymentId(String razorpayPaymentId);

    Optional<Order> findByIdAndUserId(Long id, Long userId);

    Optional<Order> findByOrderNumberAndUserId(String orderNumber, Long userId);

    Optional<Order> findByIdempotencyKeyAndUserId(String idempotencyKey, Long userId);

    Page<Order> findByUserIdOrderByOrderDateDesc(Long userId, Pageable pageable);

    List<Order> findByUserIdOrderByOrderDateDesc(Long userId);

    @Query("SELECT o FROM Order o WHERE " +
           "(:status IS NULL OR o.orderStatus = :status) AND " +
           "(:search IS NULL OR LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
           " LOWER(o.tokenNumber) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
           " LOWER(o.user.registrationId) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
           " LOWER(o.user.fullName) LIKE LOWER(CONCAT('%', :search, '%')))")
    Page<Order> searchOrdersAdmin(
            @Param("status") OrderStatus status,
            @Param("search") String search,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"user", "items"})
    @Query("SELECT o FROM Order o WHERE " +
           "(:status IS NULL OR o.orderStatus = :status) AND " +
           "(:paymentStatus IS NULL OR o.paymentStatus = :paymentStatus) AND " +
           "(:startDateTime IS NULL OR o.orderDate >= :startDateTime) AND " +
           "(:endDateTime IS NULL OR o.orderDate < :endDateTime) AND " +
           "(:userId IS NULL OR o.user.id = :userId) AND " +
           "(:registrationId IS NULL OR LOWER(o.user.registrationId) = LOWER(:registrationId)) AND " +
           "(:search IS NULL OR LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
           " LOWER(o.tokenNumber) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
           " LOWER(o.user.registrationId) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
           " LOWER(o.user.fullName) LIKE LOWER(CONCAT('%', :search, '%')))")
    Page<Order> filterOrdersAdmin(
            @Param("status") OrderStatus status,
            @Param("paymentStatus") PaymentStatus paymentStatus,
            @Param("startDateTime") LocalDateTime startDateTime,
            @Param("endDateTime") LocalDateTime endDateTime,
            @Param("userId") Long userId,
            @Param("registrationId") String registrationId,
            @Param("search") String search,
            Pageable pageable
    );

    List<Order> findByOrderStatusAndPaymentExpiresAtBeforeAndStockReservedTrue(
            OrderStatus status,
            LocalDateTime time
    );

    long countByOrderDateBetween(LocalDateTime start, LocalDateTime end);

    long countByOrderDateGreaterThanEqualAndOrderDateLessThan(LocalDateTime start, LocalDateTime end);

    long countByOrderStatus(OrderStatus status);

    @Query("SELECT o.orderStatus, COUNT(o) FROM Order o GROUP BY o.orderStatus")
    List<Object[]> countOrdersGroupedByStatus();

    @Query("SELECT o.orderStatus, COUNT(o) FROM Order o WHERE o.orderDate >= :start AND o.orderDate < :end GROUP BY o.orderStatus")
    List<Object[]> countOrdersGroupedByStatusBetween(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );

    @Query("SELECT o.paymentStatus, COUNT(o) FROM Order o WHERE o.orderDate >= :start AND o.orderDate < :end GROUP BY o.paymentStatus")
    List<Object[]> countOrdersGroupedByPaymentStatusBetween(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );

    @Query("SELECT FUNCTION('DATE', o.orderDate), COUNT(o), " +
           "SUM(CASE WHEN o.orderStatus = com.pragati.canteen.enums.OrderStatus.COMPLETED THEN 1 ELSE 0 END), " +
           "SUM(CASE WHEN o.orderStatus = com.pragati.canteen.enums.OrderStatus.CANCELLED THEN 1 ELSE 0 END) " +
           "FROM Order o " +
           "WHERE o.orderDate >= :start AND o.orderDate < :end " +
           "GROUP BY FUNCTION('DATE', o.orderDate) " +
           "ORDER BY FUNCTION('DATE', o.orderDate) ASC")
    List<Object[]> aggregateDailyOrderCountsBetween(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );

    @Query("SELECT AVG(o.totalAmount) FROM Order o " +
           "WHERE o.orderDate >= :start AND o.orderDate < :end " +
           "AND o.paymentStatus = com.pragati.canteen.enums.PaymentStatus.SUCCESS " +
           "AND o.orderStatus NOT IN (com.pragati.canteen.enums.OrderStatus.CANCELLED, com.pragati.canteen.enums.OrderStatus.PAYMENT_FAILED, com.pragati.canteen.enums.OrderStatus.EXPIRED)")
    Double calculateAveragePaidOrderValueBetween(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );
}

