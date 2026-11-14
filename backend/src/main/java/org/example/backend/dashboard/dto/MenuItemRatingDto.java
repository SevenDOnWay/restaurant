package org.example.backend.dashboard.dto;

import java.util.List;

public class MenuItemRatingDto {
    private String menuItemId;
    private String dishName;
    private String category;
    private String image;
    private String price;
    private double avgRating;
    private int totalReviews;
    private int fiveStarPercent;
    private List<String> tags;

    public MenuItemRatingDto() {}

    public MenuItemRatingDto(String menuItemId, String dishName, String category, String image, String price, double avgRating, int totalReviews, int fiveStarPercent, List<String> tags) {
        this.menuItemId = menuItemId;
        this.dishName = dishName;
        this.category = category;
        this.image = image;
        this.price = price;
        this.avgRating = avgRating;
        this.totalReviews = totalReviews;
        this.fiveStarPercent = fiveStarPercent;
        this.tags = tags;
    }

    public String getMenuItemId() {
        return menuItemId;
    }

    public void setMenuItemId(String menuItemId) {
        this.menuItemId = menuItemId;
    }

    public String getDishName() {
        return dishName;
    }

    public void setDishName(String dishName) {
        this.dishName = dishName;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getImage() {
        return image;
    }

    public void setImage(String image) {
        this.image = image;
    }

    public String getPrice() {
        return price;
    }

    public void setPrice(String price) {
        this.price = price;
    }

    public double getAvgRating() {
        return avgRating;
    }

    public void setAvgRating(double avgRating) {
        this.avgRating = avgRating;
    }

    public int getTotalReviews() {
        return totalReviews;
    }

    public void setTotalReviews(int totalReviews) {
        this.totalReviews = totalReviews;
    }

    public int getFiveStarPercent() {
        return fiveStarPercent;
    }

    public void setFiveStarPercent(int fiveStarPercent) {
        this.fiveStarPercent = fiveStarPercent;
    }

    public List<String> getTags() {
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = tags;
    }
}
