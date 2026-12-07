    // Shared frontend domain types matching backend API DTOs

    export type PaymentMethod = 'CASH' | 'CARD' | 'BANK_TRANSFER' | 'E_WALLET'

    export type DailyRevenueRecord = {
      date: string
      totalRevenue: number
      orderCount: number
      byMethod: Record<PaymentMethod, number>
    }

    export type BestSellerItem = {
      id: string
      name: string
      category: string
      image: string
      price: number
      unitsSold: number
      totalRevenue: number
    }

    export type LowStockItem = {
      id: string
      itemName: string
      category: string
      stockQuantity: number
      reorderLevel: number
      unit: string
      supplier: string
      lastRestocked: string
    }

    export type MenuItemRating = {
      menuItemId: string
      dishName: string
      category: string
      image: string
      price: string
      avgRating: number
      totalReviews: number
      fiveStarPercent: number
      tags: string[]
    }

    export type TableStatus = 'AVAILABLE' | 'OCCUPIED' | 'RESERVED' | 'OUT_OF_SERVICE'

    export type RestaurantTable = {
      id: string
      tableNumber: string
      capacity: number
      zone: 'Indoor Main' | 'Terrace' | 'VIP Room'
      status: TableStatus
      currentGuests?: number
      seatedAt?: string // ISO or time string
      currentOrderTotal?: number
      unpaidOrderId?: string
    }

    export type ReservationItem = {
      id: string
      customerName: string
      phone: string
      time: string
      date: string
      guests: number
      zone: string
      tableNumber?: string
      status: 'CONFIRMED' | 'SEATED' | 'CANCELLED'
    }

    export type UnpaidOrder = {
      orderId: string
      tableNumber: string
      openedAt: string
      items: Array<{ name: string; quantity: number; price: number }>
      subtotal: number
      tax: number
      total: number
      waiterName: string
      status: string
      /** False once the kitchen has started the order. */
      cancellable: boolean
    }

    export type KitchenItemStatus = 'QUEUED' | 'COOKING' | 'READY'

    export type KitchenLineItem = {
      id: string
      dishName: string
      quantity: number
      modifiers?: string
      status: KitchenItemStatus
      startedAt?: string
    }

    export type KitchenTicket = {
      ticketId: string
      orderId: string
      orderCode?: string
      tableNumber: string
      orderType: 'DINE_IN' | 'TAKEAWAY' | 'DELIVERY'
      createdAt: string // e.g. "12:15"
      elapsedMinutes: number
      urgency: 'NORMAL' | 'WARN' | 'RUSH'
      serverName: string
      note?: string | null
      deliveryAddress?: string | null
      items: KitchenLineItem[]
    }