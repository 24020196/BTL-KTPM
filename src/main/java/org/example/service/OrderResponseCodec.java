package org.example.service;

import org.example.dto.OrderDto;

/**
 * Pure Java port for serializing and deserializing OrderDto idempotency snapshots.
 * Implementations reside in org.example.platform.* to keep service layer free of Jackson/Web dependencies.
 */
public interface OrderResponseCodec {
    String serialize(OrderDto order);

    OrderDto deserialize(String json);
}
