// Lệnh ghi giỏ dùng chung cho trang /cart và ngăn giỏ bên phải: mọi thao tác qua một chỗ, lỗi (400 BR-BH-07, 404 sản phẩm đã ngừng bán) hiện ngay, giỏ được tải lại.
import { useState } from 'react';
import { toast } from 'sonner';
import { plainMessage, toApiError } from '@/shared/api/api-error';
import { useShopMutation } from '@/shared/hooks/useShop';

export function useCartEditor() {
  const [error, setError] = useState('');
  const change = useShopMutation((fn: () => Promise<unknown>) => fn());

  const run = (fn: () => Promise<unknown>, done?: string) => {
    setError('');
    change.mutate(fn, {
      onSuccess: () => done && toast.success(done),
      onError: (e) => setError(plainMessage(toApiError(e))),
    });
  };

  return { error, busy: change.isPending, run };
}
