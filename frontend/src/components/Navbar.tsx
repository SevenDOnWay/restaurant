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

          {/* Staff Hub Dropdown - visible to Staff only */}
          {isStaff && (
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
                    <span className="dropdown-label">Staff Portal</span>
                    <span className="dropdown-user-role">
                      {user.name} ({currentRole})
                    </span>
                  </div>

                  <div className="dropdown-divider" />

                  <div className="dropdown-links">
                    {(currentRole === 'ADMIN' || currentRole === 'MANAGER') && (
                      <>
                        <NavLink
                          to="/admin"
                          className={({ isActive }) => `staff-dropdown-link ${isActive ? 'active' : ''}`}
                          onClick={() => setStaffMenuOpen(false)}
                        >
                          <div>
                            <strong>Admin Dashboard</strong>
                            <small>Revenue, best sellers, low stock, ratings</small>
                          </div>
                        </NavLink>

                        {currentRole === 'ADMIN' && (
                          <NavLink
                            to="/admin/users"
                            className={({ isActive }) => `staff-dropdown-link ${isActive ? 'active' : ''}`}
                            onClick={() => setStaffMenuOpen(false)}
                          >
                            <div>
                              <strong>User Management</strong>
                              <small>Staff accounts, roles, deactivate users</small>
                            </div>
                          </NavLink>
                        )}

                        <NavLink
                          to="/menu-management"
                          className={({ isActive }) => `staff-dropdown-link ${isActive ? 'active' : ''}`}
                          onClick={() => setStaffMenuOpen(false)}
                        >
                          <div>
                            <strong>Menu Management</strong>
                            <small>Add, edit, filter and remove dishes</small>
                          </div>
                        </NavLink>

                        <NavLink
                          to="/inventory"
                          className={({ isActive }) => `staff-dropdown-link ${isActive ? 'active' : ''}`}
                          onClick={() => setStaffMenuOpen(false)}
                        >
                          <div>
                            <strong>Stock Inventory</strong>
                            <small>Stock ledger, order by deficit, custom restock</small>
                          </div>
                        </NavLink>
                      </>
                    )}

                    {(currentRole === 'CASHIER' || currentRole === 'MANAGER' || currentRole === 'ADMIN') && (
                      <NavLink
                        to="/pos"
                        className={({ isActive }) => `staff-dropdown-link ${isActive ? 'active' : ''}`}
                        onClick={() => setStaffMenuOpen(false)}
                      >
                        <div>
                          <strong>Cashier POS</strong>
                          <small>Floor plan, reservations, unpaid orders</small>
                        </div>
                      </NavLink>
                    )}

                    {(currentRole === 'COOK' || currentRole === 'MANAGER' || currentRole === 'ADMIN') && (
                      <NavLink
                        to="/kitchen"
                        className={({ isActive }) => `staff-dropdown-link ${isActive ? 'active' : ''}`}
                        onClick={() => setStaffMenuOpen(false)}
                      >
                        <div>
                          <strong>Kitchen Display</strong>
                          <small>Line queues, ticket progress, rush timers</small>
                        </div>
                      </NavLink>
                    )}
                  </div>
                </div>
              )}
            </div>
          )}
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
