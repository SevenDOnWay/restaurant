import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { useAuth, type UserRole } from '../auth-context'
import ConfirmDialog from '../components/ConfirmDialog'
import StaffForm from '../components/admin/StaffForm'
import type { Page } from '../services/menuService'
import {
  ALL_ROLES, changeUserRole, deactivateUser, reactivateUser, searchUsers, type AdminUser,
} from '../services/userAdminService'
import '../styles/inventory.css'

const formatDate = (iso: string) =>
  new Date(iso).toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' })

const emptyFilters = { keyword: '', role: '', active: '' }
type Sort = { field: string; dir: 'asc' | 'desc' }
type Pending =
  | { kind: 'deactivate'; user: AdminUser }
  | { kind: 'reactivate'; user: AdminUser }
  | { kind: 'role'; user: AdminUser; role: UserRole }

export default function UserManagement() {
  const { user: me } = useAuth()
  const [data, setData] = useState<Page<AdminUser> | null>(null)
  const [filters, setFilters] = useState(emptyFilters)
  const [sort, setSort] = useState<Sort>({ field: 'createdAt', dir: 'desc' })
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(10)
  const [version, setVersion] = useState(0)

  const [creating, setCreating] = useState(false)
  const [pending, setPending] = useState<Pending | null>(null)
  const [busy, setBusy] = useState(false)
  const [toast, setToast] = useState('')
  const [error, setError] = useState('')

  const query = useCallback(() => {
    const q = new URLSearchParams({ page: String(page), size: String(size), sort: `${sort.field}:${sort.dir}` })
    Object.entries(filters).forEach(([key, value]) => { if (value) q.set(key, value) })
    return q
  }, [filters, sort, page, size])

  useEffect(() => {
    let cancelled = false
    const timer = setTimeout(() => {
      searchUsers(query())
        .then(result => {
          if (cancelled) return
          if (result.content.length === 0 && result.page > 0) setPage(result.page - 1)
          setData(result)
          setError('')
        })
        .catch((e: Error) => { if (!cancelled) setError(e.message) })
    }, 300)
    return () => { cancelled = true; clearTimeout(timer) }
  }, [query, version])

  useEffect(() => {
    if (!toast) return
    const timer = setTimeout(() => setToast(''), 3500)
    return () => clearTimeout(timer)
  }, [toast])

  const refresh = () => setVersion(v => v + 1)

  function setFilter(key: keyof typeof emptyFilters, value: string) {
    setFilters(f => ({ ...f, [key]: value }))
    setPage(0)
  }

  function toggleSort(field: string) {
    setSort(s => (s.field === field ? { field, dir: s.dir === 'asc' ? 'desc' : 'asc' } : { field, dir: 'asc' }))
    setPage(0)
  }

  async function confirm() {
    if (!pending) return
    setBusy(true)
    try {
      if (pending.kind === 'deactivate') await deactivateUser(pending.user.id)
      else if (pending.kind === 'reactivate') await reactivateUser(pending.user.id)
      else await changeUserRole(pending.user.id, pending.role)
      setToast(
        pending.kind === 'role' ? `${pending.user.name} is now ${pending.role}`
          : pending.kind === 'deactivate' ? `${pending.user.name} was deactivated`
          : `${pending.user.name} was reactivated`,
      )
      setError('')
      refresh()
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setPending(null)
      setBusy(false)
    }
  }

  const header = (field: string, label: string) => (
    <th className="sortable-th" aria-sort={sort.field === field ? (sort.dir === 'asc' ? 'ascending' : 'descending') : 'none'}>
      <button type="button" className="th-button" onClick={() => toggleSort(field)}>
        {label}
        {sort.field === field && <span className="sort-indicator">{sort.dir === 'asc' ? '▲' : '▼'}</span>}
      </button>
    </th>
  )

  const first = data && data.totalElements > 0 ? data.page * data.size + 1 : 0
  const last = data ? data.page * data.size + data.content.length : 0

  return (
    <div className="page inventory-page">
      <div className="inventory-top-bar">
        <div>
          <span className="eyebrow">ADMINISTRATION | ACCESS CONTROL</span>
          <h1>Users</h1>
          <p className="page-desc">
            Create staff accounts, change roles and deactivate accounts. Deactivated users cannot log in.
          </p>
        </div>
        <div className="top-bar-actions">
          <Link to="/admin" className="secondary-button">Back to Dashboard</Link>
          <button type="button" className="primary-button" onClick={() => setCreating(true)}>+ Create staff account</button>
        </div>
      </div>

      <div className="inventory-controls-card">
        <div className="ing-filters">
          <label>Search
            <input type="search" className="inv-search-input" placeholder="Name, email or username"
              value={filters.keyword} onChange={e => setFilter('keyword', e.target.value)} />
          </label>
          <label>Role
            <select className="inv-select" value={filters.role} onChange={e => setFilter('role', e.target.value)}>
              <option value="">All</option>
              {ALL_ROLES.map(r => <option key={r}>{r}</option>)}
            </select>
          </label>
          <label>Status
            <select className="inv-select" value={filters.active} onChange={e => setFilter('active', e.target.value)}>
              <option value="">All</option><option value="true">Active</option><option value="false">Deactivated</option>
            </select>
          </label>
          <button type="button" className="btn-ghost-sm" onClick={() => { setFilters(emptyFilters); setPage(0) }}>
            Clear filters
          </button>
        </div>
      </div>

      {error && (
        <div className="dash-error-panel" role="alert">
          <p className="dash-error-message">{error}</p>
          <button type="button" className="primary-button" onClick={refresh}>Retry</button>
        </div>
      )}

      <div className="inv-table-card">
        <div className="inv-table-card-header"><h3>User list</h3></div>
        <div className="table-responsive">
          <table className="inv-table">
            <thead>
              <tr>
                {header('name', 'Name')}
                {header('email', 'Email')}
                <th>Role</th>
                {header('active', 'Status')}
                {header('createdAt', 'Created')}
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {!data && !error && Array.from({ length: 6 }, (_, i) => (
                <tr key={i} className="skeleton-row" aria-hidden="true"><td colSpan={6}><span /></td></tr>
              ))}
              {data?.content.length === 0 && (
                <tr><td colSpan={6} className="empty-inventory-state">
                  <strong>No users match these filters.</strong>
                </td></tr>
              )}
              {data?.content.map(u => {
                const isMe = u.email.toLowerCase() === me?.email.toLowerCase()
                return (
                  <tr key={u.id} className={u.active ? '' : 'row-inactive'}>
                    <td>
                      <strong>{u.name}</strong>{isMe && <small> (you)</small>}
                      <div className="sub-text">@{u.username}</div>
                    </td>
                    <td>{u.email}</td>
                    <td>
                      <select className="inv-select" aria-label={`Role of ${u.name}`} value={u.role} disabled={isMe}
                        onChange={e => setPending({ kind: 'role', user: u, role: e.target.value as UserRole })}>
                        {ALL_ROLES.map(r => <option key={r}>{r}</option>)}
                      </select>
                    </td>
                    <td>
                      <span className={`status-pill ${u.active ? 'pill-ok' : 'pill-out'}`}>
                        {u.active ? 'ACTIVE' : 'DEACTIVATED'}
                      </span>
                    </td>
                    <td>{formatDate(u.createdAt)}</td>
                    <td>
                      <div className="row-actions">
                        {u.active
                          ? <button type="button" className="quick-amount-btn danger" disabled={isMe}
                              onClick={() => setPending({ kind: 'deactivate', user: u })}>Deactivate</button>
                          : <button type="button" className="quick-amount-btn"
                              onClick={() => setPending({ kind: 'reactivate', user: u })}>Reactivate</button>}
                      </div>
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>

        <div className="table-footer">
          <span>Showing {first}–{last} of {data?.totalElements ?? 0}</span>
          <label>Per page
            <select className="inv-select" value={size} onChange={e => { setSize(Number(e.target.value)); setPage(0) }}>
              {[10, 20, 50, 100].map(n => <option key={n}>{n}</option>)}
            </select>
          </label>
          <div className="pager">
            <button type="button" className="btn-ghost-sm" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button>
            <span>Page {data && data.totalPages > 0 ? page + 1 : 0} of {data?.totalPages ?? 0}</span>
            <button type="button" className="btn-ghost-sm" disabled={!data || page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>Next</button>
          </div>
        </div>
      </div>

      {creating && (
        <StaffForm onClose={() => setCreating(false)}
          onSaved={name => { setCreating(false); setToast(`Created account for ${name}`); refresh() }} />
      )}
      {pending && (
        <ConfirmDialog
          title={pending.kind === 'role' ? `Change role of ${pending.user.name}?`
            : pending.kind === 'deactivate' ? `Deactivate ${pending.user.name}?` : `Reactivate ${pending.user.name}?`}
          confirmLabel={pending.kind === 'role' ? 'Change role' : pending.kind === 'deactivate' ? 'Deactivate' : 'Reactivate'}
          danger={pending.kind === 'deactivate'} busy={busy} onConfirm={confirm} onCancel={() => setPending(null)}>
          <p>
            {pending.kind === 'role' && `Role changes from ${pending.user.role} to ${pending.role}. Their sessions are signed out.`}
            {pending.kind === 'deactivate' && 'They will be signed out and cannot log in until reactivated.'}
            {pending.kind === 'reactivate' && 'They will be able to log in again.'}
          </p>
        </ConfirmDialog>
      )}

      {toast && <p className="inv-toast" role="status">{toast}</p>}
    </div>
  )
}
