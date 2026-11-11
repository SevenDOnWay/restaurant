import type { KitchenTicket } from '../../services/mockData'

type Props = {
  tickets: KitchenTicket[]
  pollSeconds: number
  nextRefreshIn: number
  onToggleInterval: (sec: number) => void
  onSimulateTicket: () => void
  onReset: () => void
}

export default function KitchenStatsBar({
  tickets,
  pollSeconds,
  nextRefreshIn,
  onToggleInterval,
  onSimulateTicket,
  onReset,
}: Props) {
  const activeTickets = tickets.filter(t => !t.items.every(i => i.status === 'READY'))
  const allItems = activeTickets.flatMap(t => t.items)
  const queuedCount = allItems.filter(i => i.status === 'QUEUED').length
  const cookingCount = allItems.filter(i => i.status === 'COOKING').length

  const avgWait =
    activeTickets.length > 0
      ? Math.round(activeTickets.reduce((sum, t) => sum + t.elapsedMinutes, 0) / activeTickets.length)
      : 0

  return (
    <div className="kds-stats-bar">
      <div className="kds-stats-group">
        <div className="kds-stat-item">
          <span className="stat-label">Active Tickets</span>
          <strong className="stat-val">{activeTickets.length}</strong>
        </div>
        <div className="kds-stat-item">
          <span className="stat-label">Items Queued</span>
          <strong className="stat-val text-warning">{queuedCount}</strong>
        </div>
        <div className="kds-stat-item">
          <span className="stat-label">Items Cooking</span>
          <strong className="stat-val text-info">{cookingCount}</strong>
        </div>
        <div className="kds-stat-item">
          <span className="stat-label">Avg Wait Time</span>
          <strong className={`stat-val ${avgWait > 15 ? 'text-danger' : ''}`}>{avgWait}m</strong>
        </div>
      </div>

      <div className="kds-controls-group">
        {/* Silent polling indicator */}
        <div className="kds-sync-beacon">
          <span className="kds-pulse-dot" />
          <span className="sync-text">
            Auto-refresh in <strong>{nextRefreshIn}s</strong>
          </span>
          <div className="poll-interval-tabs">
            {[5, 10].map(s => (
              <button
                key={s}
                type="button"
                className={`interval-btn ${pollSeconds === s ? 'active' : ''}`}
                onClick={() => onToggleInterval(s)}
              >
                {s}s
              </button>
            ))}
          </div>
        </div>

        {/* Incoming task simulation */}
        <button
          type="button"
          className="btn-simulate-ticket"
          onClick={onSimulateTicket}
          title="Push new ticket into kitchen queue"
        >
          New Order Ticket
        </button>

        <button type="button" className="btn-ghost-sm" onClick={onReset} title="Reset demo queue">
          Reset
        </button>
      </div>
    </div>
  )
}
