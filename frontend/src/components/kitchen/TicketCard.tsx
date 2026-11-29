import type { KitchenTicket } from '../../types/restaurant'

type Props = {
  ticket: KitchenTicket
  isNew?: boolean
  busy?: boolean
  onAdvanceItem: (itemId: string) => void
  onBumpTicket: (orderId: string) => void
}

export default function TicketCard({
  ticket,
  isNew,
  busy,
  onAdvanceItem,
  onBumpTicket,
}: Props) {
  const allReady = ticket.items.every(i => i.status === 'READY')

  const getElapsedBadgeClass = (mins: number) => {
    if (mins >= 20) return 'urgency-rush'
    if (mins >= 12) return 'urgency-warn'
    return 'urgency-normal'
  }

  return (
    <div
      className={`kds-ticket-card ${isNew ? 'ticket-new-arrival' : ''} ${
        allReady ? 'ticket-all-ready' : ''
      }`}
    >
      {/* Header with Table / Channel & Elapsed Timer */}
      <div className="ticket-header">
        <div className="ticket-table-row">
          <span className="table-badge-large">{ticket.tableNumber}</span>
          <span className="order-type-badge">{ticket.orderType}</span>
        </div>

        <div className="ticket-timer-wrap">
          <span className={`elapsed-timer ${getElapsedBadgeClass(ticket.elapsedMinutes)}`}>
            {ticket.elapsedMinutes}m
          </span>
          <span className="ticket-id-tag">
            #{ticket.ticketId}
            {ticket.orderCode ? ` · ${ticket.orderCode}` : ''}
          </span>
        </div>
      </div>

      <div className="ticket-server-sub">
        {ticket.orderType === 'DINE_IN' ? 'Server' : 'Customer'}: <strong>{ticket.serverName}</strong> | Ordered @ {ticket.createdAt}
        {ticket.deliveryAddress && (
          <div style={{ marginTop: '4px', color: '#475569' }}>
            Address: {ticket.deliveryAddress}
          </div>
        )}
        {ticket.note && (
          <div style={{ marginTop: '4px', color: '#b45309', fontWeight: 600 }}>
            Order Note: {ticket.note}
          </div>
        )}
      </div>

      {/* Touch-Friendly Line Items */}
      <div className="kds-items-list">
        {ticket.items.map(item => {
          const isReady = item.status === 'READY'
          const isCooking = item.status === 'COOKING'

          return (
            <button
              key={item.id}
              type="button"
              className={`kds-item-row status-${item.status.toLowerCase()}`}
              onClick={() => !busy && onAdvanceItem(item.id)}
              disabled={busy}
              title={isReady ? 'Dish ready' : 'Tap to advance status'}
            >
              <div className="item-qty-name">
                <span className="item-qty">{item.quantity}x</span>
                <div>
                  <strong className="item-name">{item.dishName}</strong>
                  {item.modifiers && <span className="item-mod">Note: {item.modifiers}</span>}
                </div>
              </div>

              <div className="item-status-pill">
                {isReady && <span className="status-label ready">READY</span>}
                {isCooking && <span className="status-label cooking">COOKING</span>}
                {!isReady && !isCooking && <span className="status-label queued">QUEUED</span>}
              </div>
            </button>
          )
        })}
      </div>

      {/* Footer / Bump button */}
      <div className="ticket-footer">
        <button
          type="button"
          className={`btn-bump-ticket ${allReady ? 'btn-bump-ready' : ''}`}
          onClick={() => onBumpTicket(ticket.orderId)}
          disabled={busy}
        >
          {allReady ? 'Bump Ticket' : 'Mark All Ready'}
        </button>
      </div>
    </div>
  )
}
