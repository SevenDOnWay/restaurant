import { useState } from 'react'
import type { DailyRevenueRecord, PaymentMethod } from '../../services/mockData'

type Props = {
  data: DailyRevenueRecord[]
}

const METHOD_LABELS: Record<PaymentMethod, { label: string; color: string; icon: string }> = {
  CARD: { label: 'Card / POS', color: '#2563eb', icon: '💳' },
  CASH: { label: 'Cash', color: '#16a34a', icon: '💵' },
  BANK_TRANSFER: { label: 'Bank QR', color: '#d97706', icon: '📱' },
  E_WALLET: { label: 'E-Wallet', color: '#9333ea', icon: '⚡' },
}

export default function RevenueChart({ data }: Props) {
  const [filterDays, setFilterDays] = useState<number>(7)

  const displayed = data.slice(-filterDays)
  const maxRevenue = Math.max(...displayed.map(d => d.totalRevenue), 1)

  const totalPeriodRevenue = displayed.reduce((sum, d) => sum + d.totalRevenue, 0)
  const totalOrders = displayed.reduce((sum, d) => sum + d.orderCount, 0)
  const avgOrderValue = totalOrders > 0 ? Math.round(totalPeriodRevenue / totalOrders) : 0

  // Payment method totals across displayed period
  const methodTotals: Record<PaymentMethod, number> = {
    CARD: displayed.reduce((sum, d) => sum + d.byMethod.CARD, 0),
    CASH: displayed.reduce((sum, d) => sum + d.byMethod.CASH, 0),
    BANK_TRANSFER: displayed.reduce((sum, d) => sum + d.byMethod.BANK_TRANSFER, 0),
    E_WALLET: displayed.reduce((sum, d) => sum + d.byMethod.E_WALLET, 0),
  }

  const formatVnd = (val: number) => `${(val / 1000000).toFixed(1)}M ₫`
  const formatExactVnd = (val: number) => `${val.toLocaleString('vi-VN')}₫`

  return (
    <div className="dash-card">
      <div className="dash-card-header">
        <div>
          <h3>Revenue & Payments Breakdown</h3>
          <p className="card-subtitle">Daily sales tracked by payment channels (payments table)</p>
        </div>
        <div className="dash-pill-group">
          {[3, 7].map(days => (
            <button
              key={days}
              type="button"
              className={`dash-pill-btn ${filterDays === days ? 'active' : ''}`}
              onClick={() => setFilterDays(days)}
            >
              Last {days} Days
            </button>
          ))}
        </div>
      </div>

      {/* Highlights Strip */}
      <div className="dash-mini-stats">
        <div className="mini-stat">
          <span className="mini-stat-label">Total Revenue</span>
          <strong className="mini-stat-val text-tomato">{formatExactVnd(totalPeriodRevenue)}</strong>
        </div>
        <div className="mini-stat">
          <span className="mini-stat-label">Total Completed Orders</span>
          <strong className="mini-stat-val">{totalOrders.toLocaleString()}</strong>
        </div>
        <div className="mini-stat">
          <span className="mini-stat-label">Average Order Value (AOV)</span>
          <strong className="mini-stat-val text-basil">{formatExactVnd(avgOrderValue)}</strong>
        </div>
      </div>

      {/* Bar Chart Visualizer */}
      <div className="chart-container">
        <div className="bar-chart">
          {displayed.map(day => {
            const heightPercent = Math.round((day.totalRevenue / maxRevenue) * 100)
            const dateObj = new Date(day.date)
            const dayLabel = dateObj.toLocaleDateString('en-US', { weekday: 'short', month: 'numeric', day: 'numeric' })

            return (
              <div key={day.date} className="chart-col">
                <div className="bar-tooltip">
                  <strong>{dayLabel}</strong>
                  <div>Total: {formatExactVnd(day.totalRevenue)}</div>
                  <div className="tooltip-sub">{day.orderCount} orders</div>
                </div>
                <div className="bar-track">
                  <div
                    className="bar-fill"
                    style={{ height: `${heightPercent}%` }}
                  >
                    {/* Segmented stack by payment method */}
                    <div
                      className="bar-segment card-bg"
                      style={{ height: `${(day.byMethod.CARD / day.totalRevenue) * 100}%` }}
                    />
                    <div
                      className="bar-segment cash-bg"
                      style={{ height: `${(day.byMethod.CASH / day.totalRevenue) * 100}%` }}
                    />
                    <div
                      className="bar-segment qr-bg"
                      style={{ height: `${(day.byMethod.BANK_TRANSFER / day.totalRevenue) * 100}%` }}
                    />
                    <div
                      className="bar-segment ewallet-bg"
                      style={{ height: `${(day.byMethod.E_WALLET / day.totalRevenue) * 100}%` }}
                    />
                  </div>
                </div>
                <span className="chart-x-label">{dayLabel}</span>
                <span className="chart-val-label">{formatVnd(day.totalRevenue)}</span>
              </div>
            )
          })}
        </div>
      </div>

      {/* Payment Method Breakdown Badges */}
      <div className="method-breakdown-legend">
        {(Object.keys(methodTotals) as PaymentMethod[]).map(method => {
          const info = METHOD_LABELS[method]
          const amount = methodTotals[method]
          const pct = totalPeriodRevenue > 0 ? Math.round((amount / totalPeriodRevenue) * 100) : 0

          return (
            <div key={method} className="method-pill-card">
              <span className="method-icon">{info.icon}</span>
              <div className="method-details">
                <span className="method-title">{info.label}</span>
                <strong>{formatExactVnd(amount)}</strong>
                <span className="method-pct">{pct}% of sales</span>
              </div>
            </div>
          )
        })}
      </div>
    </div>
  )
}
