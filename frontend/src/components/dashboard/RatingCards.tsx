import type { MenuItemRating } from '../../services/mockData'

type Props = {
  ratings: MenuItemRating[]
}

export default function RatingCards({ ratings }: Props) {
  const avgOverall = (
    ratings.reduce((sum, r) => sum + r.avgRating, 0) / (ratings.length || 1)
  ).toFixed(2)
  const totalReviews = ratings.reduce((sum, r) => sum + r.totalReviews, 0)

  return (
    <div className="dash-card">
      <div className="dash-card-header">
        <div>
          <h3>Menu Satisfaction & Ratings</h3>
          <p className="card-subtitle">Aggregated customer feedback from v_menu_item_ratings view</p>
        </div>
        <div className="overall-score-pill">
          <span className="score-label">Score:</span>
          <strong>{avgOverall} / 5.0</strong>
          <small>({totalReviews.toLocaleString()} reviews)</small>
        </div>
      </div>

      <div className="ratings-grid">
        {ratings.map(dish => (
          <div key={dish.menuItemId} className="rating-card">
            <img src={dish.image} alt={dish.dishName} className="rating-thumb" />
            <div className="rating-content">
              <div className="rating-top">
                <strong>{dish.dishName}</strong>
                <span className="rating-price">{dish.price}</span>
              </div>
              <div className="star-row">
                <span className="star-score">Rating: {dish.avgRating.toFixed(2)}</span>
                <span className="reviews-count">({dish.totalReviews} reviews)</span>
                <span className="satisfaction-pct">{dish.fiveStarPercent}% 5-star</span>
              </div>
              <div className="tag-pills">
                {dish.tags.map(t => (
                  <span key={t} className="tag-pill">
                    {t}
                  </span>
                ))}
              </div>
            </div>
          </div>
        ))}
      </div>
    </div>
  )
}
