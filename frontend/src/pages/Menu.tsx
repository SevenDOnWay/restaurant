import { useState } from 'react'
import { Link } from 'react-router-dom'
import '../styles/menu.css'

const dishes = [
  { name: 'Classic Burger', category: 'Burgers', price: '59,000₫', description: 'Beef patty, cheddar cheese, lettuce and our special sauce.', image: 'https://images.unsplash.com/photo-1568901346375-23c9450c58cd?auto=format&fit=crop&w=800&q=80', tag: 'Popular' },
  { name: 'Double Cheese Burger', category: 'Burgers', price: '79,000₫', description: 'Double beef, double cheese and a soft toasted bun.', image: 'https://images.unsplash.com/photo-1553979459-d2229ba7433a?auto=format&fit=crop&w=800&q=80', tag: 'For big appetites' },
  { name: 'Crispy Fried Chicken', category: 'Chicken', price: '49,000₫', description: 'Golden crispy chicken with a juicy and tender center.', image: 'https://images.unsplash.com/photo-1626082927389-6cd097cdc6ec?auto=format&fit=crop&w=800&q=80', tag: 'Fan favorite' },
  { name: 'Chicken Rice Combo', category: 'Chicken', price: '69,000₫', description: 'Crispy chicken served with rice and a fresh side salad.', image: 'https://images.unsplash.com/photo-1512058564366-18510be2db19?auto=format&fit=crop&w=800&q=80', tag: '' },
  { name: 'Golden French Fries', category: 'Sides', price: '29,000₫', description: 'Hot and crispy fries with a little pinch of salt.', image: 'https://images.unsplash.com/photo-1573080496219-bb080dd4f877?auto=format&fit=crop&w=800&q=80', tag: '' },
  { name: 'Fresh Garden Salad', category: 'Sides', price: '35,000₫', description: 'Fresh greens, tomatoes and our light house dressing.', image: 'https://images.unsplash.com/photo-1512621776951-a57141f2eefd?auto=format&fit=crop&w=800&q=80', tag: 'Fresh' },
  { name: 'Strawberry Milkshake', category: 'Drinks', price: '35,000₫', description: 'A cool and creamy strawberry treat.', image: 'https://images.unsplash.com/photo-1572490122747-3968b75cc699?auto=format&fit=crop&w=800&q=80', tag: '' },
  { name: 'Iced Lemon Tea', category: 'Drinks', price: '25,000₫', description: 'Refreshing tea with lemon and a touch of sweetness.', image: 'https://images.unsplash.com/photo-1556679343-c7306c1976bc?auto=format&fit=crop&w=800&q=80', tag: '' },
]

const categories = ['All', 'Burgers', 'Chicken', 'Sides', 'Drinks']

export default function Menu() {
  const [activeCategory, setActiveCategory] = useState('All')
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
            <button key={category} type="button" className={`category-tab${activeCategory === category ? ' selected' : ''}`}
              onClick={() => setActiveCategory(category)}>{category}</button>
          ))}
        </div>
        <div className="menu-grid">
          {visibleDishes.map(dish => (
            <article className="menu-card" key={dish.name}>
              <div className="menu-card-image"><img src={dish.image} alt={dish.name} />{dish.tag && <span className="menu-tag">{dish.tag}</span>}</div>
              <div className="menu-card-body"><div className="menu-card-title"><h3>{dish.name}</h3><strong>{dish.price}</strong></div><p>{dish.description}</p><span className="menu-category">{dish.category}</span></div>
            </article>
          ))}
        </div>
        <div className="menu-cta"><div><h2>Found your favorite?</h2><p>Choose a time and come enjoy it with us.</p></div><Link to="/booking" className="primary-button">Book a table <span>→</span></Link></div>
      </section>
      <footer className="site-footer"><Link to="/" className="footer-brand">HAPPY<span>BITES</span></Link><p>Good food. Great mood. © 2026 Happy Bites.</p><Link to="/">Back to home</Link></footer>
    </div>
  )
}
