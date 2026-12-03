import { create } from 'zustand';

// Trạng thái mở của ngăn giỏ hàng bên phải (UC61): nút giỏ ở header và "Thêm vào giỏ" bật lên, `CartDrawer` ở PublicLayout đọc. Không lưu: tải lại trang thì đóng.
interface CartDrawerState {
  open: boolean;
  setOpen: (open: boolean) => void;
}

export const useCartDrawer = create<CartDrawerState>((set) => ({ open: false, setOpen: (open) => set({ open }) }));
