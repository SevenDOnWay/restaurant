import type { KitchenTicket } from '../../types/restaurant'

type Props = {
  tickets: KitchenTicket[]
  sseConnected: boolean
  loading: boolean
  onSyncNow: () => void
}

export default function KitchenStatsBar({
  tickets,
  sseConnected,
  loading,
  onSyncNow,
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
        <div className="kds-sync-beacon" title={sseConnected ? 'Connected via Server-Sent Events' : 'Reconnecting to kitchen stream...'}>
          <span
            className="kds-pulse-dot"
            style={{ background: sseConnected ? '#16a34a' : '#dc2626' }}
          />
          <span className="sync-text">
            {sseConnected ? 'Live SSE' : 'Reconnecting...'}
          </span>
        </div>

        <button
          type="button"
          className="btn-ghost-sm"
          onClick={onSyncNow}
          disabled={loading}
          title="Force refresh kitchen queue from server"
        >
          {loading ? 'Syncing...' : 'Sync Now'}
        </button>
      </div>
    </div>
  )
}
