import React, { createContext, useContext, useState, useEffect, useCallback } from 'react';
import { useAuth } from './AuthContext';
import { cartAPI, resolveMediaUrl } from '../services/api';
import { calculateCombinedOrderTotals, resolveItemMealType } from '../utils/orderHelpers';

const CartContext = createContext();

/**
 * Normalizes a backend CartItemDto to support both backend field names
 * and existing frontend CartItem UI field names.
 */
function normalizeCartItem(ci) {
  if (!ci) return null;
  const price = Number(ci.unitPrice ?? ci.price ?? 0);
  const quantity = Number(ci.quantity ?? 1);
  const mealType = resolveItemMealType(ci);
  const isAllDay = mealType === 'ALL_DAY';
  return {
    ...ci,
    id: ci.id, // Backend CartItem ID (used for PUT/DELETE /api/cart/items/{itemId})
    foodItemId: ci.foodItemId,
    name: ci.foodName || ci.name || 'Food Item',
    foodName: ci.foodName || ci.name || 'Food Item',
    category: ci.categoryName || ci.category || 'Canteen Item',
    categoryName: ci.categoryName || ci.category || 'Canteen Item',
    mealType,
    isAllDay,
    image: resolveMediaUrl(ci.imageUrl || ci.image),
    imageUrl: ci.imageUrl || ci.image,
    isVeg: ci.isVeg !== false,
    price,
    unitPrice: price,
    quantity,
    itemSubtotal: Number(ci.itemSubtotal ?? price * quantity),
    stockQuantity: Number(ci.availableStock ?? 0),
    availableStock: Number(ci.availableStock ?? 0),
    active: ci.active !== false,
    availableToday: ci.availableToday !== false,
    orderingWindowOpen: isAllDay ? true : ci.orderingWindowOpen !== false,
    orderingWindowMessage: isAllDay
      ? 'Available all day subject to stock'
      : (ci.orderingWindowMessage || ''),
    stockSufficient: ci.stockSufficient !== false
  };
}

export const CartProvider = ({ children }) => {
  const { currentUser, isAuthenticated } = useAuth();
  const isCustomer = isAuthenticated && (currentUser?.role === 'STUDENT' || currentUser?.role === 'FACULTY');

  const [cartItems, setCartItems] = useState([]);
  const [itemCount, setItemCount] = useState(0);
  const [subtotal, setSubtotal] = useState(0);
  const [tax, setTax] = useState(0);
  const [grandTotal, setGrandTotal] = useState(0);
  const [hasInvalidItems, setHasInvalidItems] = useState(false);
  const [isCartLoading, setIsCartLoading] = useState(false);
  const [cartError, setCartError] = useState('');

  const clearLegacyCartStorage = () => {
    try {
      Object.keys(localStorage).forEach((k) => {
        if (k.startsWith('pu_canteen_cart_')) {
          localStorage.removeItem(k);
        }
      });
    } catch (e) {
      // Ignore storage errors
    }
  };

  const applyCartDto = useCallback((dto) => {
    if (!dto) {
      setCartItems([]);
      setItemCount(0);
      setSubtotal(0);
      setTax(0);
      setGrandTotal(0);
      setHasInvalidItems(false);
      return;
    }

    const rawItems = Array.isArray(dto.items) ? dto.items : (Array.isArray(dto.cartItems) ? dto.cartItems : []);
    const normalized = rawItems.map(normalizeCartItem).filter(Boolean);
    const computed = calculateCombinedOrderTotals(normalized);

    setCartItems(normalized);
    setItemCount(Number(dto.totalItemCount ?? dto.itemCount ?? normalized.reduce((s, i) => s + i.quantity, 0)));
    setSubtotal(Number(dto.subtotal ?? computed.subtotal));
    setTax(Number(dto.tax ?? computed.tax));
    setGrandTotal(Number(dto.grandTotal ?? dto.totalAmount ?? computed.totalAmount));
    setHasInvalidItems(Boolean(dto.hasInvalidItems));
  }, []);

  /**
   * Fetches the authenticated user's isolated cart from GET /api/cart.
   * Immediately clears in-memory cart state on logout or non-customer sessions.
   */
  const refreshCart = useCallback(async () => {
    clearLegacyCartStorage();
    if (!isCustomer) {
      applyCartDto(null);
      setCartError('');
      return null;
    }

    setIsCartLoading(true);
    setCartError('');
    try {
      const dto = await cartAPI.getCart();
      applyCartDto(dto);
      return dto;
    } catch (err) {
      setCartError(err?.message || 'Unable to load your cart.');
      return null;
    } finally {
      setIsCartLoading(false);
    }
  }, [isCustomer, applyCartDto]);

  useEffect(() => {
    refreshCart();
  }, [refreshCart, currentUser?.registrationId]);

  const getItemCartQuantity = (foodItemId) => {
    const found = cartItems.find(
      (i) => Number(i.foodItemId) === Number(foodItemId) || Number(i.id) === Number(foodItemId)
    );
    return found ? found.quantity : 0;
  };

  const addToCart = async (foodItem, qtyToAdd = 1) => {
    if (!isCustomer) {
      const msg = 'Please sign in with a Student or Faculty account to add items to your cart.';
      setCartError(msg);
      return { success: false, message: msg };
    }
    const foodId = foodItem?.foodItemId || foodItem?.id;
    if (!foodId || qtyToAdd <= 0) {
      return { success: false, message: 'Invalid food item or quantity.' };
    }

    setCartError('');
    try {
      const dto = await cartAPI.addToCart(foodId, qtyToAdd);
      applyCartDto(dto);
      return { success: true };
    } catch (err) {
      const msg = err?.message || 'Could not add item to cart.';
      setCartError(msg);
      return { success: false, message: msg };
    }
  };

  const updateQuantity = async (cartItemIdOrFoodId, delta) => {
    const existing = cartItems.find(
      (i) => Number(i.id) === Number(cartItemIdOrFoodId) || Number(i.foodItemId) === Number(cartItemIdOrFoodId)
    );
    if (!existing) {
      return { success: false, message: 'Cart item not found.' };
    }

    const newQuantity = existing.quantity + delta;
    setCartError('');
    try {
      let dto;
      if (newQuantity <= 0) {
        dto = await cartAPI.removeItem(existing.id);
      } else {
        dto = await cartAPI.updateItemQuantity(existing.id, newQuantity);
      }
      applyCartDto(dto);
      return { success: true };
    } catch (err) {
      const msg = err?.message || 'Could not update item quantity.';
      setCartError(msg);
      return { success: false, message: msg };
    }
  };

  const removeFromCart = async (cartItemIdOrFoodId) => {
    const existing = cartItems.find(
      (i) => Number(i.id) === Number(cartItemIdOrFoodId) || Number(i.foodItemId) === Number(cartItemIdOrFoodId)
    );
    if (!existing) {
      return { success: false, message: 'Cart item not found.' };
    }

    setCartError('');
    try {
      const dto = await cartAPI.removeItem(existing.id);
      applyCartDto(dto);
      return { success: true };
    } catch (err) {
      const msg = err?.message || 'Could not remove item from cart.';
      setCartError(msg);
      return { success: false, message: msg };
    }
  };

  const clearCart = async () => {
    if (!isCustomer) {
      applyCartDto(null);
      return { success: true };
    }
    setCartError('');
    try {
      const dto = await cartAPI.clearCart();
      applyCartDto(dto);
      return { success: true };
    } catch (err) {
      const msg = err?.message || 'Could not clear cart.';
      setCartError(msg);
      return { success: false, message: msg };
    }
  };

  return (
    <CartContext.Provider
      value={{
        cartItems,
        itemCount,
        subtotal,
        tax,
        grandTotal,
        hasInvalidItems,
        isCartLoading,
        cartError,
        clearCartError: () => setCartError(''),
        getItemCartQuantity,
        addToCart,
        removeFromCart,
        updateQuantity,
        clearCart,
        refreshCart
      }}
    >
      {children}
    </CartContext.Provider>
  );
};

export const useCart = () => useContext(CartContext);

export default CartContext;
