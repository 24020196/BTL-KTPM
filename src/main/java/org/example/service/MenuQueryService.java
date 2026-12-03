package org.example.service;

import lombok.RequiredArgsConstructor;
import org.example.common.BusinessException;
import org.example.dto.FoodDto;
import org.example.dto.MenuItemView;
import org.example.entity.Food;
import org.example.repository.CategoryRepository;
import org.example.repository.FoodRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Query side của thực đơn (chỉ đọc). Metadata ({@link MenuItemView}) và tồn kho được ghép lại thành FoodDto.
 * Không đặt @Transactional ở lớp này để khi thêm cache, cache hit không phải mượn kết nối DB.
 */
@Service
@RequiredArgsConstructor
public class MenuQueryService {

    private final FoodRepository foodRepository;
    private final CategoryRepository categoryRepository;

    public List<FoodDto> getActiveFoods(Long categoryId) {
        if (categoryId != null && !categoryRepository.existsById(categoryId)) {
            throw BusinessException.notFound("CATEGORY_NOT_FOUND", "Không tìm thấy danh mục.");
        }
        return foodRepository.findActive(categoryId).stream().map(MenuQueryService::toDto).toList();
    }

    public FoodDto getFoodById(Long id) {
        return foodRepository.findById(id)
                .filter(food -> "ACTIVE".equals(food.getStatus()))
                .map(MenuQueryService::toDto)
                .orElseThrow(() -> BusinessException.notFound("FOOD_NOT_FOUND", "Không tìm thấy món ăn."));
    }

    private static FoodDto toDto(Food food) {
        return MenuItemView.fromEntity(food).toFoodDto(food.getStockQuantity());
    }
}
