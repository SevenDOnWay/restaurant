import { useState } from 'react'
import type { PublicDish } from '../../services/menuService'

type Props = {
  dishes: PublicDish[]
  onAdd: (dish: PublicDish) => void
  disabled: boolean
}

export default function MenuGrid({ dishes, onAdd, disabled }: Props) {
  const [keyword, setKeyword] = useState('')
  const [category, setCategory] = useState('All')

  const categories = ['All', ...new Set(dishes.map(d => d.category))]
  const visible = dishes.filter(d =>
    (category === 'All' || d.category === category) &&
    d.name.toLowerCase().includes(keyword.trim().toLowerCase()),
  )

  return (
    <div>
      <input
        type="search"
        className="pos-search"
        placeholder="Search menu..."
        aria-label="Search menu"
        value={keyword}
        onChange={e => setKeyword(e.target.value)}
      />

      <div className="pos-chip-row" role="group" aria-label="Filter dishes by category">
        {categories.map(c => (
          <button
            key={c}
            type="button"
            className={`pos-chip ${category === c ? 'active' : ''}`}
            onClick={() => setCategory(c)}
          >
            {c}
          </button>
        ))}
      </div>

      {disabled && <p className="pos-hint">Select a table that is in service before adding dishes.</p>}
      {visible.length === 0 && <p className="pos-empty">No dishes found.</p>}

      <div className="dish-grid">
        {visible.map(dish => (
          <button key={dish.id} type="button" className="dish-card" disabled={disabled} onClick={() => onAdd(dish)}>
            <span className="dish-photo">
              {dish.imageUrl ? <img src={dish.imageUrl} alt="" /> : <span>{dish.name.charAt(0)}</span>}
            </span>
            <strong>{dish.name}</strong>
            <span className="dish-price">{dish.price.toLocaleString('vi-VN')}₫</span>
          </button>
        ))}
      </div>
    </div>
  )
}
