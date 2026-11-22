package com.bbdemo;

public class RoomUnavailableException extends IllegalStateException {
    public RoomUnavailableException(String message) {
        super(message);
    }
}
