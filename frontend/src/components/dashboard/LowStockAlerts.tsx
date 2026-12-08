import { useState } from 'react'
import { Link } from 'react-router-dom'
import type { LowStockItem } from '../../types/restaurant'

type Props = {
  items: LowStockItem[]
  onRestock: (id: string, amount: number) => void
  onReset: () => void
}

export default function LowStockAlerts({ items, onRestock, onReset }: Props) {
  const [restockAmount, setRestockAmount] = useState<number>(50)

  // Filter items that need attention for the dashboard alert widget
  const alertCount = items.filter(i => i.stockQuantity < i.reorderLevel).length

  return (
    <div className="dash-card">
      <div className="dash-card-header">
        <div>
          <div className="card-title-flex">
            <h3>Low Stock Inventory</h3>
            <span className="alert-count-badge">{alertCount} Alerts</span>
          </div>
          <p className="card-subtitle">Items where stock_quantity &lt; reorder_level threshold</p>
        </div>
        <div className="dash-pill-group">
          <Link to="/inventory" className="dash-pill-btn">
            Manage Full Inventory
          </Link>
          <button type="button" className="btn-ghost-sm" onClick={onReset} title="Reset demo stock">
            Reset Demo
          </button>
        </div>
      </div>

      <div className="quick-restock-toolbar">
        <span className="quick-restock-label">Default Restock Amount:</span>
        {[10, 25, 50].map(amt => (
          <button
            key={amt}
            type="button"
            className={`amount-pill ${restockAmount === amt ? 'active' : ''}`}
            onClick={() => setRestockAmount(amt)}
          >
            +{amt}
          </button>
        ))}
      </div>

      <div className="table-responsive">
        <table className="dash-table">
          <thead>
            <tr>
              <th>Ingredient / Item</th>
              <th>Current Stock</th>
              <th>Reorder Level</th>
              <th>Status</th>
              <th>Action</th>
            </tr>
          </thead>
          <tbody>
            {items.map(item => {
              const isHealthy = item.stockQuantity >= item.reorderLevel
              const ratio = item.reorderLevel > 0 ? item.stockQuantity / item.reorderLevel : 1
              const isCritical = !isHealthy && ratio <= 0.35
              const deficit = !isHealthy ? Number((item.reorderLevel - item.stockQuantity).toFixed(3)) : null

              return (
                <tr key={item.id} className={isCritical ? 'row-critical' : ''}>
                  <td>
                    <strong>{item.itemName}</strong>
                    <div className="sub-text">
                      {item.category} | {item.supplier}
                    </div>
                  </td>
                  <td>
                    <span
                      className={`stock-number ${
                        isHealthy ? 'text-basil' : isCritical ? 'text-danger' : 'text-warning'
                      }`}
                    >
                      {item.stockQuantity}
                    </span>{' '}
                    <small>{item.unit}</small>
                  </td>
                  <td>
                    {item.reorderLevel} <small>{item.unit}</small>
                    {deficit !== null ? (
                      <div className="sub-text text-danger">Deficit: -{deficit}</div>
                    ) : (
                      <div className="sub-text text-basil">Deficit: --</div>
                    )}
                  </td>
                  <td>
                    <span
                      className={`status-pill ${
                        isHealthy ? 'pill-ok' : isCritical ? 'pill-critical' : 'pill-warning'
                      }`}
                    >
                      {isHealthy ? 'SUFFICIENT' : isCritical ? 'CRITICAL' : 'LOW'}
                    </span>
                  </td>
                  <td>
                    <button
                      type="button"
                      className="restock-btn"
                      onClick={() => onRestock(item.id, restockAmount)}
                    >
                      Restock (+{restockAmount})
                    </button>
                  </td>
                </tr>
              )
            })}
          </tbody>
        </table>
      </div>
    </div>
  )
}
