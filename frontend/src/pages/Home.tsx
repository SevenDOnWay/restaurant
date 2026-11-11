import { Link } from 'react-router-dom'
import '../styles/home.css'

const highlights = [
  { icon: '🍗', title: 'Crispy & tasty', text: 'Golden, crunchy favorites made fresh for you.' },
  { icon: '🍔', title: 'Made with care', text: 'Comfort food and happy moments in every bite.' },
  { icon: '❤️', title: 'Good food, good mood', text: 'A friendly place to enjoy a meal together.' },
]

export default function Home() {
  return (
    <div className="home-page">
      <section className="hero-section">
        <div className="hero-copy">
          <span className="eyebrow"><span /> FRESH FOOD • HAPPY MOMENTS</span>
          <h1>Good food.<br /><span>Great mood.</span></h1>
          <p className="hero-description">
            Welcome to Happy Bites! Enjoy delicious burgers, crispy chicken,
            tasty sides and more. Your next favorite meal is waiting.
          </p>
          <div className="hero-actions">
            <Link className="primary-button" to="/menu">Explore our menu <span>→</span></Link>
            <Link className="secondary-button" to="/booking">Book a table</Link>
          </div>
          <div className="hero-note"><span>★ ★ ★ ★ ★</span> Made for sharing and smiling</div>
        </div>
        <div className="hero-visual">
          <div className="hero-circle" />
          <img
            className="hero-food-image"
            src="https://images.unsplash.com/photo-1568901346375-23c9450c58cd?auto=format&fit=crop&w=1100&q=85"
            alt="Juicy burger with fresh lettuce and tomato"
          />
          <div className="floating-sticker sticker-top">FRESH<br />& TASTY</div>
          <div className="floating-sticker sticker-bottom"><strong>100%</strong><br />GOOD MOOD</div>
        </div>
        <div className="hero-doodle" aria-hidden="true">✳</div>
      </section>

      <section className="feature-strip" aria-label="Why choose Happy Bites">
        {highlights.map(item => (
          <article className="feature-item" key={item.title}>
            <span className="feature-icon">{item.icon}</span>
            <div><h3>{item.title}</h3><p>{item.text}</p></div>
          </article>
        ))}
      </section>

      <section className="popular-section">
        <div className="section-heading">
          <div><span className="eyebrow">MADE TO MAKE YOU SMILE</span><h2>Meet your new favorites</h2></div>
          <Link to="/menu" className="text-link">View full menu <span>→</span></Link>
        </div>
        <div className="popular-grid">
          <article className="popular-card">
            <img src="https://images.unsplash.com/photo-1568901346375-23c9450c58cd?auto=format&fit=crop&w=700&q=80" alt="Classic cheeseburger" />
            <div><span className="food-tag">BEST SELLER</span><h3>Classic Burger</h3><p>Juicy beef, cheese and fresh vegetables.</p></div>
          </article>
          <article className="popular-card">
            <img src="https://images.unsplash.com/photo-1626082927389-6cd097cdc6ec?auto=format&fit=crop&w=700&q=80" alt="Crispy fried chicken" />
            <div><span className="food-tag">CRISPY FAVORITE</span><h3>Golden Chicken</h3><p>Crunchy outside, tender and juicy inside.</p></div>
          </article>
          <article className="popular-card">
            <img src="https://images.unsplash.com/photo-1573080496219-bb080dd4f877?auto=format&fit=crop&w=700&q=80" alt="French fries" />
            <div><span className="food-tag">PERFECT SIDE</span><h3>Golden Fries</h3><p>Hot, crispy fries made for sharing.</p></div>
          </article>
        </div>
      </section>

      <section className="about-banner">
        <div><span className="eyebrow">COME HUNGRY, LEAVE HAPPY</span><h2>A little happiness<br />in every meal.</h2><p>Bring your family and friends. We will take care of the food!</p>
          <Link className="light-button" to="/booking">Book your table</Link>
        </div>
        <div className="about-emoji" aria-hidden="true">🍟</div>
      </section>

      <section className="info-section">
        <div><span className="eyebrow">FIND US</span><h2>Let's eat together.</h2><p>Visit us for a quick lunch, a family dinner or a fun meal with friends.</p></div>
        <div className="info-card"><h3>📍 Location</h3><p>123 Food Street, Ho Chi Minh City</p><h3>🕒 Opening hours</h3><p>Every day: 09:00 AM – 10:00 PM</p><h3>☎ Contact</h3><p>0123 456 789</p><p className="info-note">* Replace this sample address and phone number with your restaurant's real information.</p></div>
      </section>

      <footer className="site-footer"><Link to="/" className="footer-brand">HAPPY<span>BITES</span></Link><p>Good food. Great mood. © 2026 Happy Bites.</p><Link to="/menu">Explore menu</Link></footer>
    </div>
  )
}
