import { createContext, useContext } from 'react'

export type CartItem = {
  id: number | string
  name: string
  price: number
  imageUrl?: string | null
  category?: string
  quantity: number
  note?: string
}

export type CartContextValue = {
  items: CartItem[]
  totalCount: number
  subtotal: number
  taxAmount: number
  totalAmount: number
  addToCart: (dish: { id: number | string; name: string; price: number; imageUrl?: string | null; category?: string }, qty?: number) => void
  updateQuantity: (id: number | string, delta: number) => void
  removeFromCart: (id: number | string) => void
  updateNote: (id: number | string, note: string) => void
  clearCart: () => void
  refreshCart?: () => Promise<void>
}

export const CartContext = createContext<CartContextValue | null>(null)

export function useCart(): CartContextValue {
  const ctx = useContext(CartContext)
  if (!ctx) {
    throw new Error('useCart must be used within a CartProvider')
  }
  return ctx
}
