package org.example.backend.dashboard.dto;

import java.util.Map;

public class DailyRevenueDto {
    private String date;
    private double totalRevenue;
    private int orderCount;
    private Map<String, Double> byMethod;

    public DailyRevenueDto() {}

    public DailyRevenueDto(String date, double totalRevenue, int orderCount, Map<String, Double> byMethod) {
        this.date = date;
        this.totalRevenue = totalRevenue;
        this.orderCount = orderCount;
        this.byMethod = byMethod;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public double getTotalRevenue() {
        return totalRevenue;
    }

    public void setTotalRevenue(double totalRevenue) {
        this.totalRevenue = totalRevenue;
    }

    public int getOrderCount() {
        return orderCount;
    }

    public void setOrderCount(int orderCount) {
        this.orderCount = orderCount;
    }

    public Map<String, Double> getByMethod() {
        return byMethod;
    }

    public void setByMethod(Map<String, Double> byMethod) {
        this.byMethod = byMethod;
    }
}
