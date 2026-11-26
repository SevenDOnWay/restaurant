import { api } from '../api'

export type Category = { id: number; name: string }

export type MenuItemInput = {
  sku: string
  name: string
  description: string | null
  categoryId: number
  price: number
  costPrice: number
  preparationTimeMinutes: number
  calories: number | null
  vegetarian: boolean
  spiceLevel: number
  available: boolean
  imageUrl: string | null
}

export type MenuItem = MenuItemInput & { id: number; categoryName: string; updatedAt: string }

export type PublicDish = {
  id: number
  name: string
  description: string | null
  category: string
  price: number
  imageUrl: string | null
  vegetarian: boolean
  spiceLevel: number
}

export type Page<T> = { content: T[]; page: number; size: number; totalElements: number; totalPages: number }

export const getPublicMenu = () => api<PublicDish[]>('/menu')
export const getCategories = () => api<Category[]>('/categories')
export const searchMenuItems = (query: URLSearchParams) => api<Page<MenuItem>>(`/menu-items?${query}`)
export const createMenuItem = (data: MenuItemInput) =>
  api<MenuItem>('/menu-items', { method: 'POST', body: JSON.stringify(data) })
export const updateMenuItem = (id: number, data: MenuItemInput) =>
  api<MenuItem>(`/menu-items/${id}`, { method: 'PUT', body: JSON.stringify(data) })
export const deleteMenuItem = (id: number) => api<void>(`/menu-items/${id}`, { method: 'DELETE' })
