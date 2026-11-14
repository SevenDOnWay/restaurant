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

export function getRevenueData(days = 7): DailyRevenueRecord[] {
  return initialDailyRevenue.slice(-days)
}

export function getBestSellers(): BestSellerItem[] {
  return [...initialBestSellers].sort((a, b) => b.unitsSold - a.unitsSold)
}

export function getLowStockItems(): LowStockItem[] {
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

export function restockItem(itemId: string, amount: number): LowStockItem[] {
  const current = getLowStockItems()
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

export function resetLowStock(): LowStockItem[] {
  localStorage.removeItem(LOW_STOCK_KEY)
  return initialLowStockList
}

export function getMenuItemRatings(): MenuItemRating[] {
  return [...initialMenuItemRatings].sort((a, b) => b.avgRating - a.avgRating)
}
