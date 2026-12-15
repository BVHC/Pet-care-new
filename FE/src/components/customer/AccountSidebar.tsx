import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  Bed,
  Bell,
  CalendarClock,
  ChevronRight,
  HelpCircle,
  LogOut,
  Package,
  PawPrint,
  Settings,
  Shield,
  Sparkles,
  User,
} from 'lucide-react'
import { toast } from 'sonner'
import { doctorInitials } from '../../pages/doctors/initials'
import { useSession, useSessionUser } from '../../shared/stores/session.store'
import styles from './AccountSidebar.module.css'

/* ================================================================
   Nav item.
   ================================================================ */

function NavItem({
  icon: Icon,
  label,
  active,
  badge,
  href,
  onClick,
  danger,
}: {
  icon: React.ElementType
  label: string
  active?: boolean
  badge?: number
  href?: string
  onClick?: () => void
  danger?: boolean
}) {
  const cls = [
    styles.navItem,
    active && styles.navItemActive,
    danger && styles.navDanger,
  ]
    .filter(Boolean)
    .join(' ')

  // Ưu tiên onClick (parent dùng state để switch section), fallback href (route riêng).
  if (onClick) {
    return (
      <button type="button" onClick={onClick} className={cls}>
        <Icon size={17} className={styles.navIcon} />
        <span className={styles.navLabel}>{label}</span>
        {badge !== undefined && badge > 0 && (
          <span className={styles.navBadge}>{badge}</span>
        )}
        <ChevronRight size={15} className={styles.navChevron} />
      </button>
    )
  }

  if (href) {
    return (
      <Link to={href} className={cls}>
        <Icon size={17} className={styles.navIcon} />
        <span className={styles.navLabel}>{label}</span>
        {badge !== undefined && badge > 0 && (
          <span className={styles.navBadge}>{badge}</span>
        )}
        <ChevronRight size={15} className={styles.navChevron} />
      </Link>
    )
  }

  return (
    <button type="button" className={cls}>
      <Icon size={17} className={styles.navIcon} />
      <span className={styles.navLabel}>{label}</span>
      {badge !== undefined && badge > 0 && (
        <span className={styles.navBadge}>{badge}</span>
      )}
      <ChevronRight size={15} className={styles.navChevron} />
    </button>
  )
}

/* ================================================================
   Props.
   ================================================================ */

export interface AccountSidebarProps {
  /** Tab đang active. */
  active?: 'profile' | 'pets' | 'orders' | 'recommend' | 'notifications' | 'security' | 'settings' | 'help' | 'appointments' | 'boarding'
  /** Số thú cưng (hiện badge). */
  petCount?: number
  /** User display name. */
  userName?: string
  /** User email. */
  userEmail?: string
  /** User avatar URL (override session khi vừa tải từ profile). */
  userAvatar?: string | null
}

function SidebarAvatar({ avatarUrl, initials }: { avatarUrl: string | null; initials: string }) {
  const [broken, setBroken] = useState(false)
  if (avatarUrl && !broken) {
    return <img src={avatarUrl} alt="" onError={() => setBroken(true)} className={styles.userAvatarImg} />
  }
  return <>{initials}</>
}

/* ================================================================
   Main component.
   ================================================================ */

export function AccountSidebar({
  active = 'profile',
  petCount = 0,
  userName,
  userEmail,
  userAvatar,
}: AccountSidebarProps) {
  const navigate = useNavigate()
  const logout = useSession((s) => s.logout)
  const user = useSessionUser()
  const authName = user?.name ?? 'Khách'
  const authEmail = user?.email ?? ''

  const displayName = userName ?? authName
  const displayEmail = userEmail ?? authEmail
  const avatarUrl = (userAvatar !== undefined ? userAvatar : user?.avatarUrl)?.trim() || null

  const initials = doctorInitials(displayName)

  const handleLogout = async () => {
    await logout()
    toast.success('Đã đăng xuất. Hẹn gặp lại!')
    navigate('/', { replace: true })
  }

  return (
    <aside className={styles.sidebar}>
      {/* User card */}
      <div className={styles.userCard}>
        <div className={styles.userAvatar}>
          <SidebarAvatar key={avatarUrl ?? 'none'} avatarUrl={avatarUrl} initials={initials} />
        </div>
        <div>
          <div className={styles.userName}>{displayName}</div>
          {displayEmail && <div className={styles.userEmail}>{displayEmail}</div>}
        </div>
      </div>

      {/* Nav */}
      <nav className={styles.navList} aria-label="Tài khoản">
        <NavItem
          icon={User}
          label="Hồ sơ"
          active={active === 'profile'}
          href="/account"
        />
        <NavItem
          icon={PawPrint}
          label="Thú cưng"
          badge={petCount}
          active={active === 'pets'}
          href="/pets"
        />
        <NavItem
          icon={Package}
          label="Đơn hàng"
          active={active === 'orders'}
          href="/orders"
        />
        <NavItem
          icon={CalendarClock}
          label="Lịch hẹn"
          active={active === 'appointments'}
          href="/appointments"
        />
        <NavItem
          icon={Bed}
          label="Lưu trú của tôi"
          active={active === 'boarding'}
          href="/boarding-bookings"
        />
        <NavItem
          icon={Sparkles}
          label="Gợi ý sản phẩm"
          active={active === 'recommend'}
          href="/recommend"
        />

        <div className={styles.navDivider} />

        <NavItem
          icon={Bell}
          label="Thông báo"
          active={active === 'notifications'}
          href="/notifications"
        />
        <NavItem
          icon={Shield}
          label="Bảo mật"
          active={active === 'security'}
          href="/security"
        />

        <div className={styles.navDivider} />

        <NavItem
          icon={Settings}
          label="Cài đặt"
          active={active === 'settings'}
          href="/settings"
        />
        <NavItem
          icon={HelpCircle}
          label="Trợ giúp"
          href="/help"
        />

        <div className={styles.navDivider} />

        <NavItem
          icon={LogOut}
          label="Đăng xuất"
          onClick={handleLogout}
          danger
        />
      </nav>
    </aside>
  )
}
