import { useState, useEffect } from 'react'
import RevenueChart from '../components/dashboard/RevenueChart'
import BestSellersList from '../components/dashboard/BestSellersList'
import LowStockAlerts from '../components/dashboard/LowStockAlerts'
import RatingCards from '../components/dashboard/RatingCards'
import '../styles/admin.css'
import {
  getRevenueData,
  getBestSellers,
  getLowStockItems,
  getMenuItemRatings,
  restockItem,
  resetLowStock,
} from '../services/dashboardService'
import type {
  DailyRevenueRecord,
  BestSellerItem,
  LowStockItem,
  MenuItemRating,
} from '../services/mockData'

export default function AdminDashboard() {
  const [revenue, setRevenue] = useState<DailyRevenueRecord[]>([])
  const [bestSellers, setBestSellers] = useState<BestSellerItem[]>([])
  const [lowStock, setLowStock] = useState<LowStockItem[]>([])
  const [ratings, setRatings] = useState<MenuItemRating[]>([])
  const [lastRefreshed, setLastRefreshed] = useState<string>('')

  function refreshAll() {
    setRevenue(getRevenueData(7))
    setBestSellers(getBestSellers())
    setLowStock(getLowStockItems())
    setRatings(getMenuItemRatings())
    setLastRefreshed(new Date().toLocaleTimeString())
  }

  useEffect(() => {
    refreshAll()
  }, [])

  function handleRestock(id: string, amount: number) {
    const updated = restockItem(id, amount)
    setLowStock(updated)
  }

  function handleResetLowStock() {
    const reset = resetLowStock()
    setLowStock(reset)
  }

  return (
    <div className="page admin-dashboard-page">
      {/* Header Bar */}
      <div className="dashboard-top-bar">
        <div>
          <span className="eyebrow">EXECUTIVE METRICS | STORE #01</span>
          <h1>Admin / Manager Dashboard</h1>
          <p className="page-desc">
            Real-time performance analytics across sales, inventory thresholds, and customer satisfaction.
          </p>
        </div>

        <div className="top-bar-actions">
          <span className="live-indicator">
            <span className="pulse-dot" /> Live Data
          </span>
          <span className="last-sync">Updated {lastRefreshed}</span>
          <button type="button" className="refresh-btn" onClick={refreshAll}>
            Refresh Data
          </button>
        </div>
      </div>

      {/* Row 1: Revenue by Day & Payment Method (payments) */}
      <section className="dash-section">
        <RevenueChart data={revenue} />
      </section>

      {/* Row 2: Best Sellers (order_items) & Low Stock Alerts (stock_quantity < reorder_level) */}
      <section className="dash-two-col">
        <BestSellersList items={bestSellers} />
        <LowStockAlerts
          items={lowStock}
          onRestock={handleRestock}
          onReset={handleResetLowStock}
        />
      </section>

      {/* Row 3: Menu Item Ratings (v_menu_item_ratings) */}
      <section className="dash-section">
        <RatingCards ratings={ratings} />
      </section>
    </div>
  )
}
