package org.example.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.dto.response.FoodDto;
import org.example.dto.request.FoodRequest;
import org.example.platform.resilience.TransientRetryExecutor;
import org.example.service.FoodService;
import org.example.service.MenuQueryService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.function.Supplier;

@RestController
@RequestMapping("/api/foods")
@RequiredArgsConstructor
public class FoodController {

    private final FoodService foodService;
    private final MenuQueryService menuQueryService;
    private final ObjectProvider<TransientRetryExecutor> retryExecutorProvider;

    @GetMapping
    public ResponseEntity<List<FoodDto>> getFoods(@RequestParam(required = false) Long categoryId) {
        return ResponseEntity.ok(menuQueryService.getActiveFoods(categoryId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<FoodDto> getFoodById(@PathVariable Long id) {
        return ResponseEntity.ok(menuQueryService.getFoodById(id));
    }

    @GetMapping("/search")
    public ResponseEntity<List<FoodDto>> searchFoods(
            @RequestParam String q,
            @RequestParam(required = false) Long categoryId) {
        return ResponseEntity.ok(foodService.searchFoods(q, categoryId));
    }

    @PostMapping
    public ResponseEntity<FoodDto> createFood(@Valid @RequestBody FoodRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(foodService.createFood(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<FoodDto> updateFood(@PathVariable Long id, @Valid @RequestBody FoodRequest request) {
        return ResponseEntity.ok(withRetry("food.update", () -> foodService.updateFood(id, request)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteFood(@PathVariable Long id) {
        withRetry("food.delete", () -> {
            foodService.deleteFood(id);
            return null;
        });
        return ResponseEntity.noContent().build();
    }

    private <T> T withRetry(String operation, Supplier<T> action) {
        TransientRetryExecutor executor = retryExecutorProvider.getIfAvailable();
        return executor != null ? executor.execute(operation, action) : action.get();
    }
}
