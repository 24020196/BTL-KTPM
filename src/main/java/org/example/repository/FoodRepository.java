package org.example.repository;

import jakarta.persistence.LockModeType;
import org.example.entity.Food;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface FoodRepository extends JpaRepository<Food, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from Food f where f.id = :id")
    Optional<Food> findByIdForUpdate(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from Food f where f.id in :ids order by f.id asc")
    List<Food> findAllByIdInForUpdateOrderByIdAsc(Collection<Long> ids);

    @Query("select f from Food f where f.status = 'ACTIVE' order by f.id")
    List<Food> findAllActive();

    @Query("select f from Food f where f.status = 'ACTIVE' and f.categoryId = :categoryId order by f.id")
    List<Food> findActiveByCategory(Long categoryId);

    @Query("""
            select f from Food f
            where f.status = 'ACTIVE' and (:categoryId is null or f.categoryId = :categoryId)
              and (lower(f.name) like lower(concat('%', :keyword, '%')) escape '!'
                   or lower(f.description) like lower(concat('%', :keyword, '%')) escape '!')
            order by f.id""")
    List<Food> searchActive(String keyword, Long categoryId);

    /** Tồn kho của toàn bộ món đang bán, dùng nạp byteme:menu:stock:all. */
    @Query("select f.id as id, f.stockQuantity as stockQuantity from Food f where f.status = 'ACTIVE'")
    List<StockRow> findActiveStock();

    interface StockRow {
        Long getId();
        Integer getStockQuantity();
    }

    boolean existsByName(String name);
    boolean existsByNameAndIdNot(String name, Long id);
}
