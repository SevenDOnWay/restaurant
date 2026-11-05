import { useState } from 'react'

function App() {
  const [currentPage, setCurrentPage] = useState<'menu' | 'book-seat' | 'login'>('menu')

  return (
    <div>
      {/* Navigation Bar */}
      <nav>
        <button onClick={() => setCurrentPage('menu')}>Menu</button>
        <button onClick={() => setCurrentPage('book-seat')}>Book Seat</button>
        <button onClick={() => setCurrentPage('login')}>Login</button>
      </nav>

      <hr />

      {/* Pages */}
      <main>
        {currentPage === 'menu' && (
          <section>
            <h1>Menu</h1>
            <ul>
              <li>
                <strong>Burger</strong> - $10
                <p>Delicious grilled beef burger with lettuce and tomato.</p>
              </li>
              <li>
                <strong>Pizza</strong> - $15
                <p>Classic Margherita pizza with fresh mozzarella and basil.</p>
              </li>
              <li>
                <strong>Pasta</strong> - $12
                <p>Creamy Alfredo pasta with parmesan cheese.</p>
              </li>
            </ul>
          </section>
        )}

        {currentPage === 'book-seat' && (
          <section>
            <h1>Book a Seat</h1>
            <form onSubmit={(e) => e.preventDefault()}>
              <div>
                <label>Name: </label>
                <input type="text" placeholder="Enter your name" />
              </div>
              <br />
              <div>
                <label>Date: </label>
                <input type="date" />
              </div>
              <br />
              <div>
                <label>Time: </label>
                <input type="time" />
              </div>
              <br />
              <div>
                <label>Guests: </label>
                <input type="number" min="1" defaultValue="2" />
              </div>
              <br />
              <button type="submit">Reserve</button>
            </form>
          </section>
        )}

        {currentPage === 'login' && (
          <section>
            <h1>Login</h1>
            <form onSubmit={(e) => e.preventDefault()}>
              <div>
                <label>Email: </label>
                <input type="email" placeholder="Enter email" />
              </div>
              <br />
              <div>
                <label>Password: </label>
                <input type="password" placeholder="Enter password" />
              </div>
              <br />
              <button type="submit">Login</button>
            </form>
          </section>
        )}
      </main>
    </div>
  )
}

export default App
