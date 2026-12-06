import { useState } from 'react'
import type { RestaurantTable, TableStatus } from '../../services/mockData'
import { STATUS_LABELS } from './tableStatus'

type Props = {
  tables: RestaurantTable[]
  selectedTableId: string | null
  onSelectTable: (table: RestaurantTable) => void
}

const STATUSES = Object.keys(STATUS_LABELS) as TableStatus[]
const ZONES = ['All', 'Indoor Main', 'Terrace', 'VIP Room']

export default function FloorPlanGrid({
  tables,
  selectedTableId,
  onSelectTable,
}: Props) {
  const [activeZone, setActiveZone] = useState('All')
  const filtered =
    activeZone === 'All' ? tables : tables.filter(t => t.zone === activeZone)

  return (
    <div className="floor-map">
      <div className="floor-legend">
        {STATUSES.map(st => (
          <span key={st} className={`floor-legend-item st-${st}`}>
            <i /> {STATUS_LABELS[st]} (
            {tables.filter(t => t.status === st).length})
          </span>
        ))}
      </div>

      <div
        className="pos-chip-row"
        role="group"
        aria-label="Filter tables by zone"
      >
        {ZONES.map(z => (
          <button
            key={z}
            type="button"
            className={`pos-chip ${activeZone === z ? 'active' : ''}`}
            onClick={() => setActiveZone(z)}
          >
            {z}
          </button>
        ))}
      </div>

      {filtered.length === 0 && (
        <p className="pos-empty">No tables in this area.</p>
      )}

      <div className="floor-grid">
        {filtered.map(t => {
          // One chair on each long side for every two seats
          const chairs = Math.min(4, Math.max(1, Math.ceil(t.capacity / 2)))
          const chairRow = (
            <span className="chair-row" aria-hidden="true">
              {Array.from({ length: chairs }, (_, i) => (
                <span key={i} className="chair" />
              ))}
            </span>
          )

          return (
            <button
              key={t.id}
              type="button"
              className={`seat-table st-${t.status} size-${chairs} ${
                selectedTableId === t.id ? 'selected' : ''
              }`}
              aria-pressed={selectedTableId === t.id}
              aria-label={`Table ${t.tableNumber}, ${t.capacity} seats, ${
                STATUS_LABELS[t.status]
              }, ${t.zone}`}
              onClick={() => onSelectTable(t)}
            >
              {chairRow}
              <span className="seat-table-top">
                <strong>{t.tableNumber}</strong>
                {t.currentOrderTotal !== undefined &&
                  t.currentOrderTotal !== null && (
                    <em>{t.currentOrderTotal.toLocaleString('vi-VN')}₫</em>
                  )}
                <small>
                  {t.capacity} seats · {t.zone}
                </small>
              </span>
              {chairRow}
            </button>
          )
        })}
      </div>
    </div>
  )
}
