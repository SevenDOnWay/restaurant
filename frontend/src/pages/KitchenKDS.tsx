import { useState, useEffect, useRef } from 'react'
import TicketCard from '../components/kitchen/TicketCard'
import KitchenStatsBar from '../components/kitchen/KitchenStatsBar'
import KitchenFilters from '../components/kitchen/KitchenFilters'
import '../styles/kitchen.css'
import {
  getKitchenTickets,
  advanceLineItemStatus,
  bumpEntireTicket,
  simulateIncomingTicket,
  resetKitchenData,
} from '../services/kitchenService'
import type { KitchenTicket } from '../services/mockData'

type FilterStatus = 'ALL_ACTIVE' | 'QUEUED' | 'COOKING' | 'READY'
type FilterType = 'ALL' | 'DINE_IN' | 'TAKEAWAY'

export default function KitchenKDS() {
  const [tickets, setTickets] = useState<KitchenTicket[]>([])
  const [statusFilter, setStatusFilter] = useState<FilterStatus>('ALL_ACTIVE')
  const [typeFilter, setTypeFilter] = useState<FilterType>('ALL')
  const [newTicketId, setNewTicketId] = useState<string | null>(null)
  const [silentAlertNotice, setSilentAlertNotice] = useState<string | null>(null)

  // Polling settings (5s default, toggleable to 10s)
  const [pollSeconds, setPollSeconds] = useState<number>(5)
  const [countdown, setCountdown] = useState<number>(pollSeconds)
  const intervalRef = useRef<number | null>(null)

  function loadTickets() {
    setTickets(getKitchenTickets())
  }

  useEffect(() => {
    loadTickets()
  }, [])

  // Smart polling simulation
  useEffect(() => {
    setCountdown(pollSeconds)
    if (intervalRef.current) clearInterval(intervalRef.current)

    intervalRef.current = window.setInterval(() => {
      setCountdown(prev => {
        if (prev <= 1) {
          // Poll tick: refresh tickets state
          loadTickets()
          return pollSeconds
        }
        return prev - 1
      })
    }, 1000)

    return () => {
      if (intervalRef.current) clearInterval(intervalRef.current)
    }
  }, [pollSeconds])

  function handleAdvanceItem(ticketId: string, itemId: string) {
    const updated = advanceLineItemStatus(ticketId, itemId)
    setTickets(updated)
  }

  function handleBumpTicket(ticketId: string) {
    const updated = bumpEntireTicket(ticketId)
    setTickets(updated)
  }

  function handleSimulateIncoming() {
    const { newTicket, allTickets } = simulateIncomingTicket()
    setTickets(allTickets)
    setNewTicketId(newTicket.ticketId)
    setSilentAlertNotice(`🔔 New incoming ticket #${newTicket.ticketId} for Table ${newTicket.tableNumber}`)

    // Clear alert and highlight after 6 seconds
    setTimeout(() => {
      setNewTicketId(null)
      setSilentAlertNotice(null)
    }, 6000)
  }

  function handleReset() {
    const initial = resetKitchenData()
    setTickets(initial)
    setNewTicketId(null)
    setSilentAlertNotice('Kitchen queue reset to default')
    setTimeout(() => setSilentAlertNotice(null), 3000)
  }

  // Filter logic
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
      {/* Visual-only notification flash (no audio chime) */}
      {silentAlertNotice && (
        <div className="kds-silent-flash-banner">
          <span className="flash-beacon">●</span>
          <span>{silentAlertNotice}</span>
        </div>
      )}

      {/* Top Header */}
      <div className="kds-top-bar">
        <div>
          <span className="eyebrow">BACK OF HOUSE • KITCHEN DISPLAY SYSTEM</span>
          <h1>Cook / Kitchen Display</h1>
          <p className="page-desc">
            Live queue lines for QUEUED and COOKING items (idx_oi_kitchen_queue). Tap cards to advance.
          </p>
        </div>
      </div>

      {/* Stats and Sync Bar */}
      <KitchenStatsBar
        tickets={tickets}
        pollSeconds={pollSeconds}
        nextRefreshIn={countdown}
        onToggleInterval={s => setPollSeconds(s)}
        onSimulateTicket={handleSimulateIncoming}
        onReset={handleReset}
      />

      {/* Status & Type Filter Tabs */}
      <KitchenFilters
        statusFilter={statusFilter}
        typeFilter={typeFilter}
        onStatusChange={setStatusFilter}
        onTypeChange={setTypeFilter}
      />

      {/* Large Ticket Cards Grid */}
      {filteredTickets.length === 0 ? (
        <div className="empty-kds-state">
          <span className="empty-chef-icon">👨‍🍳</span>
          <h3>Kitchen Queue is Clear!</h3>
          <p>No tickets currently in this view. Click "Push New Order" to simulate incoming kitchen tasks.</p>
          <button type="button" className="btn-simulate-ticket" onClick={handleSimulateIncoming}>
            ➕ Push New Order Ticket
          </button>
        </div>
      ) : (
        <div className="kds-cards-grid">
          {filteredTickets.map(ticket => (
            <TicketCard
              key={ticket.ticketId}
              ticket={ticket}
              isNew={ticket.ticketId === newTicketId}
              onAdvanceItem={handleAdvanceItem}
              onBumpTicket={handleBumpTicket}
            />
          ))}
        </div>
      )}
    </div>
  )
}
