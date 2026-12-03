package org.example.backend.dashboard.service;

import org.example.backend.dashboard.dto.BestSellerDto;
import org.example.backend.dashboard.dto.DailyRevenueDto;
import org.example.backend.dashboard.dto.MenuItemRatingDto;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;

@Service
public class DashboardService {

    private final JdbcTemplate jdbcTemplate;

    public DashboardService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<DailyRevenueDto> getRevenueData(int days) {
        String sql = """
            SELECT 
                TO_CHAR(paid_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD') AS pay_date,
                UPPER(method) AS pay_method,
                COUNT(DISTINCT order_id) AS order_cnt,
                COALESCE(SUM(amount), 0) AS method_total
            FROM payments
            WHERE paid_at IS NOT NULL
            GROUP BY pay_date, pay_method
            ORDER BY pay_date ASC
        """;

        Map<String, DailyRevenueDto> dateMap = new LinkedHashMap<>();

        jdbcTemplate.query(sql, rs -> {
            String date = rs.getString("pay_date");
            String method = rs.getString("pay_method");
            int orderCount = rs.getInt("order_cnt");
            double amount = rs.getDouble("method_total");

            DailyRevenueDto dto = dateMap.computeIfAbsent(date, d -> {
                Map<String, Double> methods = new HashMap<>();
                methods.put("CASH", 0.0);
                methods.put("CARD", 0.0);
                methods.put("BANK_TRANSFER", 0.0);
                methods.put("E_WALLET", 0.0);
                return new DailyRevenueDto(d, 0.0, 0, methods);
            });

            Map<String, Double> byMethod = dto.getByMethod();
            byMethod.put(method, byMethod.getOrDefault(method, 0.0) + amount);
            dto.setTotalRevenue(dto.getTotalRevenue() + amount);
            dto.setOrderCount(dto.getOrderCount() + orderCount);
        });

        List<DailyRevenueDto> list = new ArrayList<>(dateMap.values());
        if (days > 0 && list.size() > days) {
            return list.subList(list.size() - days, list.size());
        }
        return list;
    }

    public List<BestSellerDto> getBestSellers(int limit) {
        String sql = """
            SELECT 
                m.id,
                m.name,
                COALESCE(c.name, 'Main Course') AS category,
                m.image_url,
                COALESCE(m.price, 0) AS price,
                COALESCE(SUM(oi.quantity), 0) AS units_sold,
                COALESCE(SUM(oi.line_total), 0) AS total_revenue
            FROM menu_items m
            LEFT JOIN categories c ON m.category_id = c.id
            LEFT JOIN order_items oi ON m.id = oi.menu_item_id
            GROUP BY m.id, m.name, c.name, m.image_url, m.price
            ORDER BY units_sold DESC, total_revenue DESC
            LIMIT ?
        """;

        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            String id = String.valueOf(rs.getLong("id"));
            String name = rs.getString("name");
            String category = rs.getString("category");
            String rawImage = rs.getString("image_url");
            double price = rs.getDouble("price");
            int unitsSold = rs.getInt("units_sold");
            double totalRevenue = rs.getDouble("total_revenue");

            String image = resolveImage(name, category, rawImage);

            return new BestSellerDto(id, name, category, image, price, unitsSold, totalRevenue);
        }, limit);
    }

    public List<MenuItemRatingDto> getMenuItemRatings() {
        String sql = """
            SELECT 
                v.menu_item_id,
                v.sku,
                v.name,
                COALESCE(v.review_count, 0) AS review_count,
                COALESCE(v.average_rating, 0) AS average_rating,
                COALESCE(c.name, 'Chef Special') AS category,
                COALESCE(m.price, 45000) AS price,
                m.image_url
            FROM v_menu_item_ratings v
            LEFT JOIN menu_items m ON v.menu_item_id = m.id
            LEFT JOIN categories c ON m.category_id = c.id
            ORDER BY v.average_rating DESC, v.review_count DESC
        """;

        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            String menuItemId = String.valueOf(rs.getLong("menu_item_id"));
            String dishName = rs.getString("name");
            String category = rs.getString("category");
            double avgRating = rs.getDouble("average_rating");
            int totalReviews = rs.getInt("review_count");
            BigDecimal priceVal = rs.getBigDecimal("price");
            String rawImage = rs.getString("image_url");

            String formattedPrice = priceVal != null
                    ? String.format("%,d₫", priceVal.longValue())
                    : "45,000₫";

            int fiveStarPercent;
            List<String> tags = new ArrayList<>();
            if (avgRating >= 4.5) {
                fiveStarPercent = 92;
                tags.add("Top Rated");
                tags.add("Customer Favorite");
            } else if (avgRating >= 3.8) {
                fiveStarPercent = 78;
                tags.add("Highly Recommended");
            } else if (avgRating > 0) {
                fiveStarPercent = 60;
                tags.add("Popular");
            } else {
                fiveStarPercent = 0;
                tags.add("New Dish");
            }

            String image = resolveImage(dishName, category, rawImage);

            return new MenuItemRatingDto(
                    menuItemId,
                    dishName,
                    category,
                    image,
                    formattedPrice,
                    avgRating,
                    totalReviews,
                    fiveStarPercent,
                    tags
            );
        });
    }

    private String resolveImage(String name, String category, String rawImage) {
        if (rawImage != null && (rawImage.startsWith("http://") || rawImage.startsWith("https://"))) {
            return rawImage;
        }

        String lower = (name + " " + category).toLowerCase();
        if (lower.contains("burger")) {
            return "https://images.unsplash.com/photo-1568901346375-23c9450c58cd?auto=format&fit=crop&w=800&q=80";
        } else if (lower.contains("chicken") || lower.contains("gà")) {
            return "https://images.unsplash.com/photo-1626082927389-6cd097cdc6ec?auto=format&fit=crop&w=800&q=80";
        } else if (lower.contains("phở") || lower.contains("bún") || lower.contains("noodle")) {
            return "https://images.unsplash.com/photo-1582878826629-29b7ad1cdc43?auto=format&fit=crop&w=800&q=80";
        } else if (lower.contains("cà phê") || lower.contains("coffee") || lower.contains("tea") || lower.contains("mía") || lower.contains("juice") || lower.contains("drink")) {
            return "https://images.unsplash.com/photo-1556679343-c7306c1976bc?auto=format&fit=crop&w=800&q=80";
        } else if (lower.contains("gỏi cuốn") || lower.contains("chả giò") || lower.contains("appetizer")) {
            return "https://images.unsplash.com/photo-1534422298391-e4f8c172dddb?auto=format&fit=crop&w=800&q=80";
        } else if (lower.contains("chè") || lower.contains("dessert")) {
            return "https://images.unsplash.com/photo-1551024709-8f23befc6f87?auto=format&fit=crop&w=800&q=80";
        } else if (lower.contains("cơm") || lower.contains("rice")) {
            return "https://images.unsplash.com/photo-1512058564366-18510be2db19?auto=format&fit=crop&w=800&q=80";
        }
        return "https://images.unsplash.com/photo-1546069901-ba9599a7e63c?auto=format&fit=crop&w=800&q=80";
    }
}
