package org.example;

import static org.mockito.Mockito.*;

import java.util.List;
import org.example.platform.cache.MenuCacheInvalidationListener;
import org.example.service.MenuCachePort;
import org.example.shared.api.MenuChangedEvent;
import org.example.shared.api.StockChangedEvent;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

/** Kiểm tra thời điểm evict bằng transaction manager rỗng, không cần DB. */
class MenuCacheInvalidationTest {

    @Configuration
    @EnableTransactionManagement
    static class TransactionEvents {
    }

    private static class NoDatabaseTransactionManager extends AbstractPlatformTransactionManager {
        @Override protected Object doGetTransaction() { return new Object(); }
        @Override protected void doBegin(Object transaction, TransactionDefinition definition) { }
        @Override protected void doCommit(DefaultTransactionStatus status) { }
        @Override protected void doRollback(DefaultTransactionStatus status) { }
    }

    private final MenuCachePort cache = mock(MenuCachePort.class);

    private AnnotationConfigApplicationContext context() {
        var context = new AnnotationConfigApplicationContext();
        context.registerBean(MenuCachePort.class, () -> cache);
        context.register(TransactionEvents.class, MenuCacheInvalidationListener.class);
        context.refresh();
        return context;
    }

    @Test void cacheIsInvalidatedOnlyAfterCommit() {
        try (var context = context()) {
            new TransactionTemplate(new NoDatabaseTransactionManager()).executeWithoutResult(status -> {
                context.publishEvent(new MenuChangedEvent(1L));
                context.publishEvent(new StockChangedEvent(List.of(1L, 2L)));
                verifyNoInteractions(cache);
            });
            verify(cache).incrementMetaVersion();
            verify(cache).evictStock(List.of(1L, 2L));
        }
    }

    @Test void rolledBackTransactionLeavesTheCacheUntouched() {
        try (var context = context()) {
            new TransactionTemplate(new NoDatabaseTransactionManager()).executeWithoutResult(status -> {
                context.publishEvent(new MenuChangedEvent(1L));
                context.publishEvent(new StockChangedEvent(List.of(1L)));
                status.setRollbackOnly();
            });
            verifyNoInteractions(cache);
        }
    }
}
