package org.example.backend.cart.controller;

import jakarta.validation.Valid;
import org.example.backend.cart.dto.*;
import org.example.backend.cart.service.CartService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Cart", description = "The logged-in customer's single active cart. CUSTOMER only. Every call returns the updated cart.")
@RestController
@RequestMapping("/api/cart")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @Operation(summary = "Get my cart", description = "Returns an empty cart when the customer has none yet.")
    @GetMapping
    public CartResponse getMyCart(Authentication auth) {
        return cartService.getMyCart(auth.getName());
    }

    @Operation(summary = "Add a dish", description = "Adds the dish or increases its quantity. 400 when the dish is sold out or off the menu.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Dish not found")
    @PostMapping("/items")
    public CartResponse addItem(@Valid @RequestBody AddCartItemRequest request, Authentication auth) {
        return cartService.addItem(auth.getName(), request);
    }

    @Operation(summary = "Change quantity or note", description = "Quantity 0 removes the dish.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "No active cart, or the dish is not in it")
    @PutMapping("/items/{menuItemId}")
    public CartResponse updateItem(
            @PathVariable Long menuItemId,
            @Valid @RequestBody UpdateCartItemRequest request,
            Authentication auth
    ) {
        return cartService.updateItem(auth.getName(), menuItemId, request);
    }

    @Operation(summary = "Remove a dish")
    @DeleteMapping("/items/{menuItemId}")
    public CartResponse removeItem(@PathVariable Long menuItemId, Authentication auth) {
        return cartService.removeItem(auth.getName(), menuItemId);
    }

    @Operation(summary = "Set order type and note", description = "orderType: TAKEAWAY or DELIVERY.")
    @PatchMapping
    public CartResponse updateCartMeta(@Valid @RequestBody UpdateCartMetaRequest request, Authentication auth) {
        return cartService.updateCartMeta(auth.getName(), request);
    }

    @Operation(summary = "Empty the cart")
    @DeleteMapping
    public CartResponse clearCart(Authentication auth) {
        return cartService.clearCart(auth.getName());
    }

    @Operation(summary = "Check out", description = "Turns the cart into an order and sends it to the kitchen. 400 when the cart is empty; delivery needs recipientPhone and deliveryAddress.")
    @ApiResponse(responseCode = "201", description = "Order created")
    @ApiResponse(responseCode = "409", description = "A dish is no longer available")
    @PostMapping("/checkout")
    @ResponseStatus(HttpStatus.CREATED)
    public CheckoutResponse checkout(@Valid @RequestBody(required = false) CheckoutCartRequest request, Authentication auth) {
        return cartService.checkout(auth.getName(), request);
    }
}
