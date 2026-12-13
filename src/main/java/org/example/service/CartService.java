package org.example.service;

import lombok.RequiredArgsConstructor;
import org.example.dto.request.AddToCartRequest;
import org.example.dto.response.CartDto;
import org.example.dto.response.CartItemDto;
import org.example.dto.request.UpdateCartItemRequest;
import org.example.entity.Cart;
import org.example.entity.CartItem;
import org.example.repository.CartRepository;
import org.example.repository.UserRepository;
import org.example.common.BusinessException;
import org.example.dto.response.FoodDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class CartService {

    private final CartRepository cartRepository;
    private final UserRepository userRepository;
    private final FoodService foodService;

    @Transactional(readOnly = true)
    public CartDto getCart(long userId) {
        return cartRepository.findByUserId(userId)
                .map(this::toCartDto)
                .orElseGet(() -> new CartDto(null, userId, List.of()));
    }

    @Transactional
    public CartDto addToCart(long userId, AddToCartRequest request) {
        // Khóa User trước để đảm bảo tại một thời điểm mỗi user chỉ có 1 request
        // addToCart được xử lý, tạm chặn các request addToCart khác.
        userRepository.findByIdForUpdate(userId);
        Cart cart = cartRepository.findByUserIdForUpdate(userId)
                .orElseGet(() -> cartRepository.save(Cart.builder().userId(userId).build()));
        FoodDto food = foodService.getAvailableFood(request.foodId());

        Optional<CartItem> existingItem = cart.getItems().stream()
                .filter(item -> item.getFoodId().equals(food.id()))
                .findFirst();

        if (existingItem.isPresent()) {
            CartItem item = existingItem.get();
            try {
                item.setQuantity(Math.addExact(item.getQuantity(), request.quantity()));
            } catch (ArithmeticException error) {
                throw BusinessException.invalid("VALIDATION_ERROR", "Số lượng quá lớn.");
            }
        } else {
            CartItem newItem = CartItem.builder()
                    .cart(cart)
                    .foodId(food.id())
                    .quantity(request.quantity())
                    .build();
            cart.getItems().add(newItem);
        }

        cartRepository.saveChanges(cart);
        return toCartDto(cart);
    }

    @Transactional
    public CartDto updateCartItem(long userId, Long cartItemId, UpdateCartItemRequest request) {
        Cart cart = cartRepository.findByUserIdForUpdate(userId).orElseThrow(CartService::cartItemNotFound);

        CartItem cartItem = cart.getItems().stream()
                .filter(item -> item.getId().equals(cartItemId))
                .findFirst()
                .orElseThrow(CartService::cartItemNotFound);

        cartItem.setQuantity(request.quantity());
        cartRepository.saveChanges(cart);
        return toCartDto(cart);
    }

    @Transactional
    public CartDto removeCartItem(long userId, Long cartItemId) {
        Cart cart = cartRepository.findByUserIdForUpdate(userId).orElseThrow(CartService::cartItemNotFound);

        boolean removed = cart.getItems().removeIf(item -> item.getId().equals(cartItemId));
        if (!removed) {
            throw cartItemNotFound();
        }

        cartRepository.saveChanges(cart);
        return toCartDto(cart);
    }

    @Transactional
    public Map<Long, Integer> getItemsForCheckout(long userId) {
        Map<Long, Integer> items = new LinkedHashMap<>();
        cartRepository.findByUserIdForUpdate(userId)
                .ifPresent(cart -> cart.getItems().forEach(item -> items.put(item.getFoodId(), item.getQuantity())));
        return items;
    }

    @Transactional
    public void clearCart(long userId) {
        cartRepository.findByUserIdForUpdate(userId).ifPresent(cart -> {
            cart.getItems().clear();
            cartRepository.saveChanges(cart);
        });
    }

    private CartDto toCartDto(Cart cart) {
        Map<Long, FoodDto> foods = foodService.findByIds(
                cart.getItems().stream().map(CartItem::getFoodId).toList());
        List<CartItemDto> items = cart.getItems().stream()
                .map(item -> new CartItemDto(item.getId(), foods.get(item.getFoodId()), item.getQuantity()))
                .toList();
        return new CartDto(cart.getId(), cart.getUserId(), items);
    }

    private static BusinessException cartItemNotFound() {
        return BusinessException.notFound("CART_ITEM_NOT_FOUND", "Không tìm thấy món trong giỏ hàng.");
    }
}
