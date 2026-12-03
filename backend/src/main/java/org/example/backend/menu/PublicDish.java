package org.example.backend.menu;

import java.math.BigDecimal;

/** What customers may see: no cost price or audit data. */
public record PublicDish(Long id, String name, String description, String category, BigDecimal price, String imageUrl,
                         boolean vegetarian, short spiceLevel) {
}
