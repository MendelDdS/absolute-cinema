package com.cinema.booking.application.port.in;

import java.util.List;
import java.util.UUID;

public record HoldSeatsCommand(UUID sessionId, List<String> seatCodes) {
}
