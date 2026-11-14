import {
  initialTables,
  initialReservations,
  initialUnpaidOrders,
  type RestaurantTable,
  type ReservationItem,
  type UnpaidOrder,
  type TableStatus,
  type PaymentMethod,
} from './mockData'

const TABLES_KEY = 'hb_mock_tables'
const RESERVATIONS_KEY = 'hb_mock_reservations'
const UNPAID_KEY = 'hb_mock_unpaid_orders'

export function getTables(): RestaurantTable[] {
  const cached = localStorage.getItem(TABLES_KEY)
  if (cached) {
    try {
      return JSON.parse(cached)
    } catch {
      // fallback
    }
  }
  return initialTables
}

export function updateTableStatus(tableId: string, status: TableStatus): RestaurantTable[] {
  const tables = getTables().map(t => (t.id === tableId ? { ...t, status } : t))
  localStorage.setItem(TABLES_KEY, JSON.stringify(tables))
  return tables
}

export function getReservations(): ReservationItem[] {
  const cached = localStorage.getItem(RESERVATIONS_KEY)
  if (cached) {
    try {
      return JSON.parse(cached)
    } catch {
      // fallback
    }
  }
  return initialReservations
}

export function seatReservation(reservationId: string, tableNumber: string): {
  reservations: ReservationItem[]
  tables: RestaurantTable[]
} {
  const reservations = getReservations().map(r =>
    r.id === reservationId ? { ...r, status: 'SEATED' as const, tableNumber } : r,
  )
  localStorage.setItem(RESERVATIONS_KEY, JSON.stringify(reservations))

  const tables = getTables().map(t =>
    t.tableNumber === tableNumber
      ? {
          ...t,
          status: 'OCCUPIED' as const,
          seatedAt: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
        }
      : t,
  )
  localStorage.setItem(TABLES_KEY, JSON.stringify(tables))

  return { reservations, tables }
}

export function getUnpaidOrders(): UnpaidOrder[] {
  const cached = localStorage.getItem(UNPAID_KEY)
  if (cached) {
    try {
      return JSON.parse(cached)
    } catch {
      // fallback
    }
  }
  return initialUnpaidOrders
}

export function payOrder(
  orderId: string,
  _paymentMethod: PaymentMethod,
): { unpaidOrders: UnpaidOrder[]; tables: RestaurantTable[] } {
  const unpaid = getUnpaidOrders().filter(o => o.orderId !== orderId)
  localStorage.setItem(UNPAID_KEY, JSON.stringify(unpaid))

  // Find table and set it back to AVAILABLE
  const targetOrder = getUnpaidOrders().find(o => o.orderId === orderId)
  let tables = getTables()
  if (targetOrder) {
    tables = tables.map(t =>
      t.tableNumber === targetOrder.tableNumber
        ? { ...t, status: 'AVAILABLE' as const, currentOrderTotal: undefined, unpaidOrderId: undefined }
        : t,
    )
    localStorage.setItem(TABLES_KEY, JSON.stringify(tables))
  }

  return { unpaidOrders: unpaid, tables }
}

export function resetPosData(): {
  tables: RestaurantTable[]
  reservations: ReservationItem[]
  unpaidOrders: UnpaidOrder[]
} {
  localStorage.removeItem(TABLES_KEY)
  localStorage.removeItem(RESERVATIONS_KEY)
  localStorage.removeItem(UNPAID_KEY)
  return {
    tables: initialTables,
    reservations: initialReservations,
    unpaidOrders: initialUnpaidOrders,
  }
}
