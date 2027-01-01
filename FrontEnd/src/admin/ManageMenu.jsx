import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { Navbar } from '../components/common/Navbar';
import { Footer } from '../components/common/Footer';
import { DietaryBadge } from '../components/ui/Badge';
import { useOrders } from '../context/OrderContext';
import { resolveItemMealType } from '../utils/orderHelpers';
import { resolveMediaUrl } from '../services/api';
import {
  ChefHat,
  Plus,
  Search,
  Edit2,
  Trash2,
  CheckCircle2,
  X,
  Upload,
  FolderPlus,
  AlertCircle
} from 'lucide-react';

export const ManageMenu = ({ embedded = false, mode = 'all' }) => {
  const {
    categories,
    menuItems,
    isMenuLoading,
    createCategory,
    toggleCategoryStatus,
    addMenuItem,
    editMenuItem,
    deleteMenuItem,
    toggleItemAvailability,
    uploadFoodImage
  } = useOrders();

  const [searchQuery, setSearchQuery] = useState('');
  const [selectedCategory, setSelectedCategory] = useState('All');
  const [isAddModalOpen, setIsAddModalOpen] = useState(false);
  const [isCategoryModalOpen, setIsCategoryModalOpen] = useState(false);
  const [editingItem, setEditingItem] = useState(null);
  const [submitting, setSubmitting] = useState(false);
  const [uploadingImage, setUploadingImage] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');

  const [newCategory, setNewCategory] = useState({ categoryName: '', description: '' });

  const defaultCatId = categories[0]?.id || '';
  const [formData, setFormData] = useState({
    foodName: '',
    categoryId: '',
    mealType: 'LUNCH',
    price: 90,
    availableStock: 50,
    description: '',
    isVeg: true,
    isPopular: false,
    prepTime: '10 mins',
    imageUrl: 'https://images.unsplash.com/photo-1610057099443-fde8c4d50f91?auto=format&fit=crop&w=600&q=80',
    availableToday: true,
    active: true
  });

  const filteredItems = menuItems.filter((item) => {
    if (selectedCategory !== 'All' && item.category !== selectedCategory) return false;
    if (searchQuery.trim()) {
      const q = searchQuery.toLowerCase();
      return (
        item.name.toLowerCase().includes(q) ||
        item.category?.toLowerCase().includes(q)
      );
    }
    return true;
  });

  const handleImageFileSelect = async (e, isEditMode = false) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setUploadingImage(true);
    setErrorMsg('');
    try {
      const res = await uploadFoodImage(file);
      if (res?.imageUrl) {
        if (isEditMode && editingItem) {
          setEditingItem((prev) => ({ ...prev, imageUrl: res.imageUrl, image: res.imageUrl }));
        } else {
          setFormData((prev) => ({ ...prev, imageUrl: res.imageUrl }));
        }
      }
    } catch (err) {
      setErrorMsg(err?.message || 'Image upload failed (JPG/PNG/WEBP under 10MB required).');
    } finally {
      setUploadingImage(false);
    }
  };

  const handleCreateSubmit = async (e) => {
    e.preventDefault();
    if (!formData.foodName.trim() || submitting) return;
    setSubmitting(true);
    setErrorMsg('');
    try {
      await addMenuItem({
        ...formData,
        categoryId: formData.categoryId || defaultCatId
      });
      setIsAddModalOpen(false);
      setFormData({
        foodName: '',
        categoryId: defaultCatId,
        mealType: 'LUNCH',
        price: 90,
        availableStock: 50,
        description: '',
        isVeg: true,
        isPopular: false,
        prepTime: '10 mins',
        imageUrl: 'https://images.unsplash.com/photo-1610057099443-fde8c4d50f91?auto=format&fit=crop&w=600&q=80',
        availableToday: true,
        active: true
      });
    } catch (err) {
      setErrorMsg(err?.message || 'Failed to add food item.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleUpdateSubmit = async (e) => {
    e.preventDefault();
    if (!editingItem || submitting) return;
    setSubmitting(true);
    setErrorMsg('');
    try {
      await editMenuItem(editingItem.id, editingItem);
      setEditingItem(null);
    } catch (err) {
      setErrorMsg(err?.message || 'Failed to update food item.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleDelete = async (item) => {
    if (!window.confirm(`Remove "${item.name}" from the canteen catalog?`)) return;
    setErrorMsg('');
    try {
      await deleteMenuItem(item.id);
    } catch (err) {
      setErrorMsg(err?.message || 'Could not delete food item (it may be referenced by active orders; try deactivating it instead).');
    }
  };

  const handleCreateCategory = async (e) => {
    e.preventDefault();
    if (!newCategory.categoryName.trim() || submitting) return;
    setSubmitting(true);
    setErrorMsg('');
    try {
      await createCategory({
        categoryName: newCategory.categoryName.trim(),
        description: newCategory.description.trim(),
        active: true,
        displayOrder: categories.length + 1
      });
      setNewCategory({ categoryName: '', description: '' });
    } catch (err) {
      setErrorMsg(err?.message || 'Unable to create category.');
    } finally {
      setSubmitting(false);
    }
  };

  const showItems = mode === 'all' || mode === 'items';
  const showCategoriesInline = mode === 'categories';

  const content = (
    <div className="space-y-6">
        {!embedded && (
          <div className="flex items-center gap-2 text-xs font-semibold text-slate-400 dark:text-[#94A3B8]">
            <Link to="/admin/dashboard" className="hover:text-blue-600 dark:hover:text-blue-400">Admin</Link>
            <span>/</span>
            <span className="text-slate-800 dark:text-[#F8FAFC]">Menu Catalog &amp; Categories</span>
          </div>
        )}

        {/* Header */}
        <div className="flex flex-col sm:flex-row sm:items-center justify-between pb-4 border-b border-slate-200 dark:border-[#334155] gap-3">
          <div>
            <h2 className="text-lg sm:text-xl font-black text-slate-900 dark:text-[#F8FAFC] tracking-tight flex items-center gap-2">
              <ChefHat className="w-5 h-5 text-teal-600 dark:text-teal-400" />
              <span>{showCategoriesInline ? 'Food Categories' : 'Food Items Catalog'}</span>
            </h2>
            <p className="text-xs text-slate-500 dark:text-[#94A3B8] mt-0.5">
              {showCategoriesInline
                ? 'Create new food categories and control category active status.'
                : 'Create, edit, or deactivate canteen food items, pricing, and dish images.'}
            </p>
          </div>

          {showItems && (
            <div className="flex flex-wrap items-center gap-2">
              {(!embedded || mode === 'all') && (
                <button
                  type="button"
                  onClick={() => setIsCategoryModalOpen(true)}
                  className="px-4 py-2 rounded-xl bg-slate-100 dark:bg-[#1E293B] hover:bg-slate-200 dark:hover:bg-[#334155] text-slate-800 dark:text-[#F8FAFC] font-extrabold text-xs flex items-center gap-1.5 transition"
                >
                  <FolderPlus className="w-4 h-4" />
                  <span>Categories ({categories.length})</span>
                </button>
              )}

              <button
                type="button"
                onClick={() => {
                  setFormData((prev) => ({ ...prev, categoryId: prev.categoryId || defaultCatId }));
                  setIsAddModalOpen(true);
                }}
                className="px-5 py-2 rounded-xl bg-blue-600 hover:bg-blue-700 text-white font-black text-xs shadow-md flex items-center gap-1.5 transition"
              >
                <Plus className="w-4 h-4" />
                <span>Add Food Item</span>
              </button>
            </div>
          )}
        </div>

        {errorMsg && (
          <div className="p-3.5 rounded-2xl bg-rose-50 dark:bg-rose-950/50 border border-rose-200 dark:border-rose-800 text-rose-800 dark:text-rose-300 text-xs font-bold flex items-center gap-2">
            <AlertCircle className="w-4 h-4 shrink-0" />
            <span>{errorMsg}</span>
          </div>
        )}

        {showCategoriesInline && (
          <div className="bg-white dark:bg-[#172033] rounded-3xl p-5 sm:p-6 border border-slate-200 dark:border-[#334155] shadow-soft space-y-5 max-w-3xl">
            <form onSubmit={handleCreateCategory} className="grid grid-cols-1 sm:grid-cols-3 gap-3 text-xs">
              <input
                type="text"
                placeholder="New Category Name (e.g. Juices)"
                value={newCategory.categoryName}
                onChange={(e) => setNewCategory({ ...newCategory, categoryName: e.target.value })}
                className="px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                required
              />
              <input
                type="text"
                placeholder="Short description..."
                value={newCategory.description}
                onChange={(e) => setNewCategory({ ...newCategory, description: e.target.value })}
                className="px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
              />
              <button
                type="submit"
                disabled={submitting}
                className="px-4 py-2.5 rounded-xl bg-blue-600 hover:bg-blue-700 text-white font-black inline-flex items-center justify-center gap-1.5 disabled:opacity-50"
              >
                <FolderPlus className="w-4 h-4" />
                <span>Add Category</span>
              </button>
            </form>

            <div className="divide-y divide-slate-100 dark:divide-[#334155] text-xs">
              {categories.map((c) => (
                <div key={c.id} className="py-3 flex items-center justify-between gap-3">
                  <div>
                    <span className="font-extrabold text-slate-900 dark:text-[#F8FAFC] block">{c.categoryName}</span>
                    <span className="text-[11px] text-slate-500 dark:text-[#94A3B8]">{c.description}</span>
                  </div>
                  <button
                    type="button"
                    onClick={() => toggleCategoryStatus(c.id, !c.active)}
                    className={`px-3 py-1 rounded-full text-[10px] font-black border ${
                      c.active
                        ? 'bg-emerald-100 text-emerald-800 border-emerald-200 dark:bg-emerald-950/50 dark:text-emerald-300 dark:border-emerald-800'
                        : 'bg-slate-100 text-slate-500 border-slate-200 dark:bg-[#1E293B] dark:text-slate-400 dark:border-[#334155]'
                    }`}
                  >
                    {c.active ? 'ACTIVE' : 'INACTIVE'}
                  </button>
                </div>
              ))}
            </div>
          </div>
        )}

        {/* Filter & Search Toolbar */}
        {showItems && (
        <>
        <div className="bg-white dark:bg-[#172033] rounded-3xl p-4 sm:p-5 border border-slate-200 dark:border-[#334155] shadow-soft space-y-4">
          <div className="relative max-w-md">
            <Search className="w-4 h-4 absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search food name or category..."
              className="w-full pl-10 pr-4 py-2.5 text-xs bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] text-slate-900 dark:text-[#F8FAFC] rounded-2xl focus:outline-none focus:ring-2 focus:ring-blue-500/20"
            />
          </div>

          <div className="flex items-center gap-2 overflow-x-auto pb-1 text-xs">
            {['All', ...categories.map((c) => c.categoryName)].map((cat) => (
              <button
                key={cat}
                type="button"
                onClick={() => setSelectedCategory(cat)}
                className={`px-3.5 py-1.5 rounded-xl font-bold whitespace-nowrap transition border ${
                  selectedCategory === cat
                    ? 'bg-blue-600 text-white border-blue-600'
                    : 'bg-slate-50 dark:bg-[#1E293B] hover:bg-slate-100 dark:hover:bg-[#334155] text-slate-600 dark:text-[#CBD5E1] border-slate-200 dark:border-[#334155]'
                }`}
              >
                {cat}
              </button>
            ))}
          </div>
        </div>

        {/* Food Catalog Table */}
        <div className="bg-white dark:bg-[#172033] rounded-3xl border border-slate-200 dark:border-[#334155] shadow-soft overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse text-xs">
              <thead>
                <tr className="border-b border-slate-200 dark:border-[#334155] bg-slate-50/80 dark:bg-[#1E293B] text-[11px] font-bold text-slate-500 dark:text-[#94A3B8] uppercase tracking-wider">
                  <th className="py-3.5 px-4">Dish Details</th>
                  <th className="py-3.5 px-4">Category &amp; Window</th>
                  <th className="py-3.5 px-4">Price</th>
                  <th className="py-3.5 px-4">Stock</th>
                  <th className="py-3.5 px-4">Today Status</th>
                  <th className="py-3.5 px-4 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-[#334155]">
                {isMenuLoading && filteredItems.length === 0 ? (
                  <tr>
                    <td colSpan={6} className="py-10 text-center text-slate-400">Loading menu catalog...</td>
                  </tr>
                ) : filteredItems.length === 0 ? (
                  <tr>
                    <td colSpan={6} className="py-10 text-center text-slate-400">No food items match your filter.</td>
                  </tr>
                ) : (
                  filteredItems.map((item) => (
                    <tr key={item.id} className="hover:bg-slate-50/60 dark:hover:bg-[#1E293B]/60 transition">
                      <td className="py-3.5 px-4">
                        <div className="flex items-center gap-3">
                          <img
                            src={resolveMediaUrl(item.imageUrl || item.image)}
                            alt={item.name}
                            className="w-12 h-12 rounded-xl object-cover border border-slate-200 dark:border-[#334155] shrink-0"
                          />
                          <div>
                            <div className="flex items-center gap-1.5">
                              <DietaryBadge isVeg={item.isVeg} showText={false} />
                              <span className="font-bold text-slate-900 dark:text-[#F8FAFC] text-sm">
                                {item.name}
                              </span>
                            </div>
                            <span className="text-[11px] text-slate-400 dark:text-[#94A3B8] line-clamp-1 max-w-xs">
                              {item.description}
                            </span>
                          </div>
                        </div>
                      </td>

                      <td className="py-3.5 px-4">
                        <span className="font-bold text-slate-700 dark:text-[#CBD5E1] block">{item.category}</span>
                        <span className="text-[10px] font-mono text-blue-600 dark:text-blue-400">{item.mealType}</span>
                      </td>

                      <td className="py-3.5 px-4 font-black text-slate-900 dark:text-[#F8FAFC] text-sm">
                        ₹{Number(item.price).toFixed(2)}
                      </td>

                      <td className="py-3.5 px-4 font-bold">
                        <span className={item.availableStock <= 10 ? 'text-amber-600 dark:text-amber-400' : 'text-slate-700 dark:text-[#CBD5E1]'}>
                          {item.availableStock} left
                        </span>
                      </td>

                      <td className="py-3.5 px-4">
                        <button
                          type="button"
                          onClick={() => toggleItemAvailability(item.id, !item.availableToday)}
                          className={`px-3 py-1 rounded-full text-[10px] font-black uppercase border transition ${
                            item.availableToday && item.active
                              ? 'bg-emerald-100 dark:bg-emerald-950/60 text-emerald-800 dark:text-emerald-300 border-emerald-200 dark:border-emerald-800'
                              : 'bg-slate-100 dark:bg-[#1E293B] text-slate-500 dark:text-[#94A3B8] border-slate-200 dark:border-[#334155]'
                          }`}
                        >
                          {item.availableToday && item.active ? 'AVAILABLE' : 'UNAVAILABLE'}
                        </button>
                      </td>

                      <td className="py-3.5 px-4 text-right">
                        <div className="inline-flex items-center gap-2">
                          <button
                            type="button"
                            onClick={() => setEditingItem({ ...item })}
                            className="p-2 rounded-xl bg-blue-50 dark:bg-blue-950/50 text-blue-600 dark:text-blue-400 hover:bg-blue-100 dark:hover:bg-blue-900/50"
                            title="Edit food item"
                          >
                            <Edit2 className="w-3.5 h-3.5" />
                          </button>
                          <button
                            type="button"
                            onClick={() => handleDelete(item)}
                            className="p-2 rounded-xl bg-rose-50 dark:bg-rose-950/50 text-rose-600 dark:text-rose-400 hover:bg-rose-100 dark:hover:bg-rose-900/50"
                            title="Delete food item"
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
        </>
        )}
    </div>
  );

  const modals = (
    <>

      {/* ADD / EDIT FOOD MODAL */}
      {(isAddModalOpen || editingItem) && (
        <div className="fixed inset-0 z-50 bg-slate-950/70 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white dark:bg-[#172033] rounded-3xl max-w-lg w-full p-6 border border-slate-200 dark:border-[#334155] shadow-2xl space-y-4 max-h-[90vh] overflow-y-auto">
            <div className="flex items-center justify-between pb-3 border-b border-slate-100 dark:border-[#334155]">
              <h3 className="font-black text-lg text-slate-900 dark:text-[#F8FAFC]">
                {editingItem ? `Edit: ${editingItem.name}` : 'Add New Food Item'}
              </h3>
              <button
                type="button"
                onClick={() => {
                  setIsAddModalOpen(false);
                  setEditingItem(null);
                }}
                className="p-2 rounded-xl hover:bg-slate-100 dark:hover:bg-[#1E293B]"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <form
              onSubmit={editingItem ? handleUpdateSubmit : handleCreateSubmit}
              className="space-y-4 text-xs"
            >
              <div>
                <label className="block font-bold mb-1">Food Name</label>
                <input
                  type="text"
                  required
                  value={editingItem ? editingItem.foodName : formData.foodName}
                  onChange={(e) => editingItem
                    ? setEditingItem({ ...editingItem, foodName: e.target.value, name: e.target.value })
                    : setFormData({ ...formData, foodName: e.target.value })
                  }
                  className="w-full px-3 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                />
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block font-bold mb-1">Category</label>
                  <select
                    value={editingItem ? (editingItem.categoryId || defaultCatId) : (formData.categoryId || defaultCatId)}
                    onChange={(e) => {
                      const nextCatId = Number(e.target.value);
                      const nextCat = categories.find((c) => Number(c.id) === nextCatId);
                      const nextMealType = resolveItemMealType({ category: nextCat?.categoryName || '' });
                      if (editingItem) {
                        setEditingItem({ ...editingItem, categoryId: nextCatId, category: nextCat?.categoryName, mealType: nextMealType });
                      } else {
                        setFormData({ ...formData, categoryId: nextCatId, mealType: nextMealType });
                      }
                    }}
                    className="w-full px-3 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                  >
                    {categories.map((cat) => (
                      <option key={cat.id} value={cat.id}>{cat.categoryName}</option>
                    ))}
                  </select>
                </div>

                <div>
                  <label className="block font-bold mb-1">Ordering Window (Meal Type)</label>
                  <select
                    value={editingItem ? editingItem.mealType : formData.mealType}
                    onChange={(e) => editingItem
                      ? setEditingItem({ ...editingItem, mealType: e.target.value })
                      : setFormData({ ...formData, mealType: e.target.value })
                    }
                    className="w-full px-3 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                  >
                    <option value="BREAKFAST">BREAKFAST (6:00 AM – 9:30 AM)</option>
                    <option value="LUNCH">LUNCH (9:00 AM – 12:00 PM)</option>
                    <option value="SNACKS">SNACKS (1:00 PM – 3:30 PM)</option>
                    <option value="CAKE">CAKE (Book before 1:00 PM)</option>
                    <option value="ALL_DAY">ALL_DAY (Always open)</option>
                  </select>
                </div>
              </div>

              <div className="grid grid-cols-3 gap-3">
                <div>
                  <label className="block font-bold mb-1">Price (₹)</label>
                  <input
                    type="number"
                    min="0"
                    step="0.5"
                    required
                    value={editingItem ? editingItem.price : formData.price}
                    onChange={(e) => editingItem
                      ? setEditingItem({ ...editingItem, price: e.target.value })
                      : setFormData({ ...formData, price: e.target.value })
                    }
                    className="w-full px-3 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                  />
                </div>
                <div>
                  <label className="block font-bold mb-1">Available Stock</label>
                  <input
                    type="number"
                    min="0"
                    required
                    value={editingItem ? editingItem.availableStock : formData.availableStock}
                    onChange={(e) => editingItem
                      ? setEditingItem({ ...editingItem, availableStock: e.target.value })
                      : setFormData({ ...formData, availableStock: e.target.value })
                    }
                    className="w-full px-3 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                  />
                </div>
                <div>
                  <label className="block font-bold mb-1">Prep Time</label>
                  <input
                    type="text"
                    value={editingItem ? editingItem.prepTime : formData.prepTime}
                    onChange={(e) => editingItem
                      ? setEditingItem({ ...editingItem, prepTime: e.target.value })
                      : setFormData({ ...formData, prepTime: e.target.value })
                    }
                    className="w-full px-3 py-2.5 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                  />
                </div>
              </div>

              <div>
                <label className="block font-bold mb-1">Description</label>
                <textarea
                  rows={2}
                  value={editingItem ? (editingItem.description || '') : formData.description}
                  onChange={(e) => editingItem
                    ? setEditingItem({ ...editingItem, description: e.target.value })
                    : setFormData({ ...formData, description: e.target.value })
                  }
                  className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                />
              </div>

              <div className="space-y-2">
                <label className="block font-bold">Food Image URL or Upload</label>
                <div className="flex gap-2">
                  <input
                    type="text"
                    value={editingItem ? (editingItem.imageUrl || '') : formData.imageUrl}
                    onChange={(e) => editingItem
                      ? setEditingItem({ ...editingItem, imageUrl: e.target.value })
                      : setFormData({ ...formData, imageUrl: e.target.value })
                    }
                    className="flex-1 px-3 py-2 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                  />
                  <label className="px-3 py-2 rounded-xl bg-slate-100 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155] font-bold cursor-pointer inline-flex items-center gap-1.5">
                    <Upload className="w-3.5 h-3.5" />
                    <span>{uploadingImage ? 'Uploading...' : 'Upload'}</span>
                    <input
                      type="file"
                      accept="image/png,image/jpeg,image/webp"
                      onChange={(e) => handleImageFileSelect(e, Boolean(editingItem))}
                      className="hidden"
                    />
                  </label>
                </div>
              </div>

              <div className="flex items-center gap-6 pt-1">
                <label className="flex items-center gap-2 cursor-pointer font-bold">
                  <input
                    type="checkbox"
                    checked={editingItem ? editingItem.isVeg : formData.isVeg}
                    onChange={(e) => editingItem
                      ? setEditingItem({ ...editingItem, isVeg: e.target.checked })
                      : setFormData({ ...formData, isVeg: e.target.checked })
                    }
                  />
                  <span>Pure Veg</span>
                </label>

                <label className="flex items-center gap-2 cursor-pointer font-bold">
                  <input
                    type="checkbox"
                    checked={editingItem ? editingItem.isPopular : formData.isPopular}
                    onChange={(e) => editingItem
                      ? setEditingItem({ ...editingItem, isPopular: e.target.checked })
                      : setFormData({ ...formData, isPopular: e.target.checked })
                    }
                  />
                  <span>Popular Dish</span>
                </label>

                <label className="flex items-center gap-2 cursor-pointer font-bold">
                  <input
                    type="checkbox"
                    checked={editingItem ? editingItem.availableToday : formData.availableToday}
                    onChange={(e) => editingItem
                      ? setEditingItem({ ...editingItem, availableToday: e.target.checked })
                      : setFormData({ ...formData, availableToday: e.target.checked })
                    }
                  />
                  <span>Available Today</span>
                </label>
              </div>

              <div className="pt-3 border-t border-slate-100 dark:border-[#334155] flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => {
                    setIsAddModalOpen(false);
                    setEditingItem(null);
                  }}
                  className="px-4 py-2 rounded-xl bg-slate-100 dark:bg-[#1E293B] font-bold"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={submitting || uploadingImage}
                  className="px-5 py-2 rounded-xl bg-blue-600 hover:bg-blue-700 text-white font-black shadow-md disabled:opacity-50"
                >
                  {submitting ? 'Saving...' : (editingItem ? 'Save Changes' : 'Create Item')}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* CATEGORY MANAGEMENT MODAL */}
      {isCategoryModalOpen && (
        <div className="fixed inset-0 z-50 bg-slate-950/70 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white dark:bg-[#172033] rounded-3xl max-w-md w-full p-6 border border-slate-200 dark:border-[#334155] shadow-2xl space-y-4">
            <div className="flex items-center justify-between pb-3 border-b border-slate-100 dark:border-[#334155]">
              <h3 className="font-black text-lg">Manage Food Categories</h3>
              <button
                type="button"
                onClick={() => setIsCategoryModalOpen(false)}
                className="p-2 rounded-xl hover:bg-slate-100 dark:hover:bg-[#1E293B]"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <form onSubmit={handleCreateCategory} className="space-y-2.5 text-xs">
              <input
                type="text"
                placeholder="New Category Name (e.g. Juices)"
                value={newCategory.categoryName}
                onChange={(e) => setNewCategory({ ...newCategory, categoryName: e.target.value })}
                className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                required
              />
              <div className="flex gap-2">
                <input
                  type="text"
                  placeholder="Short description..."
                  value={newCategory.description}
                  onChange={(e) => setNewCategory({ ...newCategory, description: e.target.value })}
                  className="flex-1 px-3 py-2 rounded-xl bg-slate-50 dark:bg-[#1E293B] border border-slate-200 dark:border-[#334155]"
                />
                <button
                  type="submit"
                  disabled={submitting}
                  className="px-4 py-2 rounded-xl bg-blue-600 text-white font-bold"
                >
                  Add
                </button>
              </div>
            </form>

            <div className="max-h-64 overflow-y-auto divide-y divide-slate-100 dark:divide-[#334155] text-xs">
              {categories.map((c) => (
                <div key={c.id} className="py-2.5 flex items-center justify-between gap-2">
                  <div>
                    <span className="font-bold block">{c.categoryName}</span>
                    <span className="text-[10px] text-slate-400">{c.description}</span>
                  </div>
                  <button
                    type="button"
                    onClick={() => toggleCategoryStatus(c.id, !c.active)}
                    className={`px-2.5 py-1 rounded-full text-[10px] font-black border ${
                      c.active
                        ? 'bg-emerald-100 text-emerald-800 border-emerald-200 dark:bg-emerald-950/50 dark:text-emerald-300 dark:border-emerald-800'
                        : 'bg-slate-100 text-slate-500 border-slate-200 dark:bg-[#1E293B] dark:text-slate-400 dark:border-[#334155]'
                    }`}
                  >
                    {c.active ? 'ACTIVE' : 'INACTIVE'}
                  </button>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}
    </>
  );

  if (embedded) {
    return (
      <>
        {content}
        {modals}
      </>
    );
  }

  return (
    <div className="min-h-screen flex flex-col bg-[var(--bg-page)] text-[var(--text-primary)] transition-colors">
      <Navbar />
      <main className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-6 sm:py-10 flex-1 w-full pb-24">
        {content}
      </main>
      {modals}
      <Footer />
    </div>
  );
};

export default ManageMenu;
