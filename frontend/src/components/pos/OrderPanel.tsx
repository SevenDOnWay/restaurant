import type { PublicDish } from '../../services/menuService'
import type { RestaurantTable, TableStatus, UnpaidOrder } from '../../types/restaurant'
import { STATUS_LABELS } from './tableStatus'

export type CartLine = { dish: PublicDish; quantity: number }

type Props = {
  table: RestaurantTable | null
  order: UnpaidOrder | null
  cart: CartLine[]
  guests: number
  sending: boolean
  onGuestsChange: (guests: number) => void
  onQuantityChange: (dishId: number, quantity: number) => void
  onSend: () => void
  onPay: () => void
  onCancel: () => void
  onChangeStatus: (status: TableStatus) => void
  onAddDishes: () => void
}

/** Same rate as the backend. The server's amounts are the final ones. */
const TAX_RATE = 0.08

const money = (value: number) => `${value.toLocaleString('vi-VN')}₫`

export default function OrderPanel({
  table, order, cart, guests, sending,
  onGuestsChange, onQuantityChange, onSend, onPay, onCancel, onChangeStatus, onAddDishes,
}: Props) {
  if (!table) {
    return (
      <div className="order-panel">
        <h2>My Order</h2>
        <p className="pos-empty">Select a table to start an order.</p>
      </div>
    )
  }

  const newSubtotal = cart.reduce((sum, l) => sum + l.dish.price * l.quantity, 0)
  const newTax = Math.round(newSubtotal * TAX_RATE * 100) / 100
  const subtotal = (order?.subtotal ?? 0) + newSubtotal
  const tax = (order?.tax ?? 0) + newTax
  const total = (order?.total ?? 0) + newSubtotal + newTax
  const outOfService = table.status === 'OUT_OF_SERVICE'

  return (
    <div className="order-panel">
      <div>
        <h2>My Order</h2>
        <p className="order-sub">Table {table.tableNumber} · {table.zone} · Dine in</p>
      </div>

      {/* A table with an open bill is always occupied, so its status cannot be changed */}
      {!order && (
        <label className="order-field">
          Table status
          <select value={table.status} onChange={e => onChangeStatus(e.target.value as TableStatus)}>
            {(Object.keys(STATUS_LABELS) as TableStatus[]).map(st => (
              <option key={st} value={st}>{STATUS_LABELS[st]}</option>
            ))}
          </select>
        </label>
      )}

      <div className="order-field">
        Guests (max {table.capacity})
        <span className="qty-control">
          <button type="button" aria-label="Fewer guests" disabled={guests <= 1} onClick={() => onGuestsChange(guests - 1)}>−</button>
          <b>{guests}</b>
          <button type="button" aria-label="More guests" disabled={guests >= table.capacity} onClick={() => onGuestsChange(guests + 1)}>+</button>
        </span>
      </div>

      <div className="order-lines">
        {order && (
          <>
            <h4>Sent to kitchen</h4>
            {order.items.map((item, i) => (
              <div key={i} className="order-line sent">
                <span>{item.quantity} × {item.name}</span>
                <span>{money(item.price * item.quantity)}</span>
              </div>
            ))}
          </>
        )}

        {cart.length > 0 && <h4>New items</h4>}
        {cart.map(({ dish, quantity }) => (
          <div key={dish.id} className="order-line">
            <div>
              <strong>{dish.name}</strong>
              <span className="dish-price">{money(dish.price * quantity)}</span>
            </div>
            <span className="qty-control">
              <button type="button" aria-label={`Remove one ${dish.name}`} onClick={() => onQuantityChange(dish.id, quantity - 1)}>−</button>
              <b>{quantity}</b>
              <button type="button" aria-label={`Add one ${dish.name}`} disabled={quantity >= 99} onClick={() => onQuantityChange(dish.id, quantity + 1)}>+</button>
            </span>
          </div>
        ))}

        {!order && cart.length === 0 && <p className="pos-empty">No dishes yet.</p>}
      </div>

      <button type="button" className="order-secondary" disabled={outOfService} onClick={onAddDishes}>
        Add dishes
      </button>

      <dl className="order-totals">
        <div><dt>Subtotal</dt><dd>{money(subtotal)}</dd></div>
        <div><dt>Tax (8%)</dt><dd>{money(tax)}</dd></div>
        <div className="grand"><dt>Total</dt><dd>{money(total)}</dd></div>
      </dl>

      <button type="button" className="order-primary" disabled={cart.length === 0 || sending || outOfService} onClick={onSend}>
        {sending ? 'Sending...' : 'Send to Kitchen'}
      </button>
      {order && (
        <button type="button" className="order-secondary" disabled={cart.length > 0 || sending} onClick={onPay}>
          Continue Payment · {money(order.total)}
        </button>
      )}
      {order && cart.length > 0 && <p className="pos-hint">Send or remove the new items before payment.</p>}
      {order && (
        order.cancellable ? (
          <button type="button" className="order-cancel" disabled={sending} onClick={onCancel}>
            Cancel order
          </button>
        ) : (
          <p className="pos-hint">The kitchen has started this order, so it can no longer be cancelled.</p>
        )
      )}
    </div>
  )
}
