/**
 * Shared order, status, and food mapping helpers bridging Spring Boot enums/DTOs
 * with the Pragati Canteen React UI.
 */

export const CUSTOMER_PROGRESS_FLOW = [
  'CONFIRMED',
  'PREPARING',
  'READY_FOR_PICKUP',
  'COMPLETED'
];

export const TERMINAL_ORDER_STATUSES = new Set([
  'COMPLETED',
  'CANCELLED',
  'PAYMENT_FAILED',
  'EXPIRED'
]);

/**
 * Normalizes order status values (accepts 'READY FOR PICKUP' or 'READY_FOR_PICKUP').
 */
export function normalizeOrderStatus(status) {
  if (!status) return 'PENDING_PAYMENT';
  return String(status).trim().toUpperCase().replace(/\s+/g, '_');
}

/**
 * Human-readable display label for OrderStatus.
 */
export function formatOrderStatusLabel(status) {
  const norm = normalizeOrderStatus(status);
  switch (norm) {
    case 'PENDING_PAYMENT':
      return 'PENDING PAYMENT';
    case 'CONFIRMED':
      return 'CONFIRMED';
    case 'PREPARING':
      return 'PREPARING';
    case 'READY_FOR_PICKUP':
      return 'READY FOR PICKUP';
    case 'COMPLETED':
      return 'COMPLETED';
    case 'CANCELLED':
      return 'CANCELLED';
    case 'PAYMENT_FAILED':
      return 'PAYMENT FAILED';
    case 'EXPIRED':
      return 'EXPIRED';
    default:
      return norm.replace(/_/g, ' ');
  }
}

/**
 * Tailwind badge colors for both light and dark modes per OrderStatus.
 */
export function getOrderStatusBadgeClasses(status) {
  const norm = normalizeOrderStatus(status);
  switch (norm) {
    case 'CONFIRMED':
      return 'bg-blue-100 text-blue-800 border-blue-200 dark:bg-blue-950/60 dark:text-blue-300 dark:border-blue-800';
    case 'PREPARING':
      return 'bg-amber-100 text-amber-800 border-amber-200 dark:bg-amber-950/60 dark:text-amber-300 dark:border-amber-800';
    case 'READY_FOR_PICKUP':
      return 'bg-emerald-100 text-emerald-800 border-emerald-300 dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-700';
    case 'COMPLETED':
      return 'bg-teal-100 text-teal-800 border-teal-200 dark:bg-teal-950/60 dark:text-teal-300 dark:border-teal-800';
    case 'PENDING_PAYMENT':
      return 'bg-orange-100 text-orange-800 border-orange-200 dark:bg-orange-950/60 dark:text-orange-300 dark:border-orange-800';
    case 'CANCELLED':
    case 'PAYMENT_FAILED':
    case 'EXPIRED':
      return 'bg-rose-100 text-rose-800 border-rose-200 dark:bg-rose-950/60 dark:text-rose-300 dark:border-rose-800';
    default:
      return 'bg-slate-100 text-slate-700 border-slate-200 dark:bg-slate-800 dark:text-slate-300 dark:border-slate-700';
  }
}

/**
 * Tailwind badge colors for PaymentStatus.
 */
export function getPaymentStatusBadgeClasses(paymentStatus) {
  const norm = String(paymentStatus || 'PENDING').toUpperCase();
  switch (norm) {
    case 'SUCCESS':
      return 'bg-emerald-100 text-emerald-800 border-emerald-200 dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-800';
    case 'PENDING':
      return 'bg-amber-100 text-amber-800 border-amber-200 dark:bg-amber-950/60 dark:text-amber-300 dark:border-amber-800';
    case 'FAILED':
      return 'bg-rose-100 text-rose-800 border-rose-200 dark:bg-rose-950/60 dark:text-rose-300 dark:border-rose-800';
    case 'REFUNDED':
      return 'bg-purple-100 text-purple-800 border-purple-200 dark:bg-purple-950/60 dark:text-purple-300 dark:border-purple-800';
    default:
      return 'bg-slate-100 text-slate-700 border-slate-200 dark:bg-slate-800 dark:text-slate-300 dark:border-slate-700';
  }
}

/**
 * Next admin transition target from an active order status.
 */
export function getNextOrderStage(status) {
  const norm = normalizeOrderStatus(status);
  if (norm === 'CONFIRMED') return 'PREPARING';
  if (norm === 'PREPARING') return 'READY_FOR_PICKUP';
  if (norm === 'READY_FOR_PICKUP') return 'COMPLETED';
  return null;
}

/**
 * Formats an ISO date/datetime string safely in Asia/Kolkata local time.
 */
export function formatDateTimeIST(value) {
  if (!value) return 'N/A';
  const d = new Date(value);
  if (Number.isNaN(d.getTime())) return String(value);
  return d.toLocaleString('en-IN', {
    timeZone: 'Asia/Kolkata',
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hour12: true
  });
}

/**
 * Normalizes a backend OrderDto into a consistent frontend shape supporting both
 * original component property names and canonical backend property names.
 */
export function normalizeOrderDto(dto) {
  if (!dto) return null;
  const orderStatus = normalizeOrderStatus(dto.orderStatus || dto.status);
  const paymentStatus = String(dto.paymentStatus || 'PENDING').toUpperCase();
  const items = Array.isArray(dto.items)
    ? dto.items.map((item) => ({
        id: item.id,
        foodItemId: item.foodItemId,
        name: item.name || item.foodNameSnapshot || 'Food Item',
        foodNameSnapshot: item.foodNameSnapshot || item.name,
        price: Number(item.unitPriceSnapshot ?? item.price ?? 0),
        unitPriceSnapshot: Number(item.unitPriceSnapshot ?? item.price ?? 0),
        quantity: Number(item.quantity ?? 1),
        itemSubtotal: Number(item.itemSubtotal ?? 0),
        isVeg: Boolean(item.isVeg),
        image: item.imageUrl || null
      }))
    : [];

  return {
    ...dto,
    id: dto.id,
    orderNumber: dto.orderNumber || `PU-${dto.id}`,
    tokenNumber: dto.tokenNumber || dto.orderNumber || `PU-${dto.id}`,
    status: orderStatus,
    orderStatus,
    paymentStatus,
    subtotal: Number(dto.subtotal ?? 0),
    tax: Number(dto.tax ?? 0),
    totalAmount: Number(dto.totalAmount ?? 0),
    items,
    userName: dto.userName || dto.userFullName || 'Campus Member',
    userRegistrationId: dto.userRegistrationId || '',
    userRole: dto.userRole || 'STUDENT',
    date: dto.formattedOrderDate || formatDateTimeIST(dto.orderDate || dto.createdAt),
    createdAtFormatted: formatDateTimeIST(dto.createdAt || dto.orderDate)
  };
}

const ALL_DAY_CATEGORIES = new Set([
  'PACKAGED SNACKS',
  'BISCUITS',
  'BISCUIT',
  'ICE CREAMS',
  'ICE CREAM',
  'BEVERAGES',
  'DRINKS',
  'COOL DRINKS',
  'ALL DAY ITEMS',
  'ALL DAY'
]);

export function normalizeCategoryKey(categoryName) {
  if (!categoryName) return '';
  return String(categoryName)
    .trim()
    .replace(/[_-]+/g, ' ')
    .replace(/\s+/g, ' ')
    .toUpperCase();
}

export function isAllDayCategoryName(categoryName) {
  return ALL_DAY_CATEGORIES.has(normalizeCategoryKey(categoryName));
}

/**
 * Resolves the canonical ordering MealType from category + mealType metadata.
 * Ensures Packaged Snacks, Biscuits, Ice Creams, Beverages, and All-Day Items
 * ALWAYS resolve to 'ALL_DAY' and never fall back to the Lunch window.
 */
export function resolveItemMealType(itemOrDto) {
  if (!itemOrDto) return 'ALL_DAY';
  const catName = itemOrDto.categoryName || itemOrDto.category || '';
  if (isAllDayCategoryName(catName)) {
    return 'ALL_DAY';
  }

  const rawMealType = itemOrDto.mealType
    ? String(itemOrDto.mealType).trim().toUpperCase()
    : '';
  if (rawMealType === 'BREAKFAST' || rawMealType === 'LUNCH' || rawMealType === 'SNACKS' || rawMealType === 'CAKE' || rawMealType === 'ALL_DAY') {
    return rawMealType;
  }

  if (itemOrDto.isAllDay === true) {
    return 'ALL_DAY';
  }

  const normalizedCat = normalizeCategoryKey(catName);
  if (normalizedCat === 'BREAKFAST' || normalizedCat === 'MORNING TIFFINS' || normalizedCat === 'TIFFINS') {
    return 'BREAKFAST';
  }
  if (normalizedCat === 'LUNCH' || normalizedCat === 'MEALS' || normalizedCat === 'LUNCH MEALS') {
    return 'LUNCH';
  }
  if (normalizedCat === 'EVENING SNACKS' || normalizedCat === 'SNACKS') {
    return 'SNACKS';
  }
  if (normalizedCat === 'CAKES' || normalizedCat === 'CAKE' || normalizedCat === 'CELEBRATION CAKES' || normalizedCat === 'CAKES / SPECIAL ORDERS') {
    return 'CAKE';
  }

  return 'ALL_DAY';
}

/**
 * Normalizes a backend FoodItemDto into a consistent frontend card/table object.
 */
export function normalizeFoodDto(dto) {
  if (!dto) return null;
  const mealType = resolveItemMealType(dto);
  const stockQuantity = Number(dto.availableStock ?? dto.stockQuantity ?? 0);
  return {
    ...dto,
    id: dto.id,
    name: dto.foodName || dto.name || '',
    foodName: dto.foodName || dto.name || '',
    category: dto.categoryName || dto.category || 'Uncategorized',
    categoryName: dto.categoryName || dto.category || 'Uncategorized',
    categoryId: dto.categoryId,
    price: Number(dto.price ?? 0),
    stockQuantity,
    availableStock: stockQuantity,
    image: dto.imageUrl || dto.image || '',
    imageUrl: dto.imageUrl || dto.image || '',
    isAvailable: Boolean(dto.active) && Boolean(dto.availableToday) && stockQuantity > 0,
    active: dto.active !== false,
    availableToday: dto.availableToday !== false,
    mealType,
    isAllDay: mealType === 'ALL_DAY',
    isVeg: dto.isVeg !== false,
    isPopular: Boolean(dto.isPopular),
    prepTime: dto.prepTime || '10 mins',
    orderingWindowOpen: mealType === 'ALL_DAY' ? true : dto.orderingWindowOpen !== false,
    orderingWindowMessage: mealType === 'ALL_DAY'
      ? 'Available all day subject to stock'
      : (dto.orderingWindowMessage || 'Available')
  };
}

export const CANTEEN_GST_RATE = 0.02;

/**
 * Calculates order totals identically to backend BigDecimal (HALF_UP):
 * 1. Sums all item prices after applying quantities into a single combined subtotal.
 * 2. Calculates 2% GST once on that combined subtotal (rounded HALF_UP to 2 decimals).
 * 3. Adds GST to combined subtotal to produce final total.
 */
export function calculateCombinedOrderTotals(items = []) {
  const subtotalPaise = (Array.isArray(items) ? items : []).reduce((acc, item) => {
    const unitPaise = Math.round(Number(item?.price ?? item?.unitPrice ?? item?.unitPriceSnapshot ?? 0) * 100);
    const qty = Number(item?.quantity ?? 0);
    return acc + unitPaise * qty;
  }, 0);

  const taxPaise = Math.floor((subtotalPaise * 2 + 50) / 100);
  const totalPaise = subtotalPaise + taxPaise;

  return {
    subtotal: subtotalPaise / 100,
    tax: taxPaise / 100,
    totalAmount: totalPaise / 100
  };
}
