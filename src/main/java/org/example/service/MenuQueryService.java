package org.example.service;

import org.example.common.BusinessException;
import org.example.dto.response.FoodDto;
import org.example.dto.MenuItemView;
import org.example.entity.Food;
import org.example.repository.CategoryRepository;
import org.example.repository.FoodRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * Query side của thực đơn (chỉ đọc), theo Cache-Aside: hỏi cache trước, thiếu mới đọc MySQL rồi cất lại.
 * Metadata ({@link MenuItemView}) sống lâu, tồn kho sống ngắn; hai phần ghép lại thành FoodDto.
 * Version được đọc TRƯỚC DB; version -1 (Redis lỗi) thì request đó không dùng cache.
 * Không đặt @Transactional ở lớp này để cache hit không phải mượn kết nối DB.
 */
@Service
public class MenuQueryService {

    private final FoodRepository foodRepository;
    private final CategoryRepository categoryRepository;
    private final MenuCachePort cache;
    private final long metaTtlSeconds;
    private final long metaJitterSeconds;
    private final Duration stockTtl;

    public MenuQueryService(FoodRepository foodRepository, CategoryRepository categoryRepository, MenuCachePort cache,
            @Value("${byteme.cache.meta-ttl-seconds:60}") long metaTtlSeconds,
            @Value("${byteme.cache.meta-jitter-seconds:10}") long metaJitterSeconds,
            @Value("${byteme.cache.stock-ttl-seconds:3}") long stockTtlSeconds) {
        this.foodRepository = foodRepository;
        this.categoryRepository = categoryRepository;
        this.cache = cache;
        this.metaTtlSeconds = metaTtlSeconds;
        this.metaJitterSeconds = metaJitterSeconds;
        this.stockTtl = Duration.ofSeconds(stockTtlSeconds);
    }

    public List<FoodDto> getActiveFoods(Long categoryId) {
        long version = cache.currentMetaVersion();
        boolean useCache = version >= 0;
        if (useCache) {
            var cached = cache.getActiveMenuMeta(version, categoryId);
            if (cached.isPresent()) {
                return withStock(cached.get());
            }
        }

        // Danh sách đã cache chỉ thuộc danh mục tồn tại, nên chỉ cần kiểm tra khi miss.
        if (categoryId != null && !categoryRepository.existsById(categoryId)) {
            throw BusinessException.notFound("CATEGORY_NOT_FOUND", "Không tìm thấy danh mục.");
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

    public FoodDto getFoodById(Long id) {
        long version = cache.currentMetaVersion();
        boolean useCache = version >= 0;
        if (useCache) {
            var cached = cache.getMenuMetaDetail(version, id);
            if (cached.isPresent()) {
                var stock = cache.getFoodStock(id);
                if (stock.isPresent()) {
                    return cached.get().toFoodDto(stock.get());
                }
                Food food = findActiveFood(id);
                cache.putFoodStock(id, food.getStockQuantity(), stockTtl);
                return cached.get().toFoodDto(food.getStockQuantity());
            }
        }

        Food food = findActiveFood(id);
        if (useCache) {
            cache.putMenuMetaDetail(version, id, MenuItemView.fromEntity(food), metaTtl());
            cache.putFoodStock(id, food.getStockQuantity(), stockTtl);
        }
        return toDto(food);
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
        Map<Long, Integer> stock = foodRepository.findActiveStock().stream()
                .collect(Collectors.toMap(FoodRepository.StockRow::getId, FoodRepository.StockRow::getStockQuantity));
        cache.putAllStock(stock, stockTtl);
        return stock;
    }

    private Food findActiveFood(Long id) {
        return foodRepository.findById(id)
                .filter(food -> "ACTIVE".equals(food.getStatus()))
                .orElseThrow(() -> BusinessException.notFound("FOOD_NOT_FOUND", "Không tìm thấy món ăn."));
    }

    private Duration metaTtl() {
        return Duration.ofSeconds(metaTtlSeconds + ThreadLocalRandom.current().nextLong(metaJitterSeconds + 1));
    }

    private static FoodDto toDto(Food food) {
        return MenuItemView.fromEntity(food).toFoodDto(food.getStockQuantity());
    }
}
