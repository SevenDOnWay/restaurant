import { api } from '../api'
import type { UserRole } from '../auth-context'
import type { Page } from './menuService'

export type StaffRole = Exclude<UserRole, 'CUSTOMER'>

export type AdminUser = {
  id: number
  username: string
  name: string
  email: string
  role: UserRole
  active: boolean
  createdAt: string
  updatedAt: string
}

export type CreateStaffInput = { name: string; email: string; password: string; role: StaffRole }

export const STAFF_ROLES: StaffRole[] = ['ADMIN', 'MANAGER', 'CASHIER', 'COOK']
export const ALL_ROLES: UserRole[] = [...STAFF_ROLES, 'CUSTOMER']

export const searchUsers = (query: URLSearchParams) => api<Page<AdminUser>>(`/admin/users?${query}`)
export const createStaff = (data: CreateStaffInput) =>
  api<AdminUser>('/admin/users', { method: 'POST', body: JSON.stringify(data) })
export const changeUserRole = (id: number, role: UserRole) =>
  api<AdminUser>(`/admin/users/${id}/role`, { method: 'PATCH', body: JSON.stringify({ role }) })
export const deactivateUser = (id: number) => api<AdminUser>(`/admin/users/${id}/deactivate`, { method: 'PATCH' })
export const reactivateUser = (id: number) => api<AdminUser>(`/admin/users/${id}/reactivate`, { method: 'PATCH' })
