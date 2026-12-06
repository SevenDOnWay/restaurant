package org.example.backend.cart.repository;

import org.example.backend.cart.entity.Cart;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CartRepository extends JpaRepository<Cart, Long> {

    Optional<Cart> findByCustomerIdAndStatus(Long customerId, String status);

    @Query(value = "SELECT fn_checkout_cart(:cartId, :recipientName, :recipientPhone, :deliveryAddress)", nativeQuery = true)
    Long checkoutCart(
            @Param("cartId") Long cartId,
            @Param("recipientName") String recipientName,
            @Param("recipientPhone") String recipientPhone,
            @Param("deliveryAddress") String deliveryAddress
    );
}
