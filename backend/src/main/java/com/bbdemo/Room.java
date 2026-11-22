package com.bbdemo;

public record Room(
    int roomId,
    String roomCode,
    String roomName,
    double pricePerNight,
    String status,
    String category,
    int maxOccupancy
) {}
