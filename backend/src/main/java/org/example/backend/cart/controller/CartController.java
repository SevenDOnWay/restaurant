package org.example.backend.cart.controller;

import jakarta.validation.Valid;
import org.example.backend.cart.dto.*;
import org.example.backend.cart.service.CartService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cart")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public CartResponse getMyCart(Authentication auth) {
        return cartService.getMyCart(auth.getName());
    }

    @PostMapping("/items")
    public CartResponse addItem(@Valid @RequestBody AddCartItemRequest request, Authentication auth) {
        return cartService.addItem(auth.getName(), request);
    }

    @PutMapping("/items/{menuItemId}")
    public CartResponse updateItem(
            @PathVariable Long menuItemId,
            @Valid @RequestBody UpdateCartItemRequest request,
            Authentication auth
    ) {
        return cartService.updateItem(auth.getName(), menuItemId, request);
    }

    @DeleteMapping("/items/{menuItemId}")
    public CartResponse removeItem(@PathVariable Long menuItemId, Authentication auth) {
        return cartService.removeItem(auth.getName(), menuItemId);
    }

    @PatchMapping
    public CartResponse updateCartMeta(@Valid @RequestBody UpdateCartMetaRequest request, Authentication auth) {
        return cartService.updateCartMeta(auth.getName(), request);
    }

    @DeleteMapping
    public CartResponse clearCart(Authentication auth) {
        return cartService.clearCart(auth.getName());
    }

    @PostMapping("/checkout")
    @ResponseStatus(HttpStatus.CREATED)
    public CheckoutResponse checkout(@Valid @RequestBody(required = false) CheckoutCartRequest request, Authentication auth) {
        return cartService.checkout(auth.getName(), request);
    }
}
