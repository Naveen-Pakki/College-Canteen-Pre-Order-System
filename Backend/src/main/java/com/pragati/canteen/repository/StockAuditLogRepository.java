package com.pragati.canteen.repository;

import com.pragati.canteen.entity.StockAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repository for admin inventory adjustment audit records.
 */
@Repository
public interface StockAuditLogRepository extends JpaRepository<StockAuditLog, Long> {

    List<StockAuditLog> findTop20ByOrderByAdjustedAtDescIdDesc();

    List<StockAuditLog> findByFoodItemIdOrderByAdjustedAtDescIdDesc(Long foodItemId);
}
