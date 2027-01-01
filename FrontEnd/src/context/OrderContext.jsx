import React, { createContext, useContext, useState, useEffect, useCallback } from 'react';
import { useAuth } from './AuthContext';
import { foodsAPI, ordersAPI, adminAPI, resolveMediaUrl } from '../services/api';
import {
  CUSTOMER_PROGRESS_FLOW,
  getNextOrderStage,
  normalizeFoodDto,
  normalizeOrderDto,
  resolveItemMealType
} from '../utils/orderHelpers';

export const ORDER_STATUS_FLOW = CUSTOMER_PROGRESS_FLOW;
export const PICKUP_SLOTS = [];

const OrderContext = createContext();

export const OrderProvider = ({ children }) => {
  const { currentUser, isAuthenticated } = useAuth();
  const role = currentUser?.role;
  const isAdmin = isAuthenticated && role === 'ADMIN';
  const isCustomer = isAuthenticated && (role === 'STUDENT' || role === 'FACULTY');

  const [categories, setCategories] = useState([]);
  const [menuItems, setMenuItems] = useState([]);
  const [dailyMenuItems, setDailyMenuItems] = useState([]);
  const [orders, setOrders] = useState([]);

  const [isMenuLoading, setIsMenuLoading] = useState(false);
  const [isOrdersLoading, setIsOrdersLoading] = useState(false);
  const [menuError, setMenuError] = useState('');
  const [ordersError, setOrdersError] = useState('');

  // Local display preference for counter counter-sales banner notice (UI info)
  const [canteenSettings, setCanteenSettings] = useState({
    breakfastStart: '06:00 AM',
    breakfastEnd: '09:30 AM',
    lunchStart: '09:00 AM',
    lunchEnd: '12:00 PM',
    lunchPickupStart: '12:00 PM',
    lunchPickupEnd: '02:00 PM',
    snacksStart: '01:00 PM',
    snacksEnd: '03:30 PM',
    cakeCutoff: '01:00 PM',
    cakePickupStart: '03:00 PM',
    allowDirectCounterSales: true
  });

  /**
   * Fetches Food Categories, Food Items, and Today's Daily Menu from backend.
   */
  const refreshMenu = useCallback(async () => {
    if (!isAuthenticated) {
      setCategories([]);
      setMenuItems([]);
      setDailyMenuItems([]);
      return;
    }

    setIsMenuLoading(true);
    setMenuError('');
    try {
      if (isAdmin) {
        const [catsRes, foodsPage, dailyRes] = await Promise.all([
          adminAPI.getCategories(),
          adminAPI.getFoods({ page: 0, size: 200 }),
          adminAPI.getDailyMenu()
        ]);
        const foodList = Array.isArray(foodsPage?.content)
          ? foodsPage.content
          : (Array.isArray(foodsPage) ? foodsPage : []);

        setCategories(Array.isArray(catsRes) ? catsRes : []);
        setMenuItems(foodList.map((f) => {
          const norm = normalizeFoodDto(f);
          return { ...norm, image: resolveMediaUrl(norm.imageUrl || norm.image) };
        }));
        setDailyMenuItems(Array.isArray(dailyRes) ? dailyRes.map((dm) => ({
          ...dm,
          foodItem: dm.foodItem ? {
            ...normalizeFoodDto(dm.foodItem),
            image: resolveMediaUrl(dm.foodItem.imageUrl || dm.foodItem.image)
          } : null
        })) : []);
      } else if (isCustomer) {
        const [catsRes, foodsList, dailyRes] = await Promise.all([
          foodsAPI.getCategories(),
          foodsAPI.getAllFoods({ includeUnavailable: true }),
          foodsAPI.getDailyMenu()
        ]);
        setCategories(Array.isArray(catsRes) ? catsRes : []);
        setMenuItems((Array.isArray(foodsList) ? foodsList : []).map((f) => {
          const norm = normalizeFoodDto(f);
          return { ...norm, image: resolveMediaUrl(norm.imageUrl || norm.image) };
        }));
        setDailyMenuItems(Array.isArray(dailyRes) ? dailyRes.map((dm) => ({
          ...dm,
          foodItem: dm.foodItem ? {
            ...normalizeFoodDto(dm.foodItem),
            image: resolveMediaUrl(dm.foodItem.imageUrl || dm.foodItem.image)
          } : null
        })) : []);
      }
    } catch (err) {
      setMenuError(err?.message || 'Failed to load canteen menu.');
    } finally {
      setIsMenuLoading(false);
    }
  }, [isAuthenticated, isAdmin, isCustomer]);

  /**
   * Fetches customer orders or admin campus orders from backend.
   */
  const refreshOrders = useCallback(async (adminParams = { page: 0, size: 50, sortBy: 'orderDate', direction: 'desc' }) => {
    if (!isAuthenticated) {
      setOrders([]);
      return [];
    }

    setIsOrdersLoading(true);
    setOrdersError('');
    try {
      const pageData = isAdmin
        ? await adminAPI.getOrders(adminParams)
        : await ordersAPI.getMyOrders({ page: 0, size: 50, sortBy: 'orderDate', direction: 'desc' });

      const rawList = Array.isArray(pageData?.content)
        ? pageData.content
        : (Array.isArray(pageData) ? pageData : []);
      const normalized = rawList.map(normalizeOrderDto);
      setOrders(normalized);
      return normalized;
    } catch (err) {
      setOrdersError(err?.message || 'Failed to load orders.');
      return [];
    } finally {
      setIsOrdersLoading(false);
    }
  }, [isAuthenticated, isAdmin]);

  useEffect(() => {
    // Clean up legacy localStorage prototype keys so stale local state never leaks
    try {
      localStorage.removeItem('pu_canteen_menu_v2');
      localStorage.removeItem('pu_canteen_orders_v2');
      localStorage.removeItem('pu_canteen_settings_v2');
    } catch (e) {
      // Ignore
    }

    if (isAuthenticated) {
      refreshMenu();
      refreshOrders();
    } else {
      setCategories([]);
      setMenuItems([]);
      setDailyMenuItems([]);
      setOrders([]);
    }
  }, [isAuthenticated, currentUser?.registrationId, refreshMenu, refreshOrders]);

  // =====================================================================
  // Admin Category & Food Operations (Modules 2 & 7)
  // =====================================================================

  const createCategory = async (categoryData) => {
    const created = await adminAPI.createCategory(categoryData);
    await refreshMenu();
    return created;
  };

  const updateCategory = async (id, categoryData) => {
    const updated = await adminAPI.updateCategory(id, categoryData);
    await refreshMenu();
    return updated;
  };

  const toggleCategoryStatus = async (id, active) => {
    const updated = await adminAPI.updateCategoryStatus(id, active);
    await refreshMenu();
    return updated;
  };

  const deleteCategory = async (id) => {
    await adminAPI.deleteCategory(id);
    await refreshMenu();
  };

  const buildFoodPayload = (item) => {
    let categoryId = item.categoryId ? Number(item.categoryId) : null;
    if (!categoryId && item.category) {
      const matched = categories.find(
        (c) => c.categoryName?.toLowerCase() === String(item.category).toLowerCase()
      );
      if (matched) categoryId = matched.id;
    }
    if (!categoryId && categories.length > 0) {
      categoryId = categories[0].id;
    }

    const matchedCat = categories.find((c) => Number(c.id) === Number(categoryId));
    const resolvedCategoryName = matchedCat?.categoryName || item.category || '';
    const resolvedMealType = resolveItemMealType({
      category: resolvedCategoryName,
      mealType: item.mealType
    });

    return {
      foodName: item.foodName ?? item.name,
      description: item.description || '',
      categoryId,
      price: Number(item.price),
      availableStock: Number(item.availableStock ?? item.stockQuantity ?? 0),
      imageUrl: item.imageUrl ?? item.image ?? '',
      mealType: resolvedMealType,
      isVeg: item.isVeg !== false,
      prepTime: item.prepTime || '10 mins',
      isPopular: Boolean(item.isPopular),
      availableToday: item.availableToday !== undefined ? Boolean(item.availableToday) : (item.isAvailable !== false),
      active: item.active !== false
    };
  };

  const addMenuItem = async (itemData) => {
    const payload = buildFoodPayload(itemData);
    const created = await adminAPI.createFood(payload);
    await refreshMenu();
    return normalizeFoodDto(created);
  };

  const editMenuItem = async (id, updatedData) => {
    const payload = buildFoodPayload(updatedData);
    const updated = await adminAPI.updateFood(id, payload);
    await refreshMenu();
    return normalizeFoodDto(updated);
  };

  const updateItemStock = async (id, newStock, reason = 'Admin stock adjustment') => {
    const updated = await adminAPI.updateFoodStock(id, Math.max(0, Number(newStock)), reason);
    const norm = normalizeFoodDto(updated);
    setMenuItems((prev) => prev.map((m) => (
      Number(m.id) === Number(id) ? { ...norm, image: resolveMediaUrl(norm.imageUrl || norm.image) } : m
    )));
    return norm;
  };

  const deleteMenuItem = async (id) => {
    await adminAPI.deleteFood(id);
    setMenuItems((prev) => prev.filter((item) => Number(item.id) !== Number(id)));
  };

  const toggleItemAvailability = async (id, nextAvailableToday) => {
    const target = menuItems.find((m) => Number(m.id) === Number(id));
    const nextVal = nextAvailableToday !== undefined ? nextAvailableToday : !(target?.availableToday);
    const updated = await adminAPI.updateFoodStatus(id, { availableToday: nextVal });
    const norm = normalizeFoodDto(updated);
    setMenuItems((prev) => prev.map((m) => (
      Number(m.id) === Number(id) ? { ...norm, image: resolveMediaUrl(norm.imageUrl || norm.image) } : m
    )));
    return norm;
  };

  const uploadFoodImage = async (file) => {
    return adminAPI.uploadFoodImage(file);
  };

  // Daily menu actions
  const addToDailyMenu = async ({ foodItemIds, menuDate, specialNote }) => {
    const res = await adminAPI.addToDailyMenu({ foodItemIds, menuDate, specialNote });
    await refreshMenu();
    return res;
  };

  const toggleDailyMenuStatus = async (dailyMenuId, availableToday) => {
    const res = await adminAPI.updateDailyMenuStatus(dailyMenuId, availableToday);
    await refreshMenu();
    return res;
  };

  const removeFromDailyMenu = async (dailyMenuId) => {
    await adminAPI.removeFromDailyMenu(dailyMenuId);
    await refreshMenu();
  };

  // =====================================================================
  // Order Lifecycle Operations (Modules 4 & 7)
  // =====================================================================

  const updateOrderStatus = async (orderId, newStatus, adminNote = '', cancellationReason = '') => {
    const updatedDto = await adminAPI.updateOrderStatus(orderId, {
      orderStatus: newStatus,
      adminNote,
      cancellationReason
    });
    const norm = normalizeOrderDto(updatedDto);
    setOrders((prev) => prev.map((o) => (Number(o.id) === Number(orderId) ? norm : o)));
    return norm;
  };

  const advanceOrderStatus = async (orderId) => {
    const current = orders.find((o) => Number(o.id) === Number(orderId));
    if (!current) return null;
    const nextStage = getNextOrderStage(current.orderStatus);
    if (!nextStage) return null;
    return updateOrderStatus(orderId, nextStage, `Advanced to ${nextStage} by Admin`);
  };

  const expireUnpaidOrders = async () => {
    const res = await adminAPI.expireUnpaidOrders();
    await Promise.all([refreshOrders(), refreshMenu()]);
    return res;
  };

  const updateSettings = (newSettings) => {
    setCanteenSettings((prev) => ({ ...prev, ...newSettings }));
  };

  return (
    <OrderContext.Provider
      value={{
        categories,
        menuItems,
        dailyMenuItems,
        orders,
        canteenSettings,
        isMenuLoading,
        isOrdersLoading,
        menuError,
        ordersError,
        refreshMenu,
        refreshOrders,
        createCategory,
        updateCategory,
        toggleCategoryStatus,
        deleteCategory,
        addMenuItem,
        editMenuItem,
        updateItemStock,
        deleteMenuItem,
        toggleItemAvailability,
        uploadFoodImage,
        addToDailyMenu,
        toggleDailyMenuStatus,
        removeFromDailyMenu,
        updateOrderStatus,
        advanceOrderStatus,
        expireUnpaidOrders,
        updateSettings
      }}
    >
      {children}
    </OrderContext.Provider>
  );
};

export const useOrders = () => useContext(OrderContext);

export default OrderContext;
