// Mock data matching backend database schema and views

export type PaymentMethod = 'CASH' | 'CARD' | 'BANK_TRANSFER' | 'E_WALLET'

export type DailyRevenueRecord = {
  date: string
  totalRevenue: number
  orderCount: number
  byMethod: Record<PaymentMethod, number>
}

export type BestSellerItem = {
  id: string
  name: string
  category: string
  image: string
  price: number
  unitsSold: number
  totalRevenue: number
}

export type LowStockItem = {
  id: string
  itemName: string
  category: string
  stockQuantity: number
  reorderLevel: number
  unit: string
  supplier: string
  lastRestocked: string
}

export type MenuItemRating = {
  menuItemId: string
  dishName: string
  category: string
  image: string
  price: string
  avgRating: number
  totalReviews: number
  fiveStarPercent: number
  tags: string[]
}

export type TableStatus = 'AVAILABLE' | 'OCCUPIED' | 'RESERVED' | 'OUT_OF_SERVICE'

export type RestaurantTable = {
  id: string
  tableNumber: string
  capacity: number
  zone: 'Indoor Main' | 'Terrace' | 'VIP Room'
  status: TableStatus
  currentGuests?: number
  seatedAt?: string // ISO or time string
  currentOrderTotal?: number
  unpaidOrderId?: string
}

export type ReservationItem = {
  id: string
  customerName: string
  phone: string
  time: string
  date: string
  guests: number
  zone: string
  tableNumber?: string
  status: 'CONFIRMED' | 'SEATED' | 'CANCELLED'
}

export type UnpaidOrder = {
  orderId: string
  tableNumber: string
  openedAt: string
  items: Array<{ name: string; quantity: number; price: number }>
  subtotal: number
  tax: number
  total: number
  waiterName: string
}

export type KitchenItemStatus = 'QUEUED' | 'COOKING' | 'READY'

export type KitchenLineItem = {
  id: string
  dishName: string
  quantity: number
  modifiers?: string
  status: KitchenItemStatus
  startedAt?: string
}

export type KitchenTicket = {
  ticketId: string
  orderId: string
  tableNumber: string
  orderType: 'DINE_IN' | 'TAKEAWAY'
  createdAt: string // e.g. "12:15"
  elapsedMinutes: number
  urgency: 'NORMAL' | 'WARN' | 'RUSH'
  serverName: string
  items: KitchenLineItem[]
}

// ------------------- INITIAL SEED DATA -------------------

export const initialDailyRevenue: DailyRevenueRecord[] = [
  {
    date: '2026-11-05',
    totalRevenue: 18450000,
    orderCount: 142,
    byMethod: { CASH: 5500000, CARD: 8200000, BANK_TRANSFER: 2750000, E_WALLET: 2000000 },
  },
  {
    date: '2026-11-06',
    totalRevenue: 21300000,
    orderCount: 165,
    byMethod: { CASH: 6100000, CARD: 9500000, BANK_TRANSFER: 3200000, E_WALLET: 2500000 },
  },
  {
    date: '2026-11-07',
    totalRevenue: 28900000,
    orderCount: 210,
    byMethod: { CASH: 8200000, CARD: 12800000, BANK_TRANSFER: 4500000, E_WALLET: 3400000 },
  },
  {
    date: '2026-11-08',
    totalRevenue: 34500000,
    orderCount: 258,
    byMethod: { CASH: 9800000, CARD: 15700000, BANK_TRANSFER: 5200000, E_WALLET: 3800000 },
  },
  {
    date: '2026-11-09',
    totalRevenue: 19800000,
    orderCount: 154,
    byMethod: { CASH: 5800000, CARD: 8900000, BANK_TRANSFER: 3100000, E_WALLET: 2000000 },
  },
  {
    date: '2026-11-10',
    totalRevenue: 23400000,
    orderCount: 178,
    byMethod: { CASH: 6800000, CARD: 10600000, BANK_TRANSFER: 3600000, E_WALLET: 2400000 },
  },
  {
    date: '2026-11-11',
    totalRevenue: 26850000,
    orderCount: 195,
    byMethod: { CASH: 7900000, CARD: 12200000, BANK_TRANSFER: 4150000, E_WALLET: 2600000 },
  },
]

export const initialBestSellers: BestSellerItem[] = [
  {
    id: 'bs-1',
    name: 'Classic Cheeseburger',
    category: 'Burgers',
    image: 'https://images.unsplash.com/photo-1568901346375-23c9450c58cd?auto=format&fit=crop&w=400&q=80',
    price: 59000,
    unitsSold: 584,
    totalRevenue: 34456000,
  },
  {
    id: 'bs-2',
    name: 'Crispy Fried Chicken (2 pcs)',
    category: 'Chicken',
    image: 'https://images.unsplash.com/photo-1626082927389-6cd097cdc6ec?auto=format&fit=crop&w=400&q=80',
    price: 49000,
    unitsSold: 512,
    totalRevenue: 25088000,
  },
  {
    id: 'bs-3',
    name: 'Double Bacon Burger',
    category: 'Burgers',
    image: 'https://images.unsplash.com/photo-1553979459-d2229ba7433a?auto=format&fit=crop&w=400&q=80',
    price: 79000,
    unitsSold: 396,
    totalRevenue: 31284000,
  },
  {
    id: 'bs-4',
    name: 'Golden Truffle French Fries',
    category: 'Sides',
    image: 'https://images.unsplash.com/photo-1573080496219-bb080dd4f877?auto=format&fit=crop&w=400&q=80',
    price: 29000,
    unitsSold: 470,
    totalRevenue: 13630000,
  },
  {
    id: 'bs-5',
    name: 'Strawberry Milkshake Deluxe',
    category: 'Drinks',
    image: 'https://images.unsplash.com/photo-1572490122747-3968b75cc699?auto=format&fit=crop&w=400&q=80',
    price: 35000,
    unitsSold: 340,
    totalRevenue: 11900000,
  },
]

export const initialLowStockList: LowStockItem[] = [
  {
    id: 'inv-1',
    itemName: 'Brioche Burger Buns',
    category: 'Bakery',
    stockQuantity: 18,
    reorderLevel: 60,
    unit: 'packs (12 buns)',
    supplier: 'Artisan Bakery Co.',
    lastRestocked: '2026-11-09',
  },
  {
    id: 'inv-2',
    itemName: 'Cheddar Cheese Slices',
    category: 'Dairy',
    stockQuantity: 24,
    reorderLevel: 80,
    unit: 'packs',
    supplier: 'Greenfield Dairy',
    lastRestocked: '2026-11-08',
  },
  {
    id: 'inv-3',
    itemName: 'Fresh Chicken Drumsticks',
    category: 'Meat & Poultry',
    stockQuantity: 14,
    reorderLevel: 45,
    unit: 'kg',
    supplier: 'Hometown Farms',
    lastRestocked: '2026-11-10',
  },
  {
    id: 'inv-4',
    itemName: 'Truffle Aioli Sauce',
    category: 'Condiments',
    stockQuantity: 5,
    reorderLevel: 20,
    unit: 'bottles (1L)',
    supplier: 'FlavorCraft Sauces',
    lastRestocked: '2026-11-06',
  },
  {
    id: 'inv-5',
    itemName: 'French Fry Potatoes (Shoestring)',
    category: 'Frozen Foods',
    stockQuantity: 22,
    reorderLevel: 50,
    unit: 'bags (5kg)',
    supplier: 'Golden Harvest',
    lastRestocked: '2026-11-07',
  },
  {
    id: 'inv-6',
    itemName: 'Premium Angus Beef Patties',
    category: 'Meat & Poultry',
    stockQuantity: 95,
    reorderLevel: 60,
    unit: 'patties',
    supplier: 'Valley Prime Meats',
    lastRestocked: '2026-11-11',
  },
  {
    id: 'inv-7',
    itemName: 'Pure Canola Frying Oil',
    category: 'Pantry',
    stockQuantity: 40,
    reorderLevel: 25,
    unit: 'jugs (18L)',
    supplier: 'Metro Wholesale',
    lastRestocked: '2026-11-08',
  },
  {
    id: 'inv-8',
    itemName: 'Crisp Romaine Lettuce',
    category: 'Produce',
    stockQuantity: 12,
    reorderLevel: 30,
    unit: 'crates',
    supplier: 'Sunny Valley Farms',
    lastRestocked: '2026-11-10',
  },
  {
    id: 'inv-9',
    itemName: 'Smoked Streaky Bacon',
    category: 'Meat & Poultry',
    stockQuantity: 8,
    reorderLevel: 35,
    unit: 'kg',
    supplier: 'Black Forest Smokehouse',
    lastRestocked: '2026-11-05',
  },
  {
    id: 'inv-10',
    itemName: 'Sweet Milkshake Base',
    category: 'Dairy',
    stockQuantity: 65,
    reorderLevel: 40,
    unit: 'cartons',
    supplier: 'Greenfield Dairy',
    lastRestocked: '2026-11-11',
  },
]

export const initialMenuItemRatings: MenuItemRating[] = [
  {
    menuItemId: 'rate-1',
    dishName: 'Classic Cheeseburger',
    category: 'Burgers',
    image: 'https://images.unsplash.com/photo-1568901346375-23c9450c58cd?auto=format&fit=crop&w=400&q=80',
    price: '59,000₫',
    avgRating: 4.85,
    totalReviews: 246,
    fiveStarPercent: 91,
    tags: ['Juicy patty', 'Fresh buns', 'Comforting'],
  },
  {
    menuItemId: 'rate-2',
    dishName: 'Crispy Fried Chicken',
    category: 'Chicken',
    image: 'https://images.unsplash.com/photo-1626082927389-6cd097cdc6ec?auto=format&fit=crop&w=400&q=80',
    price: '49,000₫',
    avgRating: 4.92,
    totalReviews: 318,
    fiveStarPercent: 95,
    tags: ['Extremely crunchy', 'Moist inside', 'Hot'],
  },
  {
    menuItemId: 'rate-3',
    dishName: 'Double Bacon Burger',
    category: 'Burgers',
    image: 'https://images.unsplash.com/photo-1553979459-d2229ba7433a?auto=format&fit=crop&w=400&q=80',
    price: '79,000₫',
    avgRating: 4.78,
    totalReviews: 182,
    fiveStarPercent: 88,
    tags: ['Smoky bacon', 'Generous portion'],
  },
  {
    menuItemId: 'rate-4',
    dishName: 'Golden Truffle French Fries',
    category: 'Sides',
    image: 'https://images.unsplash.com/photo-1573080496219-bb080dd4f877?auto=format&fit=crop&w=400&q=80',
    price: '29,000₫',
    avgRating: 4.65,
    totalReviews: 140,
    fiveStarPercent: 84,
    tags: ['Great aroma', 'Crispy'],
  },
  {
    menuItemId: 'rate-5',
    dishName: 'Fresh Garden Salad',
    category: 'Sides',
    image: 'https://images.unsplash.com/photo-1512621776951-a57141f2eefd?auto=format&fit=crop&w=400&q=80',
    price: '35,000₫',
    avgRating: 4.40,
    totalReviews: 89,
    fiveStarPercent: 76,
    tags: ['Fresh crisp lettuce', 'Light dressing'],
  },
]

export const initialTables: RestaurantTable[] = [
  { id: 't-1', tableNumber: 'T01', capacity: 2, zone: 'Indoor Main', status: 'OCCUPIED', currentGuests: 2, seatedAt: '12:10', currentOrderTotal: 167000, unpaidOrderId: 'ord-101' },
  { id: 't-2', tableNumber: 'T02', capacity: 2, zone: 'Indoor Main', status: 'AVAILABLE' },
  { id: 't-3', tableNumber: 'T03', capacity: 4, zone: 'Indoor Main', status: 'OCCUPIED', currentGuests: 3, seatedAt: '12:25', currentOrderTotal: 245000, unpaidOrderId: 'ord-102' },
  { id: 't-4', tableNumber: 'T04', capacity: 4, zone: 'Indoor Main', status: 'RESERVED', seatedAt: '13:00' },
  { id: 't-5', tableNumber: 'T05', capacity: 6, zone: 'Indoor Main', status: 'AVAILABLE' },
  { id: 't-6', tableNumber: 'T06', capacity: 6, zone: 'Indoor Main', status: 'OCCUPIED', currentGuests: 5, seatedAt: '11:55', currentOrderTotal: 412000, unpaidOrderId: 'ord-103' },
  { id: 't-7', tableNumber: 'T07', capacity: 4, zone: 'Terrace', status: 'AVAILABLE' },
  { id: 't-8', tableNumber: 'T08', capacity: 4, zone: 'Terrace', status: 'OCCUPIED', currentGuests: 4, seatedAt: '12:35', currentOrderTotal: 198000, unpaidOrderId: 'ord-104' },
  { id: 't-9', tableNumber: 'T09', capacity: 2, zone: 'Terrace', status: 'OUT_OF_SERVICE' },
  { id: 't-10', tableNumber: 'T10', capacity: 8, zone: 'VIP Room', status: 'RESERVED', seatedAt: '13:30' },
  { id: 't-11', tableNumber: 'T11', capacity: 8, zone: 'VIP Room', status: 'AVAILABLE' },
]

export const initialReservations: ReservationItem[] = [
  { id: 'res-1', customerName: 'Nguyen Van An', phone: '0901234567', time: '12:45', date: 'Today', guests: 2, zone: 'Indoor Main', tableNumber: 'T04', status: 'CONFIRMED' },
  { id: 'res-2', customerName: 'Le Thi Mai', phone: '0912345678', time: '13:00', date: 'Today', guests: 4, zone: 'Terrace', status: 'CONFIRMED' },
  { id: 'res-3', customerName: 'Tran Minh Tu', phone: '0987654321', time: '13:30', date: 'Today', guests: 8, zone: 'VIP Room', tableNumber: 'T10', status: 'CONFIRMED' },
  { id: 'res-4', customerName: 'Pham Hoang Nam', phone: '0933221100', time: '11:45', date: 'Today', guests: 3, zone: 'Indoor Main', tableNumber: 'T03', status: 'SEATED' },
  { id: 'res-5', customerName: 'Doan Bao Ngoc', phone: '0944556677', time: '18:30', date: 'Today', guests: 4, zone: 'Indoor Main', status: 'CONFIRMED' },
]

export const initialUnpaidOrders: UnpaidOrder[] = [
  {
    orderId: 'ord-101',
    tableNumber: 'T01',
    openedAt: '12:10',
    waiterName: 'Sarah',
    items: [
      { name: 'Classic Cheeseburger', quantity: 2, price: 59000 },
      { name: 'Golden French Fries', quantity: 1, price: 29000 },
      { name: 'Iced Lemon Tea', quantity: 2, price: 25000 },
    ],
    subtotal: 197000,
    tax: 15760,
    total: 212760,
  },
  {
    orderId: 'ord-102',
    tableNumber: 'T03',
    openedAt: '12:25',
    waiterName: 'David',
    items: [
      { name: 'Double Bacon Burger', quantity: 1, price: 79000 },
      { name: 'Crispy Fried Chicken', quantity: 2, price: 49000 },
      { name: 'Strawberry Milkshake', quantity: 2, price: 35000 },
    ],
    subtotal: 247000,
    tax: 19760,
    total: 266760,
  },
  {
    orderId: 'ord-103',
    tableNumber: 'T06',
    openedAt: '11:55',
    waiterName: 'Alex',
    items: [
      { name: 'Classic Cheeseburger', quantity: 3, price: 59000 },
      { name: 'Double Bacon Burger', quantity: 2, price: 79000 },
      { name: 'Crispy Fried Chicken', quantity: 2, price: 49000 },
      { name: 'Golden French Fries', quantity: 3, price: 29000 },
    ],
    subtotal: 520000,
    tax: 41600,
    total: 561600,
  },
]

export const initialKitchenTickets: KitchenTicket[] = [
  {
    ticketId: 'K-201',
    orderId: 'ord-104',
    tableNumber: 'T08',
    orderType: 'DINE_IN',
    createdAt: '12:35',
    elapsedMinutes: 4,
    urgency: 'NORMAL',
    serverName: 'Jenny',
    items: [
      { id: 'ki-1', dishName: 'Classic Cheeseburger', quantity: 2, modifiers: 'No pickles on one', status: 'QUEUED' },
      { id: 'ki-2', dishName: 'Golden French Fries', quantity: 2, modifiers: 'Extra crispy', status: 'COOKING' },
    ],
  },
  {
    ticketId: 'K-202',
    orderId: 'ord-102',
    tableNumber: 'T03',
    orderType: 'DINE_IN',
    createdAt: '12:25',
    elapsedMinutes: 14,
    urgency: 'WARN',
    serverName: 'David',
    items: [
      { id: 'ki-3', dishName: 'Double Bacon Burger', quantity: 1, modifiers: 'Well done bacon', status: 'COOKING' },
      { id: 'ki-4', dishName: 'Crispy Fried Chicken', quantity: 2, modifiers: 'Spicy glaze', status: 'COOKING' },
    ],
  },
  {
    ticketId: 'K-203',
    orderId: 'ord-105',
    tableNumber: 'T01',
    orderType: 'TAKEAWAY',
    createdAt: '12:18',
    elapsedMinutes: 21,
    urgency: 'RUSH',
    serverName: 'Sarah',
    items: [
      { id: 'ki-5', dishName: 'Chicken Rice Combo', quantity: 2, modifiers: 'Sauce on side', status: 'QUEUED' },
      { id: 'ki-6', dishName: 'Fresh Garden Salad', quantity: 1, modifiers: 'No dressing', status: 'READY' },
    ],
  },
]
