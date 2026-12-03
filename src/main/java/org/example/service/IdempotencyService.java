package org.example.service;

import org.example.common.BusinessException;
import org.example.dto.CreateOrderRequest;
import org.example.dto.OrderDto;
import org.example.entity.IdempotencyKey;
import org.example.entity.IdempotencyStatus;
import org.example.repository.IdempotencyKeyRepository;
import org.example.shared.api.ErrorCodes;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;

/**
 * Coordinates idempotent checkout claims, request hash verification, and response replay.
 */
@Service
public class IdempotencyService {
    public static final String OPERATION_CHECKOUT = "CHECKOUT";
    public static final int MAX_KEY_LENGTH = 128;

    private final IdempotencyKeyRepository repository;
    private final OrderResponseCodec codec;
    private final Clock clock;
    private final boolean required;
    private final long ttlHours;

    public IdempotencyService(
            IdempotencyKeyRepository repository,
            OrderResponseCodec codec,
            Clock clock,
            @Value("${byteme.idempotency.required:false}") boolean required,
            @Value("${byteme.idempotency.ttl-hours:24}") long ttlHours) {
        this.repository = repository;
        this.codec = codec;
        this.clock = clock;
        this.required = required;
        this.ttlHours = Math.max(1L, ttlHours);
    }

    public sealed interface ClaimResult permits ClaimResult.Claimed, ClaimResult.CompletedExisting {
        record Claimed(IdempotencyKey record) implements ClaimResult {}
        record CompletedExisting(String storedRequestHash, OrderDto order) implements ClaimResult {}
    }

    public String normalizeKey(String rawKey) {
        if (rawKey == null) {
            if (required) {
                throw BusinessException.invalid("VALIDATION_ERROR", "Header Idempotency-Key là bắt buộc.");
            }
            return null;
        }
        String trimmed = rawKey.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_KEY_LENGTH) {
            throw BusinessException.invalid("VALIDATION_ERROR", "Idempotency-Key phải có từ 1 đến 128 ký tự.");
        }
        return trimmed;
    }

    public String computeCheckoutHash(CreateOrderRequest request, long cartRevision) {
        StringBuilder canonical = new StringBuilder();
        appendField(canonical, request.orderType().name());
        appendField(canonical, request.tableNumber());
        appendField(canonical, request.recipientName());
        appendField(canonical, request.shippingPhone());
        appendField(canonical, request.shippingAddress());
        appendField(canonical, request.paymentMethod().name());
        appendField(canonical, request.note());
        canonical.append(cartRevision);

        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    public ClaimResult claimCheckout(long userId, String key, String placeholderHash) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        Instant expiresAt = now.plus(Duration.ofHours(ttlHours));

        int inserted = repository.insertIgnore(userId, OPERATION_CHECKOUT, key, placeholderHash, expiresAt, now);
        IdempotencyKey record = repository.findForUpdate(userId, OPERATION_CHECKOUT, key)
                .orElseThrow(() -> new IllegalStateException("Không thể khóa bản ghi idempotency."));

        if (inserted == 1) {
            return new ClaimResult.Claimed(record);
        }
        if (record.getStatus() == IdempotencyStatus.COMPLETED) {
            if (record.getExpiresAt().isBefore(now)) {
                record.setStatus(IdempotencyStatus.PROCESSING);
                record.setRequestHash(placeholderHash);
                record.setOrderId(null);
                record.setResponseStatus(null);
                record.setResponseBody(null);
                record.setExpiresAt(expiresAt);
                record.setUpdatedAt(now);
                repository.saveChanges(record);
                return new ClaimResult.Claimed(record);
            }
            return new ClaimResult.CompletedExisting(record.getRequestHash(), codec.deserialize(record.getResponseBody()));
        }
        throw BusinessException.conflict(ErrorCodes.CONCURRENT_UPDATE,
                "Yêu cầu đặt hàng với Idempotency-Key này đang được xử lý.");
    }

    public void completeCheckout(IdempotencyKey record, String requestHash, OrderDto order) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        record.setRequestHash(requestHash);
        record.setStatus(IdempotencyStatus.COMPLETED);
        record.setOrderId(order.id());
        record.setResponseStatus(201);
        record.setResponseBody(codec.serialize(order));
        record.setUpdatedAt(now);
        repository.saveChanges(record);
    }

    private static void appendField(StringBuilder builder, String value) {
        if (value == null) {
            builder.append("-|");
        } else {
            builder.append(value.length()).append(':').append(value).append('|');
        }
    }
}
