import type { BestSellerItem } from '../../services/mockData'

type Props = {
  items: BestSellerItem[]
}

export default function BestSellersList({ items }: Props) {
  const maxUnits = Math.max(...items.map(i => i.unitsSold), 1)

  return (
    <div className="dash-card">
      <div className="dash-card-header">
        <div>
          <h3>Best Sellers Leaderboard</h3>
          <p className="card-subtitle">Ranked by total quantity sold (order_items table)</p>
        </div>
        <span className="badge-pill">Top {items.length} items</span>
      </div>

      <div className="bestsellers-list">
        {items.map((item, idx) => {
          const rank = idx + 1
          const pct = Math.round((item.unitsSold / maxUnits) * 100)

          return (
            <div key={item.id} className="bestseller-row">
              <span className={`rank-badge rank-${rank <= 3 ? rank : 'other'}`}>
                #{rank}
              </span>

              <img src={item.image} alt={item.name} className="dish-thumb" />

              <div className="dish-info">
                <div className="dish-title-row">
                  <strong>{item.name}</strong>
                  <span className="category-tag">{item.category}</span>
                </div>
                <div className="progress-bar-wrap">
                  <div className="progress-bar-fill" style={{ width: `${pct}%` }} />
                </div>
                <div className="dish-stats-row">
                  <span><strong>{item.unitsSold.toLocaleString()}</strong> units ordered</span>
                  <span className="dish-revenue">{item.totalRevenue.toLocaleString('vi-VN')}₫</span>
                </div>
              </div>
            </div>
          )
        })}
      </div>
    </div>
  )
}
