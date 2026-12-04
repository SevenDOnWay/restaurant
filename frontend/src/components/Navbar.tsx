
import { NavLink, Link } from 'react-router-dom'
import { useAuth } from '../auth-context'

type Props = {
  onLogin?: () => void
}

export default function Navbar({ onLogin }: Props) {
  const { user, logout } = useAuth()

  return (
    <header className="site-header">
      <nav className="site-nav" aria-label="Main navigation">
        <Link to="/" className="brand" aria-label="Happy Bites home">
          <span className="brand-mark">HB</span>
          <span>
            HAPPY<span className="brand-accent">BITES</span>
          </span>
        </Link>

        <div className="nav-links">
          <NavLink
            to="/"
            end
            className={({ isActive }) =>
              `site-nav-link${isActive ? ' active' : ''}`
            }
          >
            Home
          </NavLink>

          <NavLink
            to="/menu"
            className={({ isActive }) =>
              `site-nav-link${isActive ? ' active' : ''}`
            }
          >
            Menu
          </NavLink>

          <NavLink
            to="/booking"
            className={({ isActive }) =>
              `site-nav-link${isActive ? ' active' : ''}`
            }
          >
            Book a table
          </NavLink>
        </div>

        <div className="nav-actions">
          {user ? (
            <>
              <span className="nav-user">
                Hi, {user.name}
                {user.role && user.role !== 'CUSTOMER' && (
                  <span
                    className={`staff-role-pill role-${user.role.toLowerCase()}`}
                    style={{ marginLeft: '6px' }}
                  >
                    {user.role}
                  </span>
                )}
              </span>

              <button className="login-button" onClick={logout}>
                Log out
              </button>
            </>
          ) : (
            <button className="login-button" onClick={onLogin}>
              Log in
            </button>
          )}
        </div>
      </nav>
    </header>
  )
}
