import type { LowStockItem } from '../../services/mockData'

type Props = {
  items: LowStockItem[]
  onRestock: (id: string, amount: number) => void
  onReset: () => void
}

export default function LowStockAlerts({ items, onRestock, onReset }: Props) {
  return (
    <div className="dash-card">
      <div className="dash-card-header">
        <div>
          <div className="card-title-flex">
            <h3>Low Stock Inventory</h3>
            <span className="alert-count-badge">{items.length} Alerts</span>
          </div>
          <p className="card-subtitle">Items where stock_quantity &lt; reorder_level threshold</p>
        </div>
        <button type="button" className="btn-ghost-sm" onClick={onReset} title="Reset demo stock">
          Reset Demo
        </button>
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
              const ratio = item.stockQuantity / item.reorderLevel
              const isCritical = ratio <= 0.35
              const deficit = item.reorderLevel - item.stockQuantity

              return (
                <tr key={item.id} className={isCritical ? 'row-critical' : ''}>
                  <td>
                    <strong>{item.itemName}</strong>
                    <div className="sub-text">
                      {item.category} | {item.supplier}
                    </div>
                  </td>
                  <td>
                    <span className={`stock-number ${isCritical ? 'text-danger' : 'text-warning'}`}>
                      {item.stockQuantity}
                    </span>{' '}
                    <small>{item.unit}</small>
                  </td>
                  <td>
                    {item.reorderLevel} <small>{item.unit}</small>
                    <div className="sub-text text-danger">Deficit: -{deficit}</div>
                  </td>
                  <td>
                    <span className={`status-pill ${isCritical ? 'pill-critical' : 'pill-warning'}`}>
                      {isCritical ? 'CRITICAL' : 'LOW'}
                    </span>
                  </td>
                  <td>
                    <button
                      type="button"
                      className="restock-btn"
                      onClick={() => onRestock(item.id, 50)}
                    >
                      Restock (+50)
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
