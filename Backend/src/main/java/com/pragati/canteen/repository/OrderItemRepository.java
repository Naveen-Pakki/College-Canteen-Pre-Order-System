package com.pragati.canteen.repository;

import com.pragati.canteen.entity.OrderItem;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    List<OrderItem> findByOrderId(Long orderId);

    @Query("SELECT oi.foodNameSnapshot, MAX(oi.categoryNameSnapshot), SUM(oi.quantity), SUM(oi.itemSubtotal), COUNT(DISTINCT oi.order.id) " +
           "FROM OrderItem oi " +
           "WHERE oi.order.orderDate >= :start AND oi.order.orderDate < :end " +
           "AND oi.order.paymentStatus = com.pragati.canteen.enums.PaymentStatus.SUCCESS " +
           "AND oi.order.orderStatus NOT IN (com.pragati.canteen.enums.OrderStatus.PENDING_PAYMENT, com.pragati.canteen.enums.OrderStatus.PAYMENT_FAILED, com.pragati.canteen.enums.OrderStatus.EXPIRED, com.pragati.canteen.enums.OrderStatus.CANCELLED) " +
           "GROUP BY oi.foodNameSnapshot " +
           "ORDER BY SUM(oi.quantity) DESC, SUM(oi.itemSubtotal) DESC")
    List<Object[]> aggregatePopularFoodsByQuantity(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            Pageable pageable
    );

    @Query("SELECT oi.foodNameSnapshot, MAX(oi.categoryNameSnapshot), SUM(oi.quantity), SUM(oi.itemSubtotal), COUNT(DISTINCT oi.order.id) " +
           "FROM OrderItem oi " +
           "WHERE oi.order.orderDate >= :start AND oi.order.orderDate < :end " +
           "AND oi.order.paymentStatus = com.pragati.canteen.enums.PaymentStatus.SUCCESS " +
           "AND oi.order.orderStatus NOT IN (com.pragati.canteen.enums.OrderStatus.PENDING_PAYMENT, com.pragati.canteen.enums.OrderStatus.PAYMENT_FAILED, com.pragati.canteen.enums.OrderStatus.EXPIRED, com.pragati.canteen.enums.OrderStatus.CANCELLED) " +
           "GROUP BY oi.foodNameSnapshot " +
           "ORDER BY SUM(oi.itemSubtotal) DESC, SUM(oi.quantity) DESC")
    List<Object[]> aggregatePopularFoodsByRevenue(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            Pageable pageable
    );

    @Query("SELECT oi.categoryNameSnapshot, SUM(oi.quantity), SUM(oi.itemSubtotal), COUNT(DISTINCT oi.order.id) " +
           "FROM OrderItem oi " +
           "WHERE oi.order.orderDate >= :start AND oi.order.orderDate < :end " +
           "AND oi.order.paymentStatus = com.pragati.canteen.enums.PaymentStatus.SUCCESS " +
           "AND oi.order.orderStatus NOT IN (com.pragati.canteen.enums.OrderStatus.PENDING_PAYMENT, com.pragati.canteen.enums.OrderStatus.PAYMENT_FAILED, com.pragati.canteen.enums.OrderStatus.EXPIRED, com.pragati.canteen.enums.OrderStatus.CANCELLED) " +
           "GROUP BY oi.categoryNameSnapshot " +
           "ORDER BY SUM(oi.itemSubtotal) DESC")
    List<Object[]> aggregateCategoryPerformance(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );
}

