import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { useAuth, type UserRole } from '../auth-context'

type Props = {
  role: UserRole
  children: ReactNode
}

export default function RoleGuard({ role, children }: Props) {
  const { user, setRole } = useAuth()
  const activeRole = user?.role || 'CUSTOMER'

  // If role matches or if demo user is admin (who can see all), grant access
  if (activeRole === role || activeRole === 'ADMIN') {
    return <>{children}</>
  }

  return (
    <div className="page role-guard-page">
      <div className="role-guard-card">
        <span className="role-guard-icon">🔒</span>
        <h2>Access Restricted</h2>
        <p>
          This screen requires <strong>{role}</strong> privileges.
          Your current active role is <span className="role-badge">{activeRole}</span>.
        </p>
        <div className="role-guard-actions">
          <button className="primary-button" onClick={() => setRole(role)}>
            Switch to {role} Mode
          </button>
          <Link to="/" className="secondary-button">
            Return to Home
          </Link>
        </div>
      </div>
    </div>
  )
}
