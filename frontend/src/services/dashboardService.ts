import { api } from '../api'
import type {
  DailyRevenueRecord,
  BestSellerItem,
  LowStockItem,
  MenuItemRating,
} from '../types/restaurant'

export async function getRevenueData(days = 7): Promise<DailyRevenueRecord[]> {
  return await api<DailyRevenueRecord[]>(`/dashboard/revenue?days=${days}`)
}

export async function getBestSellers(limit = 5): Promise<BestSellerItem[]> {
  return await api<BestSellerItem[]>(`/dashboard/bestsellers?limit=${limit}`)
}

export async function getMenuItemRatings(): Promise<MenuItemRating[]> {
  return await api<MenuItemRating[]>(`/dashboard/ratings`)
}

export async function getLowStockItems(): Promise<LowStockItem[]> {
  return await api<LowStockItem[]>('/inventory/items')
}

export async function restockItem(itemId: string, amount: number): Promise<LowStockItem[]> {
  return await api<LowStockItem[]>(`/inventory/items/${itemId}/restock`, {
    method: 'POST',
    body: JSON.stringify({ amount }),
  })
}

export async function resetLowStock(): Promise<LowStockItem[]> {
  return await api<LowStockItem[]>('/inventory/items')
}
