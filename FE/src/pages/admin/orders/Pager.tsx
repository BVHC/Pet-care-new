import { Pager as SharedPager, type PagerProps } from '@/components/admin/Pager';

/** Chân bảng phân trang dùng chung cho đơn online, yêu cầu trả hàng và hoàn tiền. */
export function Pager(props: PagerProps) {
  return <SharedPager {...props} />;
}
