import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { useCart } from '../cart-context'
import { useAuth } from '../auth-context'
import '../styles/cart.css'

export default function Cart() {
  const { items, totalCount, subtotal, taxAmount, totalAmount, updateQuantity, removeFromCart, updateNote, clearCart } = useCart()
  const { user } = useAuth()

  const [orderType, setOrderType] = useState<'DINE_IN' | 'TAKEAWAY'>('DINE_IN')
  const [tableNumber, setTableNumber] = useState('')
  const [customerName, setCustomerName] = useState(user?.name || '')
  const [phone, setPhone] = useState('')
  const [generalNote, setGeneralNote] = useState('')
  const [placedOrder, setPlacedOrder] = useState<{
    code: string
    orderType: string
    tableNumber?: string
    customerName: string
    totalAmount: number
    itemCount: number
  } | null>(null)

  function handleCheckout(e: FormEvent) {
    e.preventDefault()
    if (items.length === 0) return

    const simulatedCode = 'ORD-' + new Date().toISOString().slice(0, 10).replace(/-/g, '') + '-' + Math.floor(1000 + Math.random() * 9000)
    
    setPlacedOrder({
      code: simulatedCode,
      orderType,
      tableNumber: orderType === 'DINE_IN' ? (tableNumber || 'Unassigned') : undefined,
      customerName: customerName.trim() || 'Guest Customer',
      totalAmount,
      itemCount: totalCount,
    })

    clearCart()
  }

  return (
    <div className="page cart-page">
      <div className="cart-container">
        {/* Breadcrumb / Top Bar */}
        <div className="cart-header">
          <div>
            <span className="eyebrow">YOUR TRAY</span>
            <h1>Shopping Cart</h1>
            <p className="page-desc">Review your selected items and configure your order.</p>
          </div>
          {items.length > 0 && (
            <button type="button" className="btn-ghost-sm" onClick={clearCart} title="Remove all items from cart">
              Clear All ({totalCount})
            </button>
          )}
        </div>

        {/* Empty State */}
        {items.length === 0 && !placedOrder && (
          <div className="cart-empty-state">
            <div className="empty-cart-icon" aria-hidden="true">🛒</div>
            <h2>Your cart is empty</h2>
            <p>Looks like you haven't added any dishes yet. Explore our mouth-watering burgers, chicken, and sides.</p>
            <Link to="/menu" className="primary-button" style={{ marginTop: '16px' }}>
              Explore Menu <span>→</span>
            </Link>
          </div>
        )}

        {/* Order Confirmed Success Card */}
        {placedOrder && (
          <div className="cart-success-card">
            <div className="success-badge">✓ ORDER PLACED (STAGED)</div>
            <h2>Thank you for your order!</h2>
            <p className="success-code">Order Code: <strong>{placedOrder.code}</strong></p>
            <div className="order-summary-box">
              <div><strong>Type:</strong> {placedOrder.orderType === 'DINE_IN' ? `Dine-in (Table ${placedOrder.tableNumber})` : 'Takeaway'}</div>
              <div><strong>Customer:</strong> {placedOrder.customerName}</div>
              <div><strong>Items:</strong> {placedOrder.itemCount} items</div>
              <div><strong>Total:</strong> {placedOrder.totalAmount.toLocaleString('vi-VN')}₫ (incl. 8% VAT)</div>
            </div>
            <p className="note-alert">
              💡 <em>Note: This order was simulated in the frontend. Backend & database persistence will be connected in the next phase!</em>
            </p>
            <div style={{ display: 'flex', gap: '12px', marginTop: '20px' }}>
              <button type="button" className="secondary-button" onClick={() => setPlacedOrder(null)}>
                Start New Order
              </button>
              <Link to="/menu" className="primary-button">
                Back to Menu
              </Link>
            </div>
          </div>
        )}

        {/* Active Cart Layout */}
        {items.length > 0 && (
          <div className="cart-grid">
            {/* Left: Items List */}
            <div className="cart-items-column">
              <div className="cart-items-list">
                {items.map(item => {
                  const lineTotal = item.price * item.quantity
                  return (
                    <article className="cart-item-card" key={item.id}>
                      <div className="cart-item-main">
                        {item.imageUrl ? (
                          <img src={item.imageUrl} alt={item.name} className="cart-item-img" />
                        ) : (
                          <div className="cart-item-placeholder" aria-hidden="true">🍔</div>
                        )}

                        <div className="cart-item-details">
                          <div className="cart-item-title-row">
                            <h3>{item.name}</h3>
                            <button
                              type="button"
                              className="btn-remove-item"
                              onClick={() => removeFromCart(item.id)}
                              aria-label={`Remove ${item.name} from cart`}
                              title="Remove item"
                            >
                              ✕
                            </button>
                          </div>

                          <div className="cart-item-unit-price">
                            {item.price.toLocaleString('vi-VN')}₫ each
                          </div>

                          <div className="cart-item-actions">
                            {/* Quantity Stepper */}
                            <div className="cart-stepper" role="group" aria-label={`Quantity for ${item.name}`}>
                              <button
                                type="button"
                                className="stepper-btn"
                                onClick={() => updateQuantity(item.id, -1)}
                                aria-label="Decrease quantity"
                              >
                                −
                              </button>
                              <span className="stepper-val">{item.quantity}</span>
                              <button
                                type="button"
                                className="stepper-btn"
                                onClick={() => updateQuantity(item.id, 1)}
                                aria-label="Increase quantity"
                              >
                                +
                              </button>
                            </div>

                            <div className="cart-line-total">
                              {lineTotal.toLocaleString('vi-VN')}₫
                            </div>
                          </div>

                          {/* Item Note */}
                          <input
                            type="text"
                            className="cart-item-note-input"
                            value={item.note || ''}
                            onChange={e => updateNote(item.id, e.target.value)}
                            placeholder="Special requests (e.g. no pickles, extra sauce)..."
                            maxLength={100}
                          />
                        </div>
                      </div>
                    </article>
                  )
                })}
              </div>
            </div>

            {/* Right: Checkout & Summary */}
            <div className="cart-summary-column">
              <form onSubmit={handleCheckout} className="cart-summary-card">
                <h2>Order Summary</h2>

                {/* Dine-in vs Takeaway Toggle */}
                <div className="order-type-tabs">
                  <button
                    type="button"
                    className={`order-type-btn ${orderType === 'DINE_IN' ? 'active' : ''}`}
                    onClick={() => setOrderType('DINE_IN')}
                  >
                    🍽️ Dine-in
                  </button>
                  <button
                    type="button"
                    className={`order-type-btn ${orderType === 'TAKEAWAY' ? 'active' : ''}`}
                    onClick={() => setOrderType('TAKEAWAY')}
                  >
                    🛍️ Takeaway
                  </button>
                </div>

                <div className="summary-fields">
                  {orderType === 'DINE_IN' && (
                    <div className="form-group">
                      <label htmlFor="cart-table">Table Number (Optional)</label>
                      <input
                        id="cart-table"
                        type="text"
                        className="input"
                        placeholder="e.g. T03"
                        value={tableNumber}
                        onChange={e => setTableNumber(e.target.value)}
                        maxLength={10}
                      />
                    </div>
                  )}

                  <div className="form-group">
                    <label htmlFor="cart-name">Contact Name</label>
                    <input
                      id="cart-name"
                      type="text"
                      className="input"
                      placeholder="Your name"
                      value={customerName}
                      onChange={e => setCustomerName(e.target.value)}
                      required
                    />
                  </div>

                  <div className="form-group">
                    <label htmlFor="cart-phone">Phone Number (Optional)</label>
                    <input
                      id="cart-phone"
                      type="tel"
                      className="input"
                      placeholder="e.g. 0912345678"
                      value={phone}
                      onChange={e => setPhone(e.target.value)}
                    />
                  </div>

                  <div className="form-group">
                    <label htmlFor="cart-general-note">Order Instructions</label>
                    <input
                      id="cart-general-note"
                      type="text"
                      className="input"
                      placeholder="Delivery or kitchen instructions..."
                      value={generalNote}
                      onChange={e => setGeneralNote(e.target.value)}
                    />
                  </div>
                </div>

                <div className="summary-divider" />

                <div className="summary-totals">
                  <div className="summary-row">
                    <span>Subtotal ({totalCount} items)</span>
                    <strong>{subtotal.toLocaleString('vi-VN')}₫</strong>
                  </div>
                  <div className="summary-row">
                    <span>VAT (8%)</span>
                    <span>{taxAmount.toLocaleString('vi-VN')}₫</span>
                  </div>
                  <div className="summary-row summary-grand-total">
                    <span>Grand Total</span>
                    <strong>{totalAmount.toLocaleString('vi-VN')}₫</strong>
                  </div>
                </div>

                <p className="staging-disclaimer">
                  ℹ️ <em>Database integration will sync orders to PostgreSQL in the next phase.</em>
                </p>

                <button type="submit" className="primary-button cart-checkout-btn">
                  Place Order ({totalAmount.toLocaleString('vi-VN')}₫) <span>→</span>
                </button>
              </form>
            </div>
          </div>
        )}
      </div>
    </div>
  )
}
