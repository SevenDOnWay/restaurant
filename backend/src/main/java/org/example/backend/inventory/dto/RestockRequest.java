package org.example.backend.inventory.dto;

public class RestockRequest {
    private double amount;

    public RestockRequest() {}

    public RestockRequest(double amount) {
        this.amount = amount;
    }

    public double getAmount() {
        return amount;
    }

    public void setAmount(double amount) {
        this.amount = amount;
    }
}
