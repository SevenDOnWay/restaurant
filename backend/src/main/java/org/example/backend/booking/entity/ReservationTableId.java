package org.example.backend.booking.entity;

import java.io.Serializable;
import java.util.Objects;

public class ReservationTableId implements Serializable {
    private Long reservationId;
    private Long tableId;

    public ReservationTableId() {}

    public ReservationTableId(Long reservationId, Long tableId) {
        this.reservationId = reservationId;
        this.tableId = tableId;
    }

    public Long getReservationId() { return reservationId; }
    public void setReservationId(Long reservationId) { this.reservationId = reservationId; }

    public Long getTableId() { return tableId; }
    public void setTableId(Long tableId) { this.tableId = tableId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ReservationTableId that = (ReservationTableId) o;
        return Objects.equals(reservationId, that.reservationId) && Objects.equals(tableId, that.tableId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(reservationId, tableId);
    }
}
