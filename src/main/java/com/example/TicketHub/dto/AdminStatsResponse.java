package com.example.TicketHub.dto;

public class AdminStatsResponse {
    private long totalUsers;
    private long totalEvents;
    private long ticketsSold;
    private double revenue;

    public AdminStatsResponse(long totalUsers, long totalEvents, long ticketsSold, double revenue) {
        this.totalUsers = totalUsers;
        this.totalEvents = totalEvents;
        this.ticketsSold = ticketsSold;
        this.revenue = revenue;
    }

    public long getTotalUsers() {
        return totalUsers;
    }

    public long getTotalEvents() {
        return totalEvents;
    }

    public long getTicketsSold() {
        return ticketsSold;
    }

    public double getRevenue() {
        return revenue;
    }
}
