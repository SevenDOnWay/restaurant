import { NavLink, Link } from 'react-router-dom'
import type { User } from '../auth-context'

type Props = {
  user: User | null
  onLogin: () => void
  onLogout: () => void
}

export default function Navbar({ user, onLogin, onLogout }: Props) {
  return (
    <header className="site-header">
      <nav className="site-nav" aria-label="Main navigation">
        <Link to="/" className="brand" aria-label="Happy Bites home">
          <span className="brand-mark">HB</span>
          <span>HAPPY<span className="brand-accent">BITES</span></span>
        </Link>

        <div className="nav-links">
          <NavLink to="/" end className={({ isActive }) => `site-nav-link${isActive ? ' active' : ''}`}>
            Home
          </NavLink>
          <NavLink to="/menu" className={({ isActive }) => `site-nav-link${isActive ? ' active' : ''}`}>
            Menu
          </NavLink>
          <NavLink to="/booking" className={({ isActive }) => `site-nav-link${isActive ? ' active' : ''}`}>
            Book a table
          </NavLink>
        </div>

        <div className="nav-actions">
          {user ? (
            <>
              <span className="nav-user">Hi, {user.name}</span>
              <button className="login-button" onClick={onLogout}>Log out</button>
            </>
          ) : (
            <button className="login-button" onClick={onLogin}>Log in</button>
          )}
        </div>
      </nav>
    </header>
  )
}
