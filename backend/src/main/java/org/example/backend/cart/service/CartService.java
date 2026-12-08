package org.example.backend.cart.service;

import org.example.backend.cart.dto.*;
import org.example.backend.cart.entity.Cart;
import org.example.backend.cart.entity.CartItem;
import org.example.backend.cart.entity.CartItemId;
import org.example.backend.cart.repository.CartItemRepository;
import org.example.backend.cart.repository.CartRepository;
import org.example.backend.kitchen.service.KitchenService;
import org.example.backend.inventory.service.StockGuardService;
import org.example.backend.menu.MenuItem;
import org.example.backend.menu.MenuItemRepository;
import org.example.backend.notification.NotificationEvents.OrderPlacedEvent;
import org.example.backend.user.User;
import org.example.backend.user.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class CartService {

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final MenuItemRepository menuItemRepository;
    private final UserRepository userRepository;
    private final JdbcTemplate jdbcTemplate;
    private final KitchenService kitchenService;
    private final StockGuardService stockGuard;
    private final ApplicationEventPublisher events;

    public CartService(
            CartRepository cartRepository,
            CartItemRepository cartItemRepository,
            MenuItemRepository menuItemRepository,
            UserRepository userRepository,
            JdbcTemplate jdbcTemplate,
            KitchenService kitchenService,
            StockGuardService stockGuard,
            ApplicationEventPublisher events
    ) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.menuItemRepository = menuItemRepository;
        this.userRepository = userRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.kitchenService = kitchenService;
        this.stockGuard = stockGuard;
        this.events = events;
    }

    private User getCustomer(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        if (!user.getIsActive()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account is deactivated");
        }

        if (user.getRoleEntity() != null && !"CUSTOMER".equalsIgnoreCase(user.getRoleEntity().getName())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Staff accounts cannot own a customer shopping cart. Please use the Cashier POS terminal."
            );
        }

        return user;
    }

    @Transactional
    public Cart getOrCreateActiveCartEntity(User customer) {
        return cartRepository.findByCustomerIdAndStatus(customer.getId(), "ACTIVE")
                .orElseGet(() -> {
                    Cart newCart = new Cart(customer.getId(), "DELIVERY");
                    return cartRepository.save(newCart);
                });
    }

    @Transactional(readOnly = true)
    public CartResponse getMyCart(String userEmail) {
        User customer = getCustomer(userEmail);
        Optional<Cart> cartOpt = cartRepository.findByCustomerIdAndStatus(customer.getId(), "ACTIVE");
        if (cartOpt.isEmpty()) {
            return new CartResponse(
                    null,
                    "DELIVERY",
                    "ACTIVE",
                    null,
                    0,
                    0,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    0,
                    List.of()
            );
        }
        return buildCartResponse(cartOpt.get());
    }

    @Transactional
    public CartResponse addItem(String userEmail, AddCartItemRequest req) {
        User customer = getCustomer(userEmail);
        Cart cart = getOrCreateActiveCartEntity(customer);

        MenuItem menuItem = menuItemRepository.findById(req.menuItemId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Menu item not found"));

        if (!menuItem.isActive() || menuItem.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "\"" + menuItem.getName() + "\" is no longer on the menu");
        }
        if (!menuItem.isAvailable()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "\"" + menuItem.getName() + "\" is sold out right now");
        }

        CartItemId itemId = new CartItemId(cart.getId(), menuItem.getId());
        Optional<CartItem> existingItemOpt = cartItemRepository.findById(itemId);

        if (existingItemOpt.isPresent()) {
            CartItem existing = existingItemOpt.get();
            int newQty = existing.getQuantity() + req.quantity();
            if (newQty > 100) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Maximum quantity per item is 100");
            }
            existing.setQuantity((short) newQty);
            if (req.note() != null && !req.note().isBlank()) {
                existing.setNote(req.note());
            }
            existing.setUpdatedAt(OffsetDateTime.now());
            cartItemRepository.save(existing);
        } else {
            CartItem newItem = new CartItem(cart, menuItem, req.quantity(), req.note());
            cart.getItems().add(newItem);
            cartItemRepository.save(newItem);
        }

        cart.setUpdatedAt(OffsetDateTime.now());
        cartRepository.save(cart);

        return buildCartResponse(cart);
    }

    @Transactional
    public CartResponse updateItem(String userEmail, Long menuItemId, UpdateCartItemRequest req) {
        User customer = getCustomer(userEmail);
        Cart cart = cartRepository.findByCustomerIdAndStatus(customer.getId(), "ACTIVE")
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No active cart found"));

        CartItemId itemId = new CartItemId(cart.getId(), menuItemId);
        CartItem item = cartItemRepository.findById(itemId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Item not in cart"));

        if (req.quantity() <= 0) {
            cart.getItems().removeIf(ci -> ci.getId() != null && ci.getId().getMenuItemId().equals(menuItemId));
            cartItemRepository.deleteByCartIdAndMenuItemId(cart.getId(), menuItemId);
        } else {
            item.setQuantity(req.quantity());
            if (req.note() != null) {
                item.setNote(req.note());
            }
            item.setUpdatedAt(OffsetDateTime.now());
            cartItemRepository.save(item);
        }

        cart.setUpdatedAt(OffsetDateTime.now());
        cartRepository.save(cart);

        return buildCartResponse(cart);
    }

    @Transactional
    public CartResponse removeItem(String userEmail, Long menuItemId) {
        return updateItem(userEmail, menuItemId, new UpdateCartItemRequest((short) 0, null));
    }

    @Transactional
    public CartResponse updateCartMeta(String userEmail, UpdateCartMetaRequest req) {
        User customer = getCustomer(userEmail);
        Cart cart = getOrCreateActiveCartEntity(customer);

        if (req.orderType() != null && !req.orderType().isBlank()) {
            cart.setOrderType(req.orderType().toUpperCase());
        }
        if (req.note() != null) {
            cart.setNote(req.note());
        }
        cart.setUpdatedAt(OffsetDateTime.now());
        cartRepository.save(cart);

        return buildCartResponse(cart);
    }

    @Transactional
    public CartResponse clearCart(String userEmail) {
        User customer = getCustomer(userEmail);
        Optional<Cart> cartOpt = cartRepository.findByCustomerIdAndStatus(customer.getId(), "ACTIVE");
        if (cartOpt.isEmpty()) {
            return getMyCart(userEmail);
        }

        Cart cart = cartOpt.get();
        cart.getItems().clear();
        cartItemRepository.deleteByCartId(cart.getId());
        cart.setUpdatedAt(OffsetDateTime.now());
        cartRepository.save(cart);

        return buildCartResponse(cart);
    }

    @Transactional
    public CheckoutResponse checkout(String userEmail, CheckoutCartRequest req) {
        User customer = getCustomer(userEmail);
        Cart cart = cartRepository.findByCustomerIdAndStatus(customer.getId(), "ACTIVE")
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "No active cart to check out"));

        if (cart.getItems().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cart is empty");
        }

        Long orderId;
        try {
            orderId = cartRepository.checkoutCart(
                    cart.getId(),
                    req != null ? req.recipientName() : null,
                    req != null ? req.recipientPhone() : null,
                    req != null ? req.deliveryAddress() : null
            );
        } catch (Exception ex) {
            // Trigger check_violation or not_null_violation
            String msg = ex.getMessage();
            if (msg != null && msg.contains("Not available any more")) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, msg);
            }
            if (msg != null && msg.contains("required for delivery")) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A delivery address and phone number are required for delivery");
            }
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Checkout failed: " + ex.getMessage(), ex);
        }

        // Deduct the recipe stock now; a shortage throws 409 and rolls back the checkout.
        List<Long> itemIds = jdbcTemplate.queryForList(
                "SELECT id FROM order_items WHERE order_id = ? ORDER BY id", Long.class, orderId);
        stockGuard.consumeForOrderItems(itemIds, customer.getId());

        // Fetch the generated order
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT order_code, order_type, status, total_amount FROM orders WHERE id = ?",
                orderId
        );

        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Order was created but could not be retrieved");
        }

        Map<String, Object> order = rows.get(0);
        String orderCode = (String) order.get("order_code");
        String orderType = (String) order.get("order_type");
        String status = (String) order.get("status");
        BigDecimal totalAmount = (BigDecimal) order.get("total_amount");

        kitchenService.notifyOrderChangedAfterCommit();
        // "Order received" mail, sent only after this checkout commits (see EmailEventListener).
        events.publishEvent(new OrderPlacedEvent(orderId));

        return new CheckoutResponse(
                orderId,
                orderCode,
                orderType,
                status,
                totalAmount != null ? totalAmount : BigDecimal.ZERO,
                "Order placed successfully!"
        );
    }

    private CartResponse buildCartResponse(Cart cart) {
        List<CartItemDto> itemDtos = new ArrayList<>();
        BigDecimal estimatedSubtotal = BigDecimal.ZERO;
        int itemCount = 0;
        int unavailableCount = 0;

        for (CartItem ci : cart.getItems()) {
            MenuItem m = ci.getMenuItem();
            BigDecimal price = m.getPrice() != null ? m.getPrice() : BigDecimal.ZERO;
            BigDecimal lineTotal = price.multiply(BigDecimal.valueOf(ci.getQuantity()));
            estimatedSubtotal = estimatedSubtotal.add(lineTotal);
            itemCount += ci.getQuantity();

            boolean isAvailable = m.isAvailable();
            boolean isActive = m.isActive() && m.getDeletedAt() == null;
            if (!isAvailable || !isActive) {
                unavailableCount++;
            }

            itemDtos.add(new CartItemDto(
                    m.getId(),
                    m.getName(),
                    m.getImageUrl(),
                    m.getCategory() != null ? m.getCategory().getName() : "General",
                    price,
                    price,
                    ci.getQuantity(),
                    lineTotal,
                    ci.getNote(),
                    isAvailable,
                    isActive
            ));
        }

        BigDecimal estimatedTax = estimatedSubtotal.multiply(new BigDecimal("0.08")).setScale(0, RoundingMode.HALF_UP);
        BigDecimal estimatedTotal = estimatedSubtotal.add(estimatedTax);

        return new CartResponse(
                cart.getId(),
                cart.getOrderType(),
                cart.getStatus(),
                cart.getNote(),
                itemDtos.size(),
                itemCount,
                estimatedSubtotal,
                estimatedTax,
                estimatedTotal,
                unavailableCount,
                itemDtos
        );
    }
}
