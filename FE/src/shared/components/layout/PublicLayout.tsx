import { Outlet } from 'react-router-dom';
import { SiteHeader } from './SiteHeader';
import { SiteFooter } from './SiteFooter';
import { NAV_TO_PATH } from '../../constants/routes';
import { useCartCount } from '../../hooks/useCartCount';
import { useNavigate } from 'react-router-dom';
import { CartDrawer } from '../../../components/customer/shop/CartDrawer';
import { InteractiveMascotCompanion } from '../../../components/customer/InteractiveMascotCompanion';
import { useCartDrawer } from '../../stores/cart-drawer.store';
import { useAccount } from '../../stores/session.store';

// Layout công khai (Home, Shop, Booking...). Huy hiệu giỏ lấy từ giỏ hàng lưu trên BE (shop-v1 #1), không còn giỏ cục bộ.
// Nút giỏ mở ngăn giỏ bên phải cho khách hàng; khách vãng lai và nhân viên vẫn đi tới /cart như cũ (route tự chuyển đăng nhập / chặn).
export function PublicLayout() {
  const navigate = useNavigate();
  const count = useCartCount();
  const isCustomer = useAccount()?.role === 'CUSTOMER';
  const openDrawer = useCartDrawer((s) => s.setOpen);

  const onNav = (page: string) => {
    if (page === 'cart' && isCustomer) return openDrawer(true);
    const path = NAV_TO_PATH[page] ?? '/';
    navigate(path);
  };

  return (
    <div className="min-h-screen flex flex-col bg-(--color-surface-page)">
      <SiteHeader currentPage="home" cartCount={count} onNav={onNav} />
      <main className="flex-1 pt-[150px]">
        <Outlet />
      </main>
      <SiteFooter onNav={onNav} />
      <InteractiveMascotCompanion />
      {isCustomer && <CartDrawer />}
    </div>
  );
}
