import { useState, useRef, useEffect } from 'react'
import { NavLink, Link } from 'react-router-dom'
import { useAuth, type User, type UserRole } from '../auth-context'
import { useCart } from '../cart-context'
import ExperimentalModal, { type ExperimentalMode } from './ExperimentalModal'
import { openApiMap } from '../services/apiDocsService'

type Props = {
  user?: User | null
  onLogin?: () => void
  onLogout?: () => void
}

export default function Navbar({ onLogin }: Props) {
  const { user, logout } = useAuth()
  const { totalCount } = useCart()
  const [staffMenuOpen, setStaffMenuOpen] = useState(false)
  const [userDropdownOpen, setUserDropdownOpen] = useState(false)
  const [experimentalMode, setExperimentalMode] = useState<ExperimentalMode>(null)

  const staffMenuRef = useRef<HTMLDivElement>(null)
  const userMenuRef = useRef<HTMLDivElement>(null)

  const currentRole: UserRole = user?.role || 'CUSTOMER'
  const isStaff = user && ['ADMIN', 'MANAGER', 'CASHIER', 'COOK'].includes(currentRole)
  // The backend enforces this too: /v3/api-docs is ADMIN/MANAGER only (SecurityConfig)
  const canSeeApiMap = currentRole === 'ADMIN' || currentRole === 'MANAGER'

  // Close dropdowns on click outside
  useEffect(() => {
    function handleClickOutside(event: MouseEvent) {
      const target = event.target as Node
      if (staffMenuRef.current && !staffMenuRef.current.contains(target)) {
        setStaffMenuOpen(false)
      }
      if (userMenuRef.current && !userMenuRef.current.contains(target)) {
        setUserDropdownOpen(false)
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
            <div className="staff-hub-dropdown" ref={staffMenuRef}>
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
          {/* Cart Icon Button - Positioned to the left of the avatar/login */}
          <Link
            to="/cart"
            className="cart-nav-btn"
            aria-label={`Shopping cart with ${totalCount} items`}
            title="View Cart"
          >
            <svg
              className="cart-nav-icon"
              width="21"
              height="21"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="2.1"
              strokeLinecap="round"
              strokeLinejoin="round"
              aria-hidden="true"
            >
              <circle cx="8" cy="21" r="1" />
              <circle cx="19" cy="21" r="1" />
              <path d="M2.05 2.05h2l2.66 12.42a2 2 0 0 0 2 1.58h9.78a2 2 0 0 0 1.95-1.57l1.65-7.43H5.12" />
            </svg>
            {totalCount > 0 && <span className="cart-badge-count">{totalCount}</span>}
          </Link>

          {/* User Profile Avatar Dropdown */}
          {user ? (
            <div className="user-profile-dropdown" ref={userMenuRef}>
              <button
                type="button"
                className={`user-profile-btn ${userDropdownOpen ? 'active' : ''}`}
                onClick={() => setUserDropdownOpen(prev => !prev)}
                aria-expanded={userDropdownOpen}
                aria-haspopup="true"
              >
                <span className="user-avatar-circle" aria-hidden="true">
                  {user.name.charAt(0).toUpperCase()}
                </span>
                <span className="user-btn-name">{user.name}</span>
                {user.role && user.role !== 'CUSTOMER' && (
                  <span className={`staff-role-pill role-${user.role.toLowerCase()}`}>
                    {user.role}
                  </span>
                )}
                <span className="dropdown-arrow">{userDropdownOpen ? '^' : 'v'}</span>
              </button>

              {userDropdownOpen && (
                <div className="user-dropdown-panel" role="menu">
                  <div className="dropdown-header">
                    <span className="dropdown-label">Account</span>
                    <div style={{ fontWeight: 700, fontSize: '0.95rem', color: 'var(--ink)' }}>{user.name}</div>
                    <div style={{ fontSize: '0.8rem', color: 'var(--muted)', marginTop: '2px', wordBreak: 'break-all' }}>
                      {user.email}
                    </div>
                  </div>

                  <div className="dropdown-divider" />

                  <div className="user-dropdown-actions">
                    <button
                      type="button"
                      className="user-dropdown-item"
                      onClick={() => {
                        setUserDropdownOpen(false)
                        setExperimentalMode('CHANGE_NAME')
                      }}
                    >
                      <span>Change name</span>
                      <span className="experimental-tag">Experimental</span>
                    </button>

                    <button
                      type="button"
                      className="user-dropdown-item"
                      onClick={() => {
                        setUserDropdownOpen(false)
                        setExperimentalMode('VERIFY_EMAIL')
                      }}
                    >
                      <span>Verify email</span>
                      <span className="experimental-tag">Experimental</span>
                    </button>

                    {canSeeApiMap && (
                      <button
                        type="button"
                        className="user-dropdown-item"
                        title="Interactive map of every backend endpoint (Swagger UI), opens in a new tab"
                        onClick={() => {
                          setUserDropdownOpen(false)
                          openApiMap().catch(() => {
                            window.alert('Could not open the API map. Please log in again.')
                          })
                        }}
                      >
                        <span>API map</span>
                        <span className="dropdown-item-hint" aria-hidden="true">Swagger ↗</span>
                      </button>
                    )}
                  </div>

                  <div className="dropdown-divider" />

                  <button
                    type="button"
                    className="user-dropdown-logout-btn"
                    onClick={() => {
                      setUserDropdownOpen(false)
                      logout()
                    }}
                  >
                    Log out
                  </button>
                </div>
              )}
            </div>
          ) : (
            <button className="login-button" onClick={onLogin}>Log in</button>
          )}
        </div>
      </nav>

      <ExperimentalModal
        mode={experimentalMode}
        onClose={() => setExperimentalMode(null)}
      />
    </header>
  )
}