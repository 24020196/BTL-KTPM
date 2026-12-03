package org.example.repository;

import jakarta.persistence.LockModeType;
import org.example.entity.IdempotencyKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;

public interface IdempotencyKeyRepository extends JpaRepository<IdempotencyKey, Long> {

    @Modifying(flushAutomatically = true)
    @Query(value = """
            INSERT IGNORE INTO idempotency_keys
                (user_id, operation, idempotency_key, request_hash, status, expires_at, created_at, updated_at)
            VALUES (:userId, :operation, :idempotencyKey, :requestHash, 'PROCESSING', :expiresAt, :now, :now)
            """, nativeQuery = true)
    int insertIgnore(long userId, String operation, String idempotencyKey, String requestHash, Instant expiresAt, Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select k from IdempotencyKey k
            where k.userId = :userId and k.operation = :operation and k.idempotencyKey = :idempotencyKey
            """)
    Optional<IdempotencyKey> findForUpdate(long userId, String operation, String idempotencyKey);

    default void saveChanges(IdempotencyKey key) {
        saveAndFlush(key);
    }
}
