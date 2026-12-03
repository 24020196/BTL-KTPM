package org.example.platform.cache;

import org.example.service.MenuCachePort;
import org.example.shared.api.MenuChangedEvent;
import org.example.shared.api.StockChangedEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Làm mới cache thực đơn chỉ SAU KHI transaction ghi đã commit; rollback thì không làm gì.
 * Lỗi Redis đã được adapter nuốt và cảnh báo, nên không làm hỏng đơn hàng đã commit.
 */
@Component
public class MenuCacheInvalidationListener {

    private final MenuCachePort cache;

    public MenuCacheInvalidationListener(MenuCachePort cache) {
        this.cache = cache;
    }

    /** Tăng version: mọi key metadata cũ (danh sách, danh mục, chi tiết) không còn ai đọc. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMenuChanged(MenuChangedEvent event) {
        cache.incrementMetaVersion();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onStockChanged(StockChangedEvent event) {
        cache.evictStock(event.foodIds());
    }
}
