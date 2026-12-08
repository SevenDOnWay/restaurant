import { useState, useEffect, useRef, useCallback } from 'react'
import { getErrorMessage } from '../api'
import TicketCard from '../components/kitchen/TicketCard'
import KitchenStatsBar from '../components/kitchen/KitchenStatsBar'
import KitchenFilters from '../components/kitchen/KitchenFilters'
import '../styles/kitchen.css'
import {
  getKitchenTickets,
  advanceLineItemStatus,
  bumpEntireTicket,
  subscribeKitchenStream,
} from '../services/kitchenService'
import type { KitchenTicket } from '../types/restaurant'

type FilterStatus = 'ALL_ACTIVE' | 'QUEUED' | 'COOKING' | 'READY'
type FilterType = 'ALL' | 'DINE_IN' | 'TAKEAWAY' | 'DELIVERY'

export default function KitchenKDS() {
  const [tickets, setTickets] = useState<KitchenTicket[]>([])
  const [statusFilter, setStatusFilter] = useState<FilterStatus>('ALL_ACTIVE')
  const [typeFilter, setTypeFilter] = useState<FilterType>('ALL')
  const [newTicketId, setNewTicketId] = useState<string | null>(null)
  const [silentAlertNotice, setSilentAlertNotice] = useState<string | null>(null)
  const [sseConnected, setSseConnected] = useState(false)
  const [loading, setLoading] = useState(true)
  const [busyOrderId, setBusyOrderId] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  const knownOrderIdsRef = useRef<Set<string> | null>(null)
  const alertTimerRef = useRef<number | null>(null)

  const applyIncomingTickets = useCallback((incoming: KitchenTicket[]) => {
    setTickets(incoming)
    setLoading(false)
    setError(null)

    if (knownOrderIdsRef.current === null) {
      knownOrderIdsRef.current = new Set(incoming.map(t => t.orderId))
      return
    }

    const newlyArrived = incoming.find(t => !knownOrderIdsRef.current!.has(t.orderId))
    knownOrderIdsRef.current = new Set(incoming.map(t => t.orderId))

    if (newlyArrived) {
      setNewTicketId(newlyArrived.ticketId)
      setSilentAlertNotice(
        `New order #${newlyArrived.ticketId} (${newlyArrived.tableNumber}) arrived!`
      )
      if (alertTimerRef.current) clearTimeout(alertTimerRef.current)
      alertTimerRef.current = window.setTimeout(() => {
        setNewTicketId(null)
        setSilentAlertNotice(null)
      }, 6000)
    }
  }, [])

  useEffect(() => {
    const unsubscribe = subscribeKitchenStream({
      onTickets: applyIncomingTickets,
      onStatusChange: connected => {
        setSseConnected(connected)
        if (connected) setError(null)
      },
      onError: msg => setError(msg),
    })

    // Refresh elapsedMinutes display smoothly every 60s between SSE pushes
    const minuteTicker = window.setInterval(() => {
      setTickets(prev =>
        prev.map(t => ({ ...t, elapsedMinutes: t.elapsedMinutes + 1 }))
      )
    }, 60000)

    return () => {
      unsubscribe()
      clearInterval(minuteTicker)
      if (alertTimerRef.current) clearTimeout(alertTimerRef.current)
    }
  }, [applyIncomingTickets])

  async function handleSyncNow() {
    setLoading(true)
    setError(null)
    try {
      const fresh = await getKitchenTickets()
      applyIncomingTickets(fresh)
    } catch (err) {
      setError(getErrorMessage(err, 'Failed to fetch kitchen tickets'))
    } finally {
      setLoading(false)
    }
  }

  async function handleAdvanceItem(orderId: string, itemId: string) {
    try {
      setBusyOrderId(orderId)
      const updated = await advanceLineItemStatus(itemId)
      applyIncomingTickets(updated)
    } catch (err) {
      setError(getErrorMessage(err, 'Failed to update dish status'))
    } finally {
      setBusyOrderId(null)
    }
  }

  async function handleBumpTicket(orderId: string) {
    try {
      setBusyOrderId(orderId)
      const updated = await bumpEntireTicket(orderId)
      applyIncomingTickets(updated)
    } catch (err) {
      setError(getErrorMessage(err, 'Failed to bump ticket'))
    } finally {
      setBusyOrderId(null)
    }
  }

  const filteredTickets = tickets.filter(t => {
    const isReady = t.items.every(i => i.status === 'READY')

    if (typeFilter !== 'ALL' && t.orderType !== typeFilter) return false

    if (statusFilter === 'ALL_ACTIVE') return !isReady
    if (statusFilter === 'QUEUED') return t.items.some(i => i.status === 'QUEUED')
    if (statusFilter === 'COOKING') return t.items.some(i => i.status === 'COOKING')
    if (statusFilter === 'READY') return isReady
    return true
  })

  return (
    <div className="page kds-page">
      {/* Visual-only notification flash when a new order arrives via SSE */}
      {silentAlertNotice && (
        <div className="kds-silent-flash-banner">
          <span className="flash-beacon">●</span>
          <span>{silentAlertNotice}</span>
        </div>
      )}

      {error && (
        <div className="auth-alert auth-alert-error" style={{ marginBottom: '16px' }}>
          <span>⚠️</span>
          <div>{error}</div>
        </div>
      )}

      {/* Top Header */}
      <div className="kds-top-bar">
        <div>
          <span className="eyebrow">BACK OF HOUSE | KITCHEN DISPLAY SYSTEM</span>
          <h1>Cook / Kitchen Display</h1>
          <p className="page-desc">
            Real-time queue streamed via SSE from PostgreSQL orders. Tap dishes to advance cooking status.
          </p>
        </div>
      </div>

      {/* Stats and Live SSE Bar */}
      <KitchenStatsBar
        tickets={tickets}
        sseConnected={sseConnected}
        loading={loading}
        onSyncNow={handleSyncNow}
      />

      {/* Status & Type Filter Tabs */}
      <KitchenFilters
        statusFilter={statusFilter}
        typeFilter={typeFilter}
        onStatusChange={setStatusFilter}
        onTypeChange={setTypeFilter}
      />

      {/* Large Ticket Cards Grid */}
      {loading && tickets.length === 0 ? (
        <div className="empty-kds-state">
          <h3>Connecting to Kitchen Stream...</h3>
          <p>Loading active orders from database.</p>
        </div>
      ) : filteredTickets.length === 0 ? (
        <div className="empty-kds-state">
          <h3>Kitchen Queue is Clear</h3>
          <p>No active tickets match the current filter. New customer and POS orders will appear here automatically.</p>
          <button type="button" className="btn-ghost-sm" onClick={handleSyncNow}>
            Sync Now
          </button>
        </div>
      ) : (
        <div className="kds-cards-grid">
          {filteredTickets.map(ticket => (
            <TicketCard
              key={ticket.orderId}
              ticket={ticket}
              isNew={ticket.ticketId === newTicketId}
              busy={busyOrderId === ticket.orderId}
              onAdvanceItem={itemId => handleAdvanceItem(ticket.orderId, itemId)}
              onBumpTicket={handleBumpTicket}
            />
          ))}
        </div>
      )}
    </div>
  )
}
