package com.bbdemo;

public record Room(
    int roomId,
    String roomCode,
    String roomName,
    double pricePerNight,
    double currentPrice,
    Double previousPrice,
    int availableUnits,
    int totalUnits,
    String status,
    String category,
    int maxOccupancy
) {
    public Room(int roomId, String roomCode, String roomName, double pricePerNight, String status, String category, int maxOccupancy) {
        this(roomId, roomCode, roomName, pricePerNight, pricePerNight, null, 0, 1, status, category, maxOccupancy);
    }
}
