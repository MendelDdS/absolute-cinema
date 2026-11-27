package com.cinema.booking.adapter.out.persistence;

import com.cinema.booking.application.port.out.query.SeatMapQueryRepository;
import com.cinema.booking.application.query.SeatStatus;
import com.cinema.booking.application.query.SeatView;
import com.cinema.booking.domain.model.session.SessionId;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class SeatMapQueryPersistenceAdapter implements SeatMapQueryRepository {

    // O filtro "bs.active" fica no ON, e não no WHERE: no WHERE, os assentos livres (sem linha em booking_seats)
    // seriam descartados. O índice único parcial garante no máximo uma linha ativa por assento, sem repetição.
    private static final String FIND_BY_SESSION = """
            SELECT ss.seat_code, bs.seat_code IS NOT NULL AS occupied
            FROM session_seats ss
            LEFT JOIN booking_seats bs
                   ON bs.session_id = ss.session_id
                  AND bs.seat_code = ss.seat_code
                  AND bs.active
            WHERE ss.session_id = ?
            ORDER BY ss.seat_order
            """;

    private final JdbcTemplate jdbcTemplate;

    public SeatMapQueryPersistenceAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<SeatView> findBySessionId(SessionId sessionId) {
        return jdbcTemplate.query(FIND_BY_SESSION,
                (rs, rowNum) -> new SeatView(
                        rs.getString("seat_code"),
                        rs.getBoolean("occupied") ? SeatStatus.OCCUPIED : SeatStatus.AVAILABLE),
                sessionId.value());
    }
}
