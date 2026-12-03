package org.example.platform.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.dto.OrderDto;
import org.example.service.OrderResponseCodec;
import org.springframework.stereotype.Component;

/**
 * Jackson adapter implementing OrderResponseCodec for idempotent checkout response replay.
 */
@Component
public class JacksonOrderResponseCodec implements OrderResponseCodec {
    private final ObjectMapper objectMapper;

    public JacksonOrderResponseCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String serialize(OrderDto order) {
        try {
            return objectMapper.writeValueAsString(order);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Không thể tuần tự hóa phản hồi đơn hàng.", ex);
        }
    }

    @Override
    public OrderDto deserialize(String json) {
        try {
            return objectMapper.readValue(json, OrderDto.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Không thể giải tuần tự hóa phản hồi idempotency.", ex);
        }
    }
}
