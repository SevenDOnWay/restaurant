import { useState } from 'react'
import {
  AreaChart,
  Area,
  CartesianGrid,
  XAxis,
  YAxis,
  Tooltip,
  ResponsiveContainer,
} from 'recharts'

import type { TooltipContentProps } from 'recharts'

import type { DailyRevenueRecord, PaymentMethod } from '../../services/mockData'

type Props = {
  data: DailyRevenueRecord[]
}

const METHOD_CONFIG: Record<PaymentMethod, { label: string; color: string }> = {
  CARD: { label: 'Card / POS', color: '#2563eb' },
  CASH: { label: 'Cash', color: '#16a34a' },
  BANK_TRANSFER: { label: 'Bank Transfer / QR', color: '#d97706' },
  E_WALLET: { label: 'E-Wallet', color: '#9333ea' },
}

export default function RevenueChart({ data }: Props) {
  const [filterDays, setFilterDays] = useState<number>(7)

  const displayed = data.slice(-filterDays)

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

  const formatExactVnd = (val: number) => `${val.toLocaleString('vi-VN')}₫`
  const formatShortVnd = (val: number) => `${(val / 1000000).toFixed(1)}M`

  // Format data for Recharts
  const chartData = displayed.map(d => {
    const dateObj = new Date(d.date)
    const formattedDate = dateObj.toLocaleDateString('en-US', {
      weekday: 'short',
      month: 'short',
      day: 'numeric',
    })

    return {
      date: formattedDate,
      rawDate: d.date,
      CARD: d.byMethod.CARD,
      CASH: d.byMethod.CASH,
      BANK_TRANSFER: d.byMethod.BANK_TRANSFER,
      E_WALLET: d.byMethod.E_WALLET,
      total: d.totalRevenue,
      orders: d.orderCount,
    }
  })

  return (
    <div className="dash-card">
      <div className="dash-card-header">
        <div>
          <h3>Revenue & Payments Breakdown</h3>
          <p className="card-subtitle">
            Area Chart — Stacked by payment channels (payments table)
          </p>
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
          <strong className="mini-stat-val text-tomato">
            {formatExactVnd(totalPeriodRevenue)}
          </strong>
        </div>
        <div className="mini-stat">
          <span className="mini-stat-label">Total Orders</span>
          <strong className="mini-stat-val">{totalOrders.toLocaleString()}</strong>
        </div>
        <div className="mini-stat">
          <span className="mini-stat-label">Average Order Value (AOV)</span>
          <strong className="mini-stat-val text-basil">
            {formatExactVnd(avgOrderValue)}
          </strong>
        </div>
      </div>

      {/* Recharts Stacked Area Chart */}
      <div className="area-chart-wrapper">
        <ResponsiveContainer width="100%" height={290}>
          <AreaChart
            data={chartData}
            margin={{ top: 12, right: 12, left: -10, bottom: 0 }}
          >
            <defs>
              <linearGradient id="fillCard" x1="0" y1="0" x2="0" y2="1">
                <stop offset="5%" stopColor="#2563eb" stopOpacity={0.7} />
                <stop offset="95%" stopColor="#2563eb" stopOpacity={0.08} />
              </linearGradient>
              <linearGradient id="fillCash" x1="0" y1="0" x2="0" y2="1">
                <stop offset="5%" stopColor="#16a34a" stopOpacity={0.7} />
                <stop offset="95%" stopColor="#16a34a" stopOpacity={0.08} />
              </linearGradient>
              <linearGradient id="fillBank" x1="0" y1="0" x2="0" y2="1">
                <stop offset="5%" stopColor="#d97706" stopOpacity={0.7} />
                <stop offset="95%" stopColor="#d97706" stopOpacity={0.08} />
              </linearGradient>
              <linearGradient id="fillWallet" x1="0" y1="0" x2="0" y2="1">
                <stop offset="5%" stopColor="#9333ea" stopOpacity={0.7} />
                <stop offset="95%" stopColor="#9333ea" stopOpacity={0.08} />
              </linearGradient>
            </defs>

            <CartesianGrid vertical={false} stroke="#e4dfd6" strokeDasharray="3 3" />
            <XAxis
              dataKey="date"
              tickLine={false}
              axisLine={false}
              tickMargin={10}
              tick={{ fill: '#6b645b', fontSize: 12, fontWeight: 500 }}
            />
            <YAxis
              tickLine={false}
              axisLine={false}
              tickMargin={10}
              tickFormatter={formatShortVnd}
              tick={{ fill: '#6b645b', fontSize: 12, fontWeight: 500 }}
            />
            <Tooltip
              content={({ active, payload, label }: TooltipContentProps) => {
                if (!active || !payload || !payload.length) return null
                const total = payload.reduce((sum: number, p) => sum + (Number(p.value) || 0), 0)

                return (
                  <div className="chart-custom-tooltip">
                    <div className="tooltip-head">
                      <strong>{label}</strong>
                      <span className="tooltip-total">{formatExactVnd(total)}</span>
                    </div>
                    <div className="tooltip-body">
                      {payload.map((entry, idx) => {
                        const methodKey = String(entry.dataKey) as PaymentMethod
                        const cfg = METHOD_CONFIG[methodKey] || { label: entry.name, color: entry.color }
                        return (
                          <div key={idx} className="tooltip-row">
                            <span
                              className="tooltip-dot"
                              style={{ background: cfg.color }}
                            />
                            <span className="tooltip-label">{cfg.label}:</span>
                            <span className="tooltip-val">
                              {formatExactVnd(Number(entry.value) || 0)}
                            </span>
                          </div>
                        )
                      })}
                    </div>
                  </div>
                )
              }}
            />

            <Area
              dataKey="CARD"
              name="Card / POS"
              type="monotone"
              stackId="revenue"
              stroke="#2563eb"
              strokeWidth={2}
              fill="url(#fillCard)"
            />
            <Area
              dataKey="CASH"
              name="Cash"
              type="monotone"
              stackId="revenue"
              stroke="#16a34a"
              strokeWidth={2}
              fill="url(#fillCash)"
            />
            <Area
              dataKey="BANK_TRANSFER"
              name="Bank Transfer / QR"
              type="monotone"
              stackId="revenue"
              stroke="#d97706"
              strokeWidth={2}
              fill="url(#fillBank)"
            />
            <Area
              dataKey="E_WALLET"
              name="E-Wallet"
              type="monotone"
              stackId="revenue"
              stroke="#9333ea"
              strokeWidth={2}
              fill="url(#fillWallet)"
            />
          </AreaChart>
        </ResponsiveContainer>
      </div>

      {/* Payment Method Text-Only Breakdown Legend */}
      <div className="method-breakdown-legend">
        {(Object.keys(methodTotals) as PaymentMethod[]).map(method => {
          const info = METHOD_CONFIG[method]
          const amount = methodTotals[method]
          const pct = totalPeriodRevenue > 0 ? Math.round((amount / totalPeriodRevenue) * 100) : 0

          return (
            <div key={method} className="method-pill-card">
              <span
                className="method-color-bar"
                style={{ background: info.color }}
              />
              <div className="method-details">
                <span className="method-title">{info.label}</span>
                <strong>{formatExactVnd(amount)}</strong>
                <span className="method-pct">{pct}% of sales</span>
              </div>
            </div>
          )
        })}
      </div>

      {/* Footer Trend Summary */}
      <div className="chart-footer-note">
        <span className="trend-badge">Trending Up</span>
        <span>Daily sales volume is tracking +8.4% compared to previous cycle</span>
      </div>
    </div>
  )
}
