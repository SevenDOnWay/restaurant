package org.example.backend.inventory.dto;

import java.math.BigDecimal;

/** Counts over ALL live ingredients (not just the current page or filter). */
public record IngredientStats(long total, long out, long critical, long low, long ok, BigDecimal stockValue) {
}
