import { api } from '../api'
import {
  initialDailyRevenue,
  initialBestSellers,
  initialLowStockList,
  initialMenuItemRatings,
  type DailyRevenueRecord,
  type BestSellerItem,
  type LowStockItem,
  type MenuItemRating,
} from './mockData'

const LOW_STOCK_KEY = 'hb_mock_low_stock'

export async function getRevenueData(days = 7): Promise<DailyRevenueRecord[]> {
  try {
    const data = await api<DailyRevenueRecord[]>(`/dashboard/revenue?days=${days}`)
    if (Array.isArray(data) && data.length > 0) {
      return data
    }
  } catch (err) {
    console.warn('Backend API unavailable, using fallback revenue data:', err)
  }
  return initialDailyRevenue.slice(-days)
}

export async function getBestSellers(limit = 5): Promise<BestSellerItem[]> {
  try {
    const data = await api<BestSellerItem[]>(`/dashboard/bestsellers?limit=${limit}`)
    if (Array.isArray(data) && data.length > 0) {
      return data
    }
  } catch (err) {
    console.warn('Backend API unavailable, using fallback bestsellers data:', err)
  }
  return [...initialBestSellers].sort((a, b) => b.unitsSold - a.unitsSold)
}

export async function getMenuItemRatings(): Promise<MenuItemRating[]> {
  try {
    const data = await api<MenuItemRating[]>(`/dashboard/ratings`)
    if (Array.isArray(data) && data.length > 0) {
      return data
    }
  } catch (err) {
    console.warn('Backend API unavailable, using fallback ratings data:', err)
  }
  return [...initialMenuItemRatings].sort((a, b) => b.avgRating - a.avgRating)
}

export async function getLowStockItems(): Promise<LowStockItem[]> {
  try {
    const data = await api<LowStockItem[]>('/inventory/items')
    if (Array.isArray(data) && data.length > 0) {
      return data
    }
  } catch (err) {
    console.warn('Backend API unavailable, using fallback inventory data:', err)
  }

  const cached = localStorage.getItem(LOW_STOCK_KEY)
  if (cached) {
    try {
      return JSON.parse(cached)
    } catch {
      // fallback
    }
  }
  return initialLowStockList
}

export async function restockItem(itemId: string, amount: number): Promise<LowStockItem[]> {
  try {
    const data = await api<LowStockItem[]>(`/inventory/items/${itemId}/restock`, {
      method: 'POST',
      body: JSON.stringify({ amount }),
    })
    if (Array.isArray(data) && data.length > 0) {
      return data
    }
  } catch (err) {
    console.warn('Backend API restock unavailable, using local update:', err)
  }

  const current = await getLowStockItems()
  const updated = current.map(item =>
    item.id === itemId
      ? {
          ...item,
          stockQuantity: item.stockQuantity + amount,
          lastRestocked: new Date().toISOString().split('T')[0],
        }
      : item,
  )
  localStorage.setItem(LOW_STOCK_KEY, JSON.stringify(updated))
  return updated
}

export async function resetLowStock(): Promise<LowStockItem[]> {
  localStorage.removeItem(LOW_STOCK_KEY)
  try {
    const data = await api<LowStockItem[]>('/inventory/items')
    if (Array.isArray(data) && data.length > 0) {
      return data
    }
  } catch (err) {
    // fallback
  }
  return initialLowStockList
}
