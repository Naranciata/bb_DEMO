package com.bbdemo;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DailyRate(
    int rateId,
    int roomId,
    String roomCode,
    String date,
    BigDecimal price
) {
}
