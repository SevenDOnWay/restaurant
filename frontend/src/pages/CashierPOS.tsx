import { useState, useEffect } from 'react'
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

  function loadData() {
    setTables(getTables())
    setReservations(getReservations())
    setUnpaidOrders(getUnpaidOrders())
  }

  useEffect(() => {
    loadData()
  }, [])

  function showNotice(text: string) {
    setActionNotice(text)
    setTimeout(() => setActionNotice(null), 3000)
  }

  function handleSelectTable(table: RestaurantTable) {
    setSelectedTableId(prev => (prev === table.id ? null : table.id))
  }

  function handleChangeTableStatus(tableId: string, status: TableStatus) {
    const updated = updateTableStatus(tableId, status)
    setTables(updated)
    showNotice(`Table status updated to ${status}`)
  }

  function handleSeatReservation(resId: string, tableNumber: string) {
    const result = seatReservation(resId, tableNumber)
    setReservations(result.reservations)
    setTables(result.tables)
    showNotice(`Guest seated at Table ${tableNumber}`)
  }

  function handleConfirmPayment(orderId: string, method: PaymentMethod) {
    const result = payOrder(orderId, method)
    setUnpaidOrders(result.unpaidOrders)
    setTables(result.tables)
    showNotice(`Order #${orderId} marked PAID via ${method}`)
  }

  function handleReset() {
    const result = resetPosData()
    setTables(result.tables)
    setReservations(result.reservations)
    setUnpaidOrders(result.unpaidOrders)
    setSelectedTableId(null)
    showNotice('POS data reset to initial demo state')
  }

  return (
    <div className="page pos-page">
      {/* Top Header */}
      <div className="pos-top-bar">
        <div>
          <span className="eyebrow">FRONT OF HOUSE • CASHIER TERMINAL</span>
          <h1>Cashier POS & Floor Management</h1>
          <p className="page-desc">
            Monitor table turn, check in reservations, and collect payments on open checks.
          </p>
        </div>

        <div className="top-bar-actions">
          {actionNotice && <span className="pos-notice-toast">✓ {actionNotice}</span>}
          <button type="button" className="btn-ghost-sm" onClick={handleReset}>
            Reset Demo State
          </button>
        </div>
      </div>

      {/* Main POS Layout: Left is Floor Plan, Right is Reservations & Unpaid Queue */}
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
