package com.cinema.booking.application.exception;

import com.cinema.booking.domain.model.session.SessionId;

public class SessionNotFoundException extends NotFoundException {
    public SessionNotFoundException(SessionId id) {
        super("Sessão não encontrada: " + id.value());
    }
}
