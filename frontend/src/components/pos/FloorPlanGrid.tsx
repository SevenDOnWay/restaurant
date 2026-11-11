import { useState } from 'react'
import type { RestaurantTable, TableStatus } from '../../services/mockData'

type Props = {
  tables: RestaurantTable[]
  selectedTableId: string | null
  onSelectTable: (table: RestaurantTable) => void
  onChangeStatus: (tableId: string, status: TableStatus) => void
}

const STATUS_CONFIG: Record<TableStatus, { label: string; class: string; icon: string }> = {
  AVAILABLE: { label: 'Available', class: 'table-status-available', icon: '🟢' },
  OCCUPIED: { label: 'Occupied', class: 'table-status-occupied', icon: '🟠' },
  RESERVED: { label: 'Reserved', class: 'table-status-reserved', icon: '🔵' },
  OUT_OF_SERVICE: { label: 'Out of Service', class: 'table-status-out', icon: '⚪' },
}

export default function FloorPlanGrid({
  tables,
  selectedTableId,
  onSelectTable,
  onChangeStatus,
}: Props) {
  const [activeZone, setActiveZone] = useState<string>('All')

  const zones = ['All', 'Indoor Main', 'Terrace', 'VIP Room']
  const filtered = activeZone === 'All' ? tables : tables.filter(t => t.zone === activeZone)

  const counts: Record<TableStatus, number> = {
    AVAILABLE: tables.filter(t => t.status === 'AVAILABLE').length,
    OCCUPIED: tables.filter(t => t.status === 'OCCUPIED').length,
    RESERVED: tables.filter(t => t.status === 'RESERVED').length,
    OUT_OF_SERVICE: tables.filter(t => t.status === 'OUT_OF_SERVICE').length,
  }

  return (
    <div className="pos-floorplan-card">
      <div className="floorplan-header">
        <div>
          <h3>Restaurant Floor Plan</h3>
          <p className="card-subtitle">Visual table layout colored by restaurant_tables.status</p>
        </div>

        {/* Legend strip */}
        <div className="floorplan-legend">
          {(Object.keys(STATUS_CONFIG) as TableStatus[]).map(st => (
            <div key={st} className="legend-item">
              <span className={`status-indicator ${STATUS_CONFIG[st].class}`} />
              <span>{STATUS_CONFIG[st].label} ({counts[st]})</span>
            </div>
          ))}
        </div>
      </div>

      {/* Zone filter tabs */}
      <div className="zone-filter-bar">
        {zones.map(z => (
          <button
            key={z}
            type="button"
            className={`zone-pill-btn ${activeZone === z ? 'active' : ''}`}
            onClick={() => setActiveZone(z)}
          >
            {z}
          </button>
        ))}
      </div>

      {/* Grid of Tables */}
      <div className="tables-grid">
        {filtered.map(t => {
          const cfg = STATUS_CONFIG[t.status]
          const isSelected = selectedTableId === t.id

          return (
            <div
              key={t.id}
              role="button"
              tabIndex={0}
              className={`table-card ${cfg.class} ${isSelected ? 'selected' : ''}`}
              onClick={() => onSelectTable(t)}
              onKeyDown={e => {
                if (e.key === 'Enter' || e.key === ' ') onSelectTable(t)
              }}
            >
              <div className="table-top">
                <span className="table-num">{t.tableNumber}</span>
                <span className="table-capacity">👥 {t.capacity}</span>
              </div>

              <div className="table-mid">
                <span className="table-status-tag">{cfg.label}</span>
                {t.status === 'OCCUPIED' && t.currentOrderTotal && (
                  <span className="table-order-amount">
                    {t.currentOrderTotal.toLocaleString('vi-VN')}₫
                  </span>
                )}
                {t.status === 'RESERVED' && t.seatedAt && (
                  <span className="table-res-time">Booked @ {t.seatedAt}</span>
                )}
              </div>

              <div className="table-bottom">
                <span className="table-zone-label">{t.zone}</span>
                {t.seatedAt && t.status === 'OCCUPIED' && (
                  <span className="table-seated-time">Since {t.seatedAt}</span>
                )}
              </div>
            </div>
          )
        })}
      </div>

      {/* Quick Action Drawer for selected table */}
      {selectedTableId && (() => {
        const sel = tables.find(t => t.id === selectedTableId)
        if (!sel) return null

        return (
          <div className="table-quick-action-bar">
            <div className="table-action-info">
              <strong>Table {sel.tableNumber} ({sel.zone})</strong>
              <span>
                Status: <em>{STATUS_CONFIG[sel.status].label}</em> • Capacity: {sel.capacity} seats
              </span>
            </div>
            <div className="table-action-btns">
              <span className="action-hint">Change Status:</span>
              {(['AVAILABLE', 'OCCUPIED', 'RESERVED', 'OUT_OF_SERVICE'] as TableStatus[]).map(st => (
                <button
                  key={st}
                  type="button"
                  className={`status-btn ${st === sel.status ? 'active' : ''}`}
                  onClick={() => onChangeStatus(sel.id, st)}
                >
                  {STATUS_CONFIG[st].label}
                </button>
              ))}
            </div>
          </div>
        )
      })()}
    </div>
  )
}
