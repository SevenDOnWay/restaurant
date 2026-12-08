import { api } from '../api'
import type {
  RestaurantTable,
  ReservationItem,
  UnpaidOrder,
  TableStatus,
  PaymentMethod,
} from '../types/restaurant'

export async function getTables(): Promise<RestaurantTable[]> {
  return await api<RestaurantTable[]>('/pos/tables')
}

export async function updateTableStatus(
  tableId: string,
  status: TableStatus,
): Promise<RestaurantTable[]> {
  return await api<RestaurantTable[]>(`/pos/tables/${tableId}/status`, {
    method: 'PATCH',
    body: JSON.stringify({ status }),
  })
}

export async function getReservations(): Promise<ReservationItem[]> {
  return await api<ReservationItem[]>('/pos/reservations')
}

export async function seatReservation(
  reservationId: string,
  tableNumber: string,
): Promise<{
  reservations: ReservationItem[]
  tables: RestaurantTable[]
}> {
  return await api<{
    reservations: ReservationItem[]
    tables: RestaurantTable[]
  }>(`/pos/reservations/${reservationId}/seat`, {
    method: 'POST',
    body: JSON.stringify({ tableNumber }),
  })
}

export async function getUnpaidOrders(): Promise<UnpaidOrder[]> {
  return await api<UnpaidOrder[]>('/pos/orders/unpaid')
}

export async function createOrder(
  tableId: string,
  guestCount: number,
  items: Array<{ menuItemId: number; quantity: number }>,
): Promise<{ orderId: string; tables: RestaurantTable[]; unpaidOrders: UnpaidOrder[] }> {
  return await api<{ orderId: string; tables: RestaurantTable[]; unpaidOrders: UnpaidOrder[] }>(
    '/pos/orders',
    {
      method: 'POST',
      body: JSON.stringify({ tableId: Number(tableId), guestCount, items }),
    },
  )
}

export async function payOrder(
  orderId: string,
  paymentMethod: PaymentMethod,
  amountReceived?: number,
  customerEmail?: string,
): Promise<{ unpaidOrders: UnpaidOrder[]; tables: RestaurantTable[] }> {
  return await api<{ unpaidOrders: UnpaidOrder[]; tables: RestaurantTable[] }>(
    `/pos/orders/${orderId}/pay`,
    {
      method: 'POST',
      body: JSON.stringify({ paymentMethod, amountReceived, customerEmail }),
    },
  )
}

export async function cancelOrder(
  orderId: string,
): Promise<{ unpaidOrders: UnpaidOrder[]; tables: RestaurantTable[] }> {
  return await api<{ unpaidOrders: UnpaidOrder[]; tables: RestaurantTable[] }>(
    `/pos/orders/${orderId}/cancel`,
    { method: 'POST' },
  )
}

export async function resetPosData(): Promise<{
  tables: RestaurantTable[]
  reservations: ReservationItem[]
  unpaidOrders: UnpaidOrder[]
}> {
  const [tables, reservations, unpaidOrders] = await Promise.all([
    getTables(),
    getReservations(),
    getUnpaidOrders(),
  ])
  return { tables, reservations, unpaidOrders }
}
