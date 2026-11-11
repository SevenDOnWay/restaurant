import { useState, useRef, useEffect } from 'react'
import { NavLink, Link, useNavigate } from 'react-router-dom'
import { useAuth, type User, type UserRole } from '../auth-context'

type Props = {
  user?: User | null
  onLogin?: () => void
  onLogout?: () => void
}

export default function Navbar({ onLogin }: Props) {
  const { user, logout, setRole } = useAuth()
  const [staffMenuOpen, setStaffMenuOpen] = useState(false)
  const menuRef = useRef<HTMLDivElement>(null)
  const navigate = useNavigate()

  const currentRole: UserRole = user?.role || 'ADMIN'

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

  const handleRoleSelect = (role: UserRole, targetPath?: string) => {
    setRole(role)
    setStaffMenuOpen(false)
    if (targetPath) {
      navigate(targetPath)
    }
  }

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

          {/* Staff Hub Dropdown */}
          <div className="staff-hub-dropdown" ref={menuRef}>
            <button
              type="button"
              className={`staff-hub-btn ${staffMenuOpen ? 'active' : ''}`}
              onClick={() => setStaffMenuOpen(prev => !prev)}
              aria-expanded={staffMenuOpen}
              aria-haspopup="true"
            >
              <span>Staff Hub</span>
              <span className={`staff-role-pill role-${currentRole.toLowerCase()}`}>{currentRole}</span>
              <span className="dropdown-arrow">{staffMenuOpen ? '^' : 'v'}</span>
            </button>

            {staffMenuOpen && (
              <div className="staff-dropdown-panel" role="menu">
                <div className="dropdown-header">
                  <span className="dropdown-label">Role Switcher (Demo Mode)</span>
                  <div className="role-switch-buttons">
                    {(['ADMIN', 'CASHIER', 'COOK', 'CUSTOMER'] as UserRole[]).map(r => (
                      <button
                        key={r}
                        type="button"
                        className={`role-tab-btn ${currentRole === r ? 'active' : ''}`}
                        onClick={() => handleRoleSelect(r)}
                      >
                        {r}
                      </button>
                    ))}
                  </div>
                </div>

                <div className="dropdown-divider" />

                <div className="dropdown-links">
                  <NavLink
                    to="/admin"
                    className={({ isActive }) => `staff-dropdown-link ${isActive ? 'active' : ''}`}
                    onClick={() => {
                      if (currentRole !== 'ADMIN') setRole('ADMIN')
                      setStaffMenuOpen(false)
                    }}
                  >
                    <div>
                      <strong>Admin Dashboard</strong>
                      <small>Revenue, best sellers, low stock, ratings</small>
                    </div>
                  </NavLink>

                  <NavLink
                    to="/inventory"
                    className={({ isActive }) => `staff-dropdown-link ${isActive ? 'active' : ''}`}
                    onClick={() => {
                      if (currentRole !== 'ADMIN') setRole('ADMIN')
                      setStaffMenuOpen(false)
                    }}
                  >
                    <div>
                      <strong>Stock Inventory</strong>
                      <small>Stock ledger, order by deficit, custom restock</small>
                    </div>
                  </NavLink>

                  <NavLink
                    to="/pos"
                    className={({ isActive }) => `staff-dropdown-link ${isActive ? 'active' : ''}`}
                    onClick={() => {
                      if (currentRole !== 'CASHIER' && currentRole !== 'ADMIN') setRole('CASHIER')
                      setStaffMenuOpen(false)
                    }}
                  >
                    <div>
                      <strong>Cashier POS</strong>
                      <small>Floor plan, reservations, unpaid orders</small>
                    </div>
                  </NavLink>

                  <NavLink
                    to="/kitchen"
                    className={({ isActive }) => `staff-dropdown-link ${isActive ? 'active' : ''}`}
                    onClick={() => {
                      if (currentRole !== 'COOK' && currentRole !== 'ADMIN') setRole('COOK')
                      setStaffMenuOpen(false)
                    }}
                  >
                    <div>
                      <strong>Kitchen Display</strong>
                      <small>Line queues, ticket progress, rush timers</small>
                    </div>
                  </NavLink>
                </div>
              </div>
            )}
          </div>
        </div>

        <div className="nav-actions">
          {user ? (
            <>
              <span className="nav-user">Hi, {user.name}</span>
              <button className="login-button" onClick={logout}>Log out</button>
            </>
          ) : (
            <button className="login-button" onClick={() => (onLogin ? onLogin() : setRole('ADMIN'))}>Log in</button>
          )}
        </div>
      </nav>
    </header>
  )
}
