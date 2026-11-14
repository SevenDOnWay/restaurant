import { useState, useEffect } from 'react'
import { Link } from 'react-router-dom'
import RevenueChart from '../components/dashboard/RevenueChart'
import BestSellersList from '../components/dashboard/BestSellersList'
import RatingCards from '../components/dashboard/RatingCards'
import '../styles/admin.css'
import {
  getRevenueData,
  getBestSellers,
  getMenuItemRatings,
} from '../services/dashboardService'
import type {
  DailyRevenueRecord,
  BestSellerItem,
  MenuItemRating,
} from '../services/mockData'

export default function AdminDashboard() {
  const [revenue, setRevenue] = useState<DailyRevenueRecord[]>([])
  const [bestSellers, setBestSellers] = useState<BestSellerItem[]>([])
  const [ratings, setRatings] = useState<MenuItemRating[]>([])
  const [lastRefreshed, setLastRefreshed] = useState<string>('')
  const [isRefreshing, setIsRefreshing] = useState<boolean>(false)

  async function refreshAll() {
    setIsRefreshing(true)
    try {
      const [revData, bestData, ratingData] = await Promise.all([
        getRevenueData(7),
        getBestSellers(5),
        getMenuItemRatings(),
      ])
      setRevenue(revData)
      setBestSellers(bestData)
      setRatings(ratingData)
      setLastRefreshed(new Date().toLocaleTimeString())
    } catch (err) {
      console.error('Failed to load dashboard data:', err)
    } finally {
      setIsRefreshing(false)
    }
  }

  useEffect(() => {
    refreshAll()
  }, [])

  return (
    <div className="page admin-dashboard-page">
      {/* Header Bar */}
      <div className="dashboard-top-bar">
        <div>
          <span className="eyebrow">EXECUTIVE METRICS | STORE #01</span>
          <h1>Admin / Manager Dashboard</h1>
          <p className="page-desc">
            Real-time performance analytics across sales, customer satisfaction, and menu rankings.
          </p>
        </div>

        <div className="top-bar-actions">
          <span className="live-indicator">
            <span className="pulse-dot" /> Live Data
          </span>
          <span className="last-sync">Updated {lastRefreshed}</span>
          <Link to="/inventory" className="secondary-button">
            Stock Inventory
          </Link>
          <button 
            type="button" 
            className="refresh-btn" 
            onClick={refreshAll}
            disabled={isRefreshing}
          >
            {isRefreshing ? 'Refreshing...' : 'Refresh Data'}
          </button>
        </div>
      </div>

      {/* Row 1: Revenue by Day & Payment Method (payments) */}
      <section className="dash-section">
        <RevenueChart data={revenue} />
      </section>

      {/* Row 2: Best Sellers (order_items) & Menu Item Ratings (v_menu_item_ratings) */}
      <section className="dash-two-col">
        <BestSellersList items={bestSellers} />
        <RatingCards ratings={ratings} />
      </section>
    </div>
  )
}
