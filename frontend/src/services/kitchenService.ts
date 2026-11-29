import {
  initialKitchenTickets,
  type KitchenTicket,
  type KitchenLineItem,
  type KitchenItemStatus,
} from './mockData'

const KITCHEN_KEY = 'hb_mock_kitchen_tickets'

export function getKitchenTickets(): KitchenTicket[] {
  const cached = localStorage.getItem(KITCHEN_KEY)
  if (cached) {
    try {
      return JSON.parse(cached)
    } catch {
      // fallback
    }
  }
  return initialKitchenTickets
}

export function saveKitchenTickets(tickets: KitchenTicket[]): void {
  localStorage.setItem(KITCHEN_KEY, JSON.stringify(tickets))
}

export function advanceLineItemStatus(ticketId: string, itemId: string): KitchenTicket[] {
  const tickets = getKitchenTickets()
  const nextStatusMap: Record<KitchenItemStatus, KitchenItemStatus> = {
    QUEUED: 'COOKING',
    COOKING: 'READY',
    READY: 'READY',
  }

  const updated = tickets.map(t => {
    if (t.ticketId !== ticketId) return t
    const updatedItems = t.items.map(item => {
      if (item.id !== itemId) return item
      const nextStatus = nextStatusMap[item.status]
      return {
        ...item,
        status: nextStatus,
        startedAt: nextStatus === 'COOKING' ? new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : item.startedAt,
      }
    })
    return { ...t, items: updatedItems }
  })

  saveKitchenTickets(updated)
  return updated
}

export function bumpEntireTicket(ticketId: string): KitchenTicket[] {
  const tickets = getKitchenTickets()
  const updated = tickets.map(t => {
    if (t.ticketId !== ticketId) return t
    const readyItems = t.items.map(item => ({ ...item, status: 'READY' as const }))
    return { ...t, items: readyItems }
  })
  saveKitchenTickets(updated)
  return updated
}

export function simulateIncomingTicket(): { newTicket: KitchenTicket; allTickets: KitchenTicket[] } {
  const tickets = getKitchenTickets()
  const newNum = Math.floor(200 + Math.random() * 800)
  const tables = ['T02', 'T05', 'T07', 'T11', 'Bar-1']
  const randomTable = tables[Math.floor(Math.random() * tables.length)]

  const sampleItems: Array<Omit<KitchenLineItem, 'id'>> = [
    { dishName: 'Classic Cheeseburger', quantity: 2, modifiers: 'Extra cheese, no onions', status: 'QUEUED' },
    { dishName: 'Crispy Fried Chicken (2 pcs)', quantity: 1, modifiers: 'Extra spicy crunch', status: 'QUEUED' },
    { dishName: 'Golden Truffle French Fries', quantity: 2, modifiers: 'Sauce on side', status: 'QUEUED' },
    { dishName: 'Double Bacon Burger', quantity: 1, modifiers: 'Well done patty', status: 'QUEUED' },
  ]

  const pickedCount = 1 + Math.floor(Math.random() * 3)
  const picked = sampleItems.slice(0, pickedCount).map((it, idx) => ({
    ...it,
    id: `ki-sim-${Date.now()}-${idx}`,
  }))

  const newTicket: KitchenTicket = {
    ticketId: `K-${newNum}`,
    orderId: `ord-${Math.floor(100 + Math.random() * 900)}`,
    tableNumber: randomTable,
    orderType: Math.random() > 0.3 ? 'DINE_IN' : 'TAKEAWAY',
    createdAt: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
    elapsedMinutes: 0,
    urgency: 'NORMAL',
    serverName: 'Jenny',
    items: picked,
  }

  const allTickets = [newTicket, ...tickets]
  saveKitchenTickets(allTickets)
  return { newTicket, allTickets }
}

export function createKitchenTicketFromOrder(order: {
  orderCode: string
  orderType: string
  tableNumber?: string
  customerName?: string
  items: Array<{ name: string; quantity: number; note?: string }>
}): KitchenTicket {
  const tickets = getKitchenTickets()
  const codeParts = order.orderCode.split('-')
  const ticketId = 'K-' + (codeParts.length > 1 ? codeParts[codeParts.length - 1] : String(Math.floor(100 + Math.random() * 900)))

  const newTicket: KitchenTicket = {
    ticketId,
    orderId: order.orderCode,
    tableNumber: order.tableNumber || (order.orderType === 'DELIVERY' ? '🛵 Delivery' : '🛍️ Takeaway'),
    orderType: order.orderType === 'DINE_IN' ? 'DINE_IN' : 'TAKEAWAY',
    createdAt: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
    elapsedMinutes: 0,
    urgency: 'NORMAL',
    serverName: order.customerName || 'Online Order',
    items: order.items.map((it, idx) => ({
      id: `ki-${order.orderCode}-${idx}-${Date.now()}`,
      dishName: it.name,
      quantity: it.quantity,
      modifiers: it.note || '',
      status: 'QUEUED',
    })),
  }

  const allTickets = [newTicket, ...tickets]
  saveKitchenTickets(allTickets)
  return newTicket
}

export function resetKitchenData(): KitchenTicket[] {
  localStorage.removeItem(KITCHEN_KEY)
  return initialKitchenTickets
}
