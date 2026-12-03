import type { ReservationItem } from '../../services/mockData'

type Props = {
  reservations: ReservationItem[]
  onSeat: (resId: string, tableNumber: string) => void
}

export default function ReservationsSidebar({ reservations, onSeat }: Props) {
  const confirmedCount = reservations.filter(r => r.status === 'CONFIRMED').length

  return (
    <div className="pos-card reservations-card">
      <div className="pos-card-header">
        <div>
          <h3>Today's Reservations</h3>
          <p className="card-subtitle">{confirmedCount} awaiting check-in</p>
        </div>
        <span className="badge-pill">Today</span>
      </div>

      <div className="reservations-list">
        {reservations.map(res => {
          const isSeated = res.status === 'SEATED'

          return (
            <div
              key={res.id}
              className={`reservation-item ${isSeated ? 'res-seated' : 'res-pending'}`}
            >
              <div className="res-time-badge">
                <span className="res-label-small">Time</span>
                <strong>{res.time}</strong>
              </div>

              <div className="res-details">
                <div className="res-name-row">
                  <strong>{res.customerName}</strong>
                  <span className="res-guests-tag">{res.guests} guests</span>
                </div>
                <div className="res-sub-row">
                  <span>{res.phone}</span>
                  <span className="res-zone-text">{res.zone}</span>
                </div>
                {res.tableNumber && (
                  <div className="res-table-assigned">
                    Assigned: <strong>Table {res.tableNumber}</strong>
                  </div>
                )}
              </div>

              <div className="res-action">
                {isSeated ? (
                  <span className="res-status-pill seated">SEATED</span>
                ) : (
                  <button
                    type="button"
                    className="seat-guest-btn"
                    onClick={() => onSeat(res.id, res.tableNumber || 'T02')}
                  >
                    Seat Guest
                  </button>
                )}
              </div>
            </div>
          )
        })}
      </div>
    </div>
  )
}
