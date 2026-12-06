import type { UnpaidOrder } from '../../types/restaurant'

type Props = {
  orders: UnpaidOrder[]
  onOpenPayment: (order: UnpaidOrder) => void
  onCancel: (order: UnpaidOrder) => void
}

export default function UnpaidQueue({ orders, onOpenPayment, onCancel }: Props) {
  const totalPendingRevenue = orders.reduce((sum, o) => sum + o.total, 0)

  return (
    <div className="pos-card unpaid-card">
      <div className="pos-card-header">
        <div>
          <div className="card-title-flex">
            <h3>Unpaid Orders Queue</h3>
            <span className="unpaid-count-badge">{orders.length} Open Bills</span>
          </div>
          <p className="card-subtitle">Pending payment settlement (idx_orders_unpaid)</p>
        </div>
        <div className="unpaid-total-sum">
          <span>Total Pending:</span>
          <strong>{totalPendingRevenue.toLocaleString('vi-VN')}₫</strong>
        </div>
      </div>

      {orders.length === 0 ? (
        <div className="empty-unpaid-state">
          <h4>All Orders Settled</h4>
          <p>No unpaid tickets in queue.</p>
        </div>
      ) : (
        <div className="unpaid-orders-list">
          {orders.map(order => (
            <div key={order.orderId} className="unpaid-order-ticket">
              <div className="ticket-top">
                <div className="ticket-title">
                  <span className="ticket-table-badge">Table {order.tableNumber}</span>
                  <span className="ticket-order-id">#{order.orderId}</span>
                </div>
                <span className="ticket-time">Opened {order.openedAt}</span>
              </div>

              <div className="ticket-items-list">
                {order.items.map((item, idx) => (
                  <div key={idx} className="ticket-item-row">
                    <span>
                      {item.quantity}x {item.name}
                    </span>
                    <span>{(item.price * item.quantity).toLocaleString('vi-VN')}₫</span>
                  </div>
                ))}
              </div>

              <div className="ticket-totals">
                <div className="total-breakdown">
                  <small>Subtotal: {order.subtotal.toLocaleString('vi-VN')}₫ | Tax (8%): {order.tax.toLocaleString('vi-VN')}₫</small>
                  <div className="grand-total-row">
                    <span>Grand Total:</span>
                    <strong className="grand-total-val">{order.total.toLocaleString('vi-VN')}₫</strong>
                  </div>
                </div>
                <div className="ticket-actions">
                  {order.cancellable && (
                    <button
                      type="button"
                      className="cancel-order-btn"
                      onClick={() => onCancel(order)}
                    >
                      Cancel
                    </button>
                  )}
                  <button
                    type="button"
                    className="pay-btn"
                    onClick={() => onOpenPayment(order)}
                  >
                    Settle Bill
                  </button>
                </div>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}
