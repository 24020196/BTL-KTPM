package org.example.service;

import org.example.common.BusinessException;
import org.example.dto.FoodDto;
import org.example.dto.MenuItemView;
import org.example.entity.Food;
import org.example.repository.CategoryRepository;
import org.example.repository.FoodRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Query side của thực đơn (chỉ đọc), theo Cache-Aside: hỏi cache trước, thiếu mới đọc MySQL rồi cất lại.
 * Metadata ({@link MenuItemView}) sống lâu, tồn kho sống ngắn; hai phần ghép lại thành FoodDto.
 * Version được đọc TRƯỚC DB; version -1 (Redis lỗi) thì request đó không dùng cache.
 * Không đặt @Transactional ở lớp này để cache hit không phải mượn kết nối DB.
 * Bọc tải DB bằng Single-Flight in-JVM chống stampede và negative-cache sentinel TTL ngắn chống penetration.
 */
@Service
public class MenuQueryService {

    private final FoodRepository foodRepository;
    private final CategoryRepository categoryRepository;
    private final MenuCachePort cache;
    private final long metaTtlSeconds;
    private final long metaJitterSeconds;
    private final Duration stockTtl;
    private final Duration notFoundTtl;
    private final ConcurrentHashMap<String, CompletableFuture<?>> inFlight = new ConcurrentHashMap<>();

    public MenuQueryService(FoodRepository foodRepository, CategoryRepository categoryRepository, MenuCachePort cache,
            long metaTtlSeconds, long metaJitterSeconds, long stockTtlSeconds) {
        this(foodRepository, categoryRepository, cache, metaTtlSeconds, metaJitterSeconds, stockTtlSeconds, 15L);
    }

    @Autowired
    public MenuQueryService(FoodRepository foodRepository, CategoryRepository categoryRepository, MenuCachePort cache,
            @Value("${byteme.cache.meta-ttl-seconds:60}") long metaTtlSeconds,
            @Value("${byteme.cache.meta-jitter-seconds:10}") long metaJitterSeconds,
            @Value("${byteme.cache.stock-ttl-seconds:3}") long stockTtlSeconds,
            @Value("${byteme.cache.not-found-ttl-seconds:15}") long notFoundTtlSeconds) {
        this.foodRepository = foodRepository;
        this.categoryRepository = categoryRepository;
        this.cache = cache;
        this.metaTtlSeconds = metaTtlSeconds;
        this.metaJitterSeconds = metaJitterSeconds;
        this.stockTtl = Duration.ofSeconds(stockTtlSeconds);
        this.notFoundTtl = notFoundTtlSeconds > 0 ? Duration.ofSeconds(notFoundTtlSeconds) : Duration.ZERO;
    }

    public List<FoodDto> getActiveFoods(Long categoryId) {
        long version = cache.currentMetaVersion();
        boolean useCache = version >= 0;
        if (useCache) {
            var lookup = cache.lookupActiveMenuMeta(version, categoryId);
            if (lookup.isHit()) {
                return withStock(lookup.value());
            }
            if (lookup.isNotFound()) {
                throw categoryNotFound();
            }
        }

        return singleFlight(
                metaListFlightKey(useCache, version, categoryId),
                () -> loadActiveFoods(useCache, version, categoryId));
    }

    public FoodDto getFoodById(Long id) {
        long version = cache.currentMetaVersion();
        boolean useCache = version >= 0;
        if (useCache) {
            var lookup = cache.lookupMenuMetaDetail(version, id);
            if (lookup.isNotFound()) {
                throw foodNotFound();
            }
            if (lookup.isHit()) {
                MenuItemView meta = lookup.value();
                var stock = cache.getFoodStock(id);
                if (stock.isPresent()) {
                    return meta.toFoodDto(stock.get());
                }
                int qty = singleFlight("stock:" + id, () -> loadFoodStock(id));
                return meta.toFoodDto(qty);
            }
        }

        return singleFlight(
                metaDetailFlightKey(useCache, version, id),
                () -> loadFoodDetail(useCache, version, id));
    }

    public int inFlightCount() {
        return inFlight.size();
    }

    private List<FoodDto> loadActiveFoods(boolean useCache, long version, Long categoryId) {
        // Danh sách đã cache chỉ thuộc danh mục tồn tại, nên chỉ cần kiểm tra khi miss.
        if (categoryId != null && !categoryRepository.existsById(categoryId)) {
            if (useCache && !notFoundTtl.isZero()) {
                cache.putActiveMenuMetaNotFound(version, categoryId, notFoundTtl);
            }
            throw categoryNotFound();
        }
        List<Food> foods = categoryId == null
                ? foodRepository.findAllActive()
                : foodRepository.findActiveByCategory(categoryId);
        if (useCache) {
            cache.putActiveMenuMeta(version, categoryId,
                    foods.stream().map(MenuItemView::fromEntity).toList(), metaTtl());
            // stock:all phải chứa mọi món đang bán, nên chỉ danh sách không lọc mới được ghi.
            if (categoryId == null) {
                cache.putAllStock(foods.stream()
                        .collect(Collectors.toMap(Food::getId, Food::getStockQuantity)), stockTtl);
            }
        }
        return foods.stream().map(MenuQueryService::toDto).toList();
    }

    private FoodDto loadFoodDetail(boolean useCache, long version, Long id) {
        var found = foodRepository.findById(id)
                .filter(food -> "ACTIVE".equals(food.getStatus()));
        if (found.isEmpty()) {
            if (useCache && !notFoundTtl.isZero()) {
                cache.putMenuMetaDetailNotFound(version, id, notFoundTtl);
            }
            throw foodNotFound();
        }
        Food food = found.get();
        if (useCache) {
            cache.putMenuMetaDetail(version, id, MenuItemView.fromEntity(food), metaTtl());
            cache.putFoodStock(id, food.getStockQuantity(), stockTtl);
        }
        return toDto(food);
    }

    private int loadFoodStock(Long id) {
        Food food = findActiveFood(id);
        cache.putFoodStock(id, food.getStockQuantity(), stockTtl);
        return food.getStockQuantity();
    }

    private List<FoodDto> withStock(List<MenuItemView> items) {
        Map<Long, Integer> stock = cache.getAllStock()
                .filter(map -> items.stream().allMatch(item -> map.containsKey(item.id())))
                .orElseGet(this::loadStock);
        // Món vẫn thiếu sau khi đọc DB là món đã ngừng bán: metadata cache đang cũ.
        return items.stream()
                .filter(item -> stock.containsKey(item.id()))
                .map(item -> item.toFoodDto(stock.get(item.id())))
                .toList();
    }

    private Map<Long, Integer> loadStock() {
        return singleFlight("stock:all", () -> {
            Map<Long, Integer> stock = foodRepository.findActiveStock().stream()
                    .collect(Collectors.toMap(FoodRepository.StockRow::getId, FoodRepository.StockRow::getStockQuantity));
            cache.putAllStock(stock, stockTtl);
            return stock;
        });
    }

    @SuppressWarnings("unchecked")
    private <T> T singleFlight(String key, Supplier<T> loader) {
        CompletableFuture<T> created = new CompletableFuture<>();
        CompletableFuture<T> existing = (CompletableFuture<T>) inFlight.putIfAbsent(key, created);
        if (existing != null) {
            return awaitFlight(existing);
        }
        try {
            T result = loader.get();
            created.complete(result);
            return result;
        } catch (Throwable ex) {
            created.completeExceptionally(ex);
            throw ex;
        } finally {
            inFlight.remove(key, created);
        }
    }

    private static <T> T awaitFlight(CompletableFuture<T> future) {
        try {
            return future.join();
        } catch (CompletionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw ex;
        }
    }

    private static String metaListFlightKey(boolean useCache, long version, Long categoryId) {
        return "meta:list:" + (useCache ? "v" + version : "bypass") + ":" + categoryId;
    }

    private static String metaDetailFlightKey(boolean useCache, long version, Long id) {
        return "meta:detail:" + (useCache ? "v" + version : "bypass") + ":" + id;
    }

    private static BusinessException categoryNotFound() {
        return BusinessException.notFound("CATEGORY_NOT_FOUND", "Không tìm thấy danh mục.");
    }

    private static BusinessException foodNotFound() {
        return BusinessException.notFound("FOOD_NOT_FOUND", "Không tìm thấy món ăn.");
    }

    private Food findActiveFood(Long id) {
        return foodRepository.findById(id)
                .filter(food -> "ACTIVE".equals(food.getStatus()))
                .orElseThrow(MenuQueryService::foodNotFound);
    }

    private Duration metaTtl() {
        return Duration.ofSeconds(metaTtlSeconds + ThreadLocalRandom.current().nextLong(metaJitterSeconds + 1));
    }

    private static FoodDto toDto(Food food) {
        return MenuItemView.fromEntity(food).toFoodDto(food.getStockQuantity());
    }
}
