import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import '../styles/menu.css'
import { getPublicMenu, type PublicDish } from '../services/menuService'

export default function Menu() {
  const [activeCategory, setActiveCategory] = useState('All')
  const [dishes, setDishes] = useState<PublicDish[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    getPublicMenu()
      .then(setDishes)
      .catch((e: Error) => setError(e.message))
      .finally(() => setLoading(false))
  }, [])

  const categories = ['All', ...new Set(dishes.map(dish => dish.category))]
  const visibleDishes = activeCategory === 'All'
    ? dishes
    : dishes.filter(dish => dish.category === activeCategory)

  return (
    <div className="menu-page">
      <section className="menu-hero">
        <span className="eyebrow">FRESHLY MADE, ALWAYS DELICIOUS</span>
        <h1>What's your<br /><span>happy meal?</span></h1>
        <p>From crispy chicken to juicy burgers, find something you'll love.</p>
        <div className="menu-hero-decoration" aria-hidden="true">🍔 🍗 🍟</div>
      </section>

      <section className="menu-content">
        <div className="section-heading menu-heading"><div><span className="eyebrow">PICK YOUR FAVORITE</span><h2>Our menu</h2></div><span className="menu-count">{visibleDishes.length} items</span></div>
        <div className="category-tabs" role="group" aria-label="Filter menu by category">
          {categories.map(category => (
            <button key={category} type="button" className={`category-tab-button${activeCategory === category ? ' active' : ''}`}
              onClick={() => setActiveCategory(category)}>{category}</button>
          ))}
        </div>
        {loading && <p>Loading the menu…</p>}
        {error && <p role="alert">Could not load the menu: {error}</p>}
        {!loading && !error && dishes.length === 0 && <p>No dishes are available yet.</p>}
        <div className="menu-grid">
          {visibleDishes.map(dish => (
            <article className="menu-card" key={dish.id}>
              <div className="menu-card-image">{dish.imageUrl && <img src={dish.imageUrl} alt={dish.name} />}{dish.vegetarian && <span className="menu-tag">Vegetarian</span>}</div>
              <div className="menu-card-body"><div className="menu-card-title"><h3>{dish.name}</h3><strong>{dish.price.toLocaleString('vi-VN')}₫</strong></div><p>{dish.description}</p><span className="menu-category">{dish.category}</span></div>
            </article>
          ))}
        </div>
        <div className="menu-cta"><div><h2>Found your favorite?</h2><p>Choose a time and come enjoy it with us.</p></div><Link to="/booking" className="primary-button">Book a table <span>→</span></Link></div>
      </section>
      <footer className="site-footer"><Link to="/" className="footer-brand">HAPPY<span>BITES</span></Link><p>Good food. Great mood. © 2026 Happy Bites.</p><Link to="/">Back to home</Link></footer>
    </div>
  )
}
