import type { KitchenTicket } from '../../services/mockData'

type Props = {
  ticket: KitchenTicket
  isNew?: boolean
  onAdvanceItem: (ticketId: string, itemId: string) => void
  onBumpTicket: (ticketId: string) => void
}

export default function TicketCard({
  ticket,
  isNew,
  onAdvanceItem,
  onBumpTicket,
}: Props) {
  const allReady = ticket.items.every(i => i.status === 'READY')

  // Elapsed wait color coding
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
      {/* Header with Table # & Elapsed Timer */}
      <div className="ticket-header">
        <div className="ticket-table-row">
          <span className="table-badge-large">{ticket.tableNumber}</span>
          <span className="order-type-badge">{ticket.orderType}</span>
        </div>

        <div className="ticket-timer-wrap">
          <span className={`elapsed-timer ${getElapsedBadgeClass(ticket.elapsedMinutes)}`}>
            ⏱ {ticket.elapsedMinutes}m ago
          </span>
          <span className="ticket-id-tag">#{ticket.ticketId}</span>
        </div>
      </div>

      <div className="ticket-server-sub">
        Server: <strong>{ticket.serverName}</strong> • Ordered @ {ticket.createdAt}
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
              onClick={() => onAdvanceItem(ticket.ticketId, item.id)}
              title="Tap to advance status"
            >
              <div className="item-qty-name">
                <span className="item-qty">{item.quantity}x</span>
                <div>
                  <strong className="item-name">{item.dishName}</strong>
                  {item.modifiers && <span className="item-mod">⚠ {item.modifiers}</span>}
                </div>
              </div>

              <div className="item-status-pill">
                {isReady && <span className="status-label ready">✓ READY</span>}
                {isCooking && <span className="status-label cooking">🍳 COOKING</span>}
                {!isReady && !isCooking && <span className="status-label queued">⏳ QUEUED</span>}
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
          onClick={() => onBumpTicket(ticket.ticketId)}
        >
          {allReady ? '✓ Bump Completed Ticket' : 'Mark All Ready'}
        </button>
      </div>
    </div>
  )
}
