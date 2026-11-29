type FilterStatus = 'ALL_ACTIVE' | 'QUEUED' | 'COOKING' | 'READY'
type FilterType = 'ALL' | 'DINE_IN' | 'TAKEAWAY' | 'DELIVERY'

type Props = {
  statusFilter: FilterStatus
  typeFilter: FilterType
  onStatusChange: (status: FilterStatus) => void
  onTypeChange: (type: FilterType) => void
}

export default function KitchenFilters({
  statusFilter,
  typeFilter,
  onStatusChange,
  onTypeChange,
}: Props) {
  return (
    <div className="kds-filter-bar">
      <div className="filter-pill-group">
        {[
          { id: 'ALL_ACTIVE', label: 'All Active Tickets' },
          { id: 'QUEUED', label: 'Has Queued Items' },
          { id: 'COOKING', label: 'Currently Cooking' },
          { id: 'READY', label: 'Completed / Ready' },
        ].map(item => (
          <button
            key={item.id}
            type="button"
            className={`kds-filter-btn ${statusFilter === item.id ? 'active' : ''}`}
            onClick={() => onStatusChange(item.id as FilterStatus)}
          >
            {item.label}
          </button>
        ))}
      </div>

      <div className="filter-pill-group type-group">
        {[
          { id: 'ALL', label: 'All Types' },
          { id: 'DINE_IN', label: 'Dine-In' },
          { id: 'TAKEAWAY', label: 'Takeaway' },
          { id: 'DELIVERY', label: 'Delivery' },
        ].map(item => (
          <button
            key={item.id}
            type="button"
            className={`kds-filter-btn ${typeFilter === item.id ? 'active' : ''}`}
            onClick={() => onTypeChange(item.id as FilterType)}
          >
            {item.label}
          </button>
        ))}
      </div>
    </div>
  )
}
