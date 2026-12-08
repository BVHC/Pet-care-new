import { Pager as SharedPager, type PagerProps } from '../../../components/admin/Pager';

/** Thanh phân trang dùng chung cho các tab kho tầng 3 (BE đánh trang từ 0). */
export function Pager(props: PagerProps) {
  return <SharedPager {...props} />;
}
