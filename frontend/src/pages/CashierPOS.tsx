import { useState, useEffect, useCallback } from 'react'
import { getErrorMessage, isConflictError } from '../api'
import FloorPlanGrid from '../components/pos/FloorPlanGrid'
import ReservationsSidebar from '../components/pos/ReservationsSidebar'
import UnpaidQueue from '../components/pos/UnpaidQueue'
import PaymentModal from '../components/pos/PaymentModal'
import '../styles/pos.css'
import {
  getTables,
  updateTableStatus,
  getReservations,
  seatReservation,
  getUnpaidOrders,
  payOrder,
  resetPosData,
} from '../services/posService'
import type {
  RestaurantTable,
  ReservationItem,
  UnpaidOrder,
  TableStatus,
  PaymentMethod,
} from '../services/mockData'

export default function CashierPOS() {
  const [tables, setTables] = useState<RestaurantTable[]>([])
  const [reservations, setReservations] = useState<ReservationItem[]>([])
  const [unpaidOrders, setUnpaidOrders] = useState<UnpaidOrder[]>([])
  const [selectedTableId, setSelectedTableId] = useState<string | null>(null)
  const [activePaymentOrder, setActivePaymentOrder] = useState<UnpaidOrder | null>(null)
  const [actionNotice, setActionNotice] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const loadData = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [tData, rData, uData] = await Promise.all([
        getTables(),
        getReservations(),
        getUnpaidOrders(),
      ])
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

  async function handleConfirmPayment(orderId: string, method: PaymentMethod) {
    try {
      const result = await payOrder(orderId, method)
      setUnpaidOrders(result.unpaidOrders)
      setTables(result.tables)
      setActivePaymentOrder(null)
      showNotice(`Order #${orderId} marked PAID via ${method}`)
    } catch (err) {
      showNotice(`Payment Error: ${getErrorMessage(err, 'Payment failed')}`)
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
          <h1>Cashier POS & Floor Management</h1>
          <p className="page-desc">
            Monitor table turn, check in reservations, and collect payments on open checks.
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
        /* Main POS Layout: Left is Floor Plan, Right is Reservations & Unpaid Queue */
        <div className="pos-main-layout">
          {/* Floor Plan Section */}
          <section className="pos-floorplan-col">
            <FloorPlanGrid
              tables={tables}
              selectedTableId={selectedTableId}
              onSelectTable={handleSelectTable}
              onChangeStatus={handleChangeTableStatus}
            />
          </section>

          {/* Side panels */}
          <aside className="pos-sidebar-col">
            <UnpaidQueue
              orders={unpaidOrders}
              onOpenPayment={order => setActivePaymentOrder(order)}
            />

            <ReservationsSidebar
              reservations={reservations}
              onSeat={handleSeatReservation}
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
