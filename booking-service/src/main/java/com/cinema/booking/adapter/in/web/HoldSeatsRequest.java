package com.cinema.booking.adapter.in.web;

import com.cinema.booking.application.port.in.HoldSeatsCommand;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record HoldSeatsRequest(@NotNull UUID sessionId, @NotNull List<String> seatCodes) {
    HoldSeatsCommand toCommand() {
        return new HoldSeatsCommand(sessionId, seatCodes);
    }
}
