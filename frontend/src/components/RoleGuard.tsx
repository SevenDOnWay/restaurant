
import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { useAuth, type UserRole } from '../auth-context'

type Props = {
  role: UserRole
  exact?: boolean
  children: ReactNode
}

export default function RoleGuard({
  role,
  exact = false,
  children,
}: Props) {
  const { user } = useAuth()

  if (!user) {
    return (
      <div className="page role-guard-page">
        <div className="role-guard-card">
          <h2>Authentication Required</h2>
          <p>
            You must be logged in with an authorized staff account
            to access this section.
          </p>
          <div className="role-guard-actions">
            <Link to="/" className="primary-button">
              Return to Home
            </Link>
          </div>
        </div>
      </div>
    )
  }

  const activeRole: UserRole = user.role || 'CUSTOMER'

  // ADMIN and MANAGER can access staff screens unless exact is true.
  const isAuthorized =
    activeRole === role ||
    (!exact && ['ADMIN', 'MANAGER'].includes(activeRole))

  if (isAuthorized) {
    return <>{children}</>
  }

  return (
    <div className="page role-guard-page">
      <div className="role-guard-card">
        <h2>Access Restricted (403)</h2>
        <p>
          This screen requires <strong>{role}</strong> privileges.
          Your current account role is{' '}
          <span className="role-badge">{activeRole}</span>.
        </p>
        <p
          className="hint"
          style={{
            marginTop: '12px',
            color: 'rgba(31,27,22,0.7)',
          }}
        >
          Please log in with an authorized staff account or contact
          an administrator.
        </p>
        <div className="role-guard-actions">
          <Link to="/" className="primary-button">
            Return to Home
          </Link>
        </div>
      </div>
    </div>
  )
}
