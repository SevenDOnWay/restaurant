import { useState, useRef, useEffect } from 'react'
import { NavLink, Link } from 'react-router-dom'
import { useAuth, type User, type UserRole } from '../auth-context'

type Props = {
  user?: User | null
  onLogin?: () => void
  onLogout?: () => void
}

export default function Navbar({ onLogin }: Props) {
  const { user, logout } = useAuth()
  const [staffMenuOpen, setStaffMenuOpen] = useState(false)
  const menuRef = useRef<HTMLDivElement>(null)

  const currentRole: UserRole = user?.role || 'CUSTOMER'
  const isStaff = user && ['ADMIN', 'MANAGER', 'CASHIER', 'COOK'].includes(currentRole)

  // Close dropdown on click outside
  useEffect(() => {
    function handleClickOutside(event: MouseEvent) {
      if (menuRef.current && !menuRef.current.contains(event.target as Node)) {
        setStaffMenuOpen(false)
      }
    }
    document.addEventListener('mousedown', handleClickOutside)
    return () => document.removeEventListener('mousedown', handleClickOutside)
  }, [])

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
              <span className="nav-user">
                Hi, {user.name}
                {user.role && user.role !== 'CUSTOMER' && (
                  <span className={`staff-role-pill role-${user.role.toLowerCase()}`} style={{ marginLeft: '6px' }}>
                    {user.role}
                  </span>
                )}
              </span>
              <button className="login-button" onClick={logout}>Log out</button>
            </>
          ) : (
            <button className="login-button" onClick={onLogin}>Log in</button>
          )}
        </div>
      </nav>
    </header>
  )
}
