import { useState, useEffect, useCallback } from 'react'
import { getErrorMessage, isConflictError } from '../api'
import FloorPlanGrid from '../components/pos/FloorPlanGrid'
import ReservationsSidebar from '../components/pos/ReservationsSidebar'
import UnpaidQueue from '../components/pos/UnpaidQueue'
import PaymentModal from '../components/pos/PaymentModal'
import MenuGrid from '../components/pos/MenuGrid'
import OrderPanel, { type CartLine } from '../components/pos/OrderPanel'
import { getPublicMenu, type PublicDish } from '../services/menuService'
import '../styles/pos.css'
import {
  getTables,
  updateTableStatus,
  getReservations,
  seatReservation,
  getUnpaidOrders,
  payOrder,
  cancelOrder,
  resetPosData,
  createOrder,
} from '../services/posService'
import type {
  RestaurantTable,
  ReservationItem,
  UnpaidOrder,
  TableStatus,
  PaymentMethod,
} from '../types/restaurant'

type View = 'TABLES' | 'MENU' | 'UNPAID' | 'RESERVATIONS'

export default function CashierPOS() {
  const [tables, setTables] = useState<RestaurantTable[]>([])
  const [reservations, setReservations] = useState<ReservationItem[]>([])
  const [unpaidOrders, setUnpaidOrders] = useState<UnpaidOrder[]>([])
  const [selectedTableId, setSelectedTableId] = useState<string | null>(null)
  const [activePaymentOrder, setActivePaymentOrder] = useState<UnpaidOrder | null>(null)
  const [actionNotice, setActionNotice] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [view, setView] = useState<View>('TABLES')
  const [dishes, setDishes] = useState<PublicDish[]>([])
  // Unsent dishes and guest counts are kept per table, so switching tables loses nothing
  const [carts, setCarts] = useState<Record<string, CartLine[]>>({})
  const [guestCounts, setGuestCounts] = useState<Record<string, number>>({})
  const [sending, setSending] = useState(false)

  const loadData = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [tData, rData, uData, mData] = await Promise.all([
        getTables(),
        getReservations(),
        getUnpaidOrders(),
        getPublicMenu(),
      ])
      setDishes(mData)
      setTables(tData)
      setReservations(rData)
      setUnpaidOrders(uData)
    } catch (err) {
      setError(getErrorMessage(err, 'Failed to connect to POS backend'))
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    loadData()
  }, [loadData])

  function showNotice(text: string) {
    setActionNotice(text)
    setTimeout(() => setActionNotice(null), 3500)
  }

  function handleSelectTable(table: RestaurantTable) {
    setSelectedTableId(prev => (prev === table.id ? null : table.id))
  }

  const selectedTable = tables.find(t => t.id === selectedTableId) ?? null
  const selectedOrder = unpaidOrders.find(o => o.orderId === selectedTable?.unpaidOrderId) ?? null
  const cart = selectedTableId ? carts[selectedTableId] ?? [] : []
  const guests = selectedTable
    ? guestCounts[selectedTable.id] ?? selectedTable.currentGuests ?? 1
    : 1

  function handleQuantityChange(dishId: number, quantity: number) {
    if (!selectedTableId) return
    setCarts(prev => ({
      ...prev,
      [selectedTableId]: (prev[selectedTableId] ?? [])
        .map(l => (l.dish.id === dishId ? { ...l, quantity } : l))
        .filter(l => l.quantity > 0),
    }))
  }

  function handleAddDish(dish: PublicDish) {
    if (!selectedTableId) return
    setCarts(prev => {
      const lines = prev[selectedTableId] ?? []
      const exists = lines.some(l => l.dish.id === dish.id)
      return {
        ...prev,
        [selectedTableId]: exists
          ? lines.map(l => (l.dish.id === dish.id ? { ...l, quantity: Math.min(99, l.quantity + 1) } : l))
          : [...lines, { dish, quantity: 1 }],
      }
    })
  }

  async function handleSendOrder() {
    if (!selectedTable || cart.length === 0) return
    const tableId = selectedTable.id
    setSending(true)
    try {
      const result = await createOrder(
        tableId,
        guests,
        cart.map(l => ({ menuItemId: l.dish.id, quantity: l.quantity })),
      )
      setTables(result.tables)
      setUnpaidOrders(result.unpaidOrders)
      setCarts(prev => ({ ...prev, [tableId]: [] }))
      showNotice(`Order sent for Table ${selectedTable.tableNumber}`)
    } catch (err) {
      showNotice(`Error: ${getErrorMessage(err, 'Order failed')}`)
      if (isConflictError(err)) loadData()
    } finally {
      setSending(false)
    }
  }

  async function handleChangeTableStatus(tableId: string, status: TableStatus) {
    try {
      const updated = await updateTableStatus(tableId, status)
      setTables(updated)
      showNotice(`Table status updated to ${status}`)
    } catch (err) {
      showNotice(`Error: ${getErrorMessage(err, 'Update failed')}`)
      if (isConflictError(err)) loadData()
    }
  }

  async function handleSeatReservation(resId: string, tableNumber: string) {
    try {
      const result = await seatReservation(resId, tableNumber)
      setReservations(result.reservations)
      setTables(result.tables)
      showNotice(`Guest seated at Table ${tableNumber}`)
    } catch (err) {
      showNotice(`Error: ${getErrorMessage(err, 'Seating failed')}`)
      if (isConflictError(err)) loadData()
    }
  }

  async function handleConfirmPayment(
    orderId: string,
    method: PaymentMethod,
    amountReceived: number,
    customerEmail?: string,
  ) {
    try {
      const paidTableId = tables.find(t => t.unpaidOrderId === orderId)?.id
      const result = await payOrder(orderId, method, amountReceived, customerEmail)
      setUnpaidOrders(result.unpaidOrders)
      setTables(result.tables)
      if (paidTableId) {
        setGuestCounts(prev => {
          const next = { ...prev }
          delete next[paidTableId]
          return next
        })
      }
      showNotice(`Order #${orderId} marked PAID via ${method}${customerEmail ? ` · receipt to ${customerEmail}` : ''}`)
      return true
    } catch (err) {
      showNotice(`Payment Error: ${getErrorMessage(err, 'Payment failed')}`)
      if (isConflictError(err)) loadData()
      return false
    }
  }

  async function handleCancelOrder(order: UnpaidOrder) {
    if (!window.confirm(`Cancel order #${order.orderId} for Table ${order.tableNumber}? This cannot be undone.`)) {
      return
    }
    try {
      const result = await cancelOrder(order.orderId)
      setUnpaidOrders(result.unpaidOrders)
      setTables(result.tables)
      showNotice(`Order #${order.orderId} cancelled`)
    } catch (err) {
      showNotice(`Cancel Error: ${getErrorMessage(err, 'Cancel failed')}`)
      if (isConflictError(err)) loadData()
    }
  }

  async function handleReset() {
    try {
      setLoading(true)
      const result = await resetPosData()
      setTables(result.tables)
      setReservations(result.reservations)
      setUnpaidOrders(result.unpaidOrders)
      setSelectedTableId(null)
      setDishes(await getPublicMenu())
      showNotice('POS data synchronized with server')
    } catch (err) {
      showNotice(`Error: ${getErrorMessage(err, 'Sync failed')}`)
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="page pos-page">
      {/* Top Header */}
      <div className="pos-top-bar">
        <div>
          <span className="eyebrow">FRONT OF HOUSE | CASHIER TERMINAL</span>
          <h1>Cashier POS</h1>
          <p className="page-desc">
            Pick a table, add dishes, send them to the kitchen and collect payment.
          </p>
        </div>

        <div className="top-bar-actions">
          {error ? (
            <span className="error-indicator">
              <span className="error-dot" /> Disconnected
            </span>
          ) : (
            <span className="live-indicator">
              <span className="pulse-dot" /> Live Data
            </span>
          )}
          {actionNotice && <span className="pos-notice-toast">{actionNotice}</span>}
          <button
            type="button"
            className="btn-ghost-sm"
            onClick={handleReset}
            disabled={loading}
          >
            {loading ? 'Syncing...' : 'Sync Data'}
          </button>
        </div>
      </div>

      {/* Error state display if backend call fails */}
      {error ? (
        <div className="dash-error-panel" role="alert">
          <div className="dash-error-header">
            <span className="badge-pill-danger">Service Unavailable</span>
            <h3>Unable to Load POS & Floor Data</h3>
          </div>
          <p className="dash-error-message">
            <strong>Error details:</strong> {error}
          </p>
          <p className="dash-error-help">
            The frontend could not retrieve floor tables or open orders from <code>/api/pos/*</code>. Please make sure the Spring Boot server is started on <code>http://localhost:8080</code> and connected to the database.
          </p>
          <button
            type="button"
            className="primary-button"
            onClick={loadData}
            disabled={loading}
          >
            {loading ? 'Connecting...' : 'Retry Connection'}
          </button>
        </div>
      ) : (
        /* Main POS Layout: Left is the working view, Right is the order for the selected table */
        <div className="pos-main-layout">
          <section className="pos-work-col">
            <nav className="pos-view-tabs" aria-label="POS views">
              {([
                ['TABLES', 'Tables'],
                ['MENU', 'Menu'],
                ['UNPAID', `Unpaid (${unpaidOrders.length})`],
                ['RESERVATIONS', 'Reservations'],
              ] as Array<[View, string]>).map(([id, label]) => (
                <button
                  key={id}
                  type="button"
                  className={view === id ? 'active' : ''}
                  onClick={() => setView(id)}
                >
                  {label}
                </button>
              ))}
            </nav>

            {view === 'TABLES' && (
              <FloorPlanGrid
                tables={tables}
                selectedTableId={selectedTableId}
                onSelectTable={handleSelectTable}
              />
            )}
            {view === 'MENU' && (
              <MenuGrid
                dishes={dishes}
                onAdd={handleAddDish}
                disabled={!selectedTable || selectedTable.status === 'OUT_OF_SERVICE'}
              />
            )}
            {view === 'UNPAID' && (
              <UnpaidQueue
                orders={unpaidOrders}
                onOpenPayment={order => setActivePaymentOrder(order)}
                onCancel={handleCancelOrder}
              />
            )}
            {view === 'RESERVATIONS' && (
              <ReservationsSidebar reservations={reservations} onSeat={handleSeatReservation} />
            )}
          </section>

          <aside className="pos-order-col">
            <OrderPanel
              table={selectedTable}
              order={selectedOrder}
              cart={cart}
              guests={guests}
              sending={sending}
              onGuestsChange={value => selectedTableId && setGuestCounts(prev => ({ ...prev, [selectedTableId]: value }))}
              onQuantityChange={handleQuantityChange}
              onSend={handleSendOrder}
              onPay={() => setActivePaymentOrder(selectedOrder)}
              onCancel={() => selectedOrder && handleCancelOrder(selectedOrder)}
              onChangeStatus={status => selectedTableId && handleChangeTableStatus(selectedTableId, status)}
              onAddDishes={() => setView('MENU')}
            />
          </aside>
        </div>
      )}

      {/* Payment Processing Modal */}
      {activePaymentOrder && (
        <PaymentModal
          order={activePaymentOrder}
          onClose={() => setActivePaymentOrder(null)}
          onConfirmPayment={handleConfirmPayment}
        />
      )}
    </div>
  )
}
