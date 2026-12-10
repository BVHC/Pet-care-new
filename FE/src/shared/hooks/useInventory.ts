// React Query cho kho (UC73–76): khóa gốc ['inventory']; lệnh ghi làm mới cả gốc (như useCatalog.ts),
// vì xác nhận / hủy phiếu nhập và điều chỉnh đều đổi tồn, lô và danh sách phiếu cùng lúc.
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { inventoryApi } from '../api/inventory.api';
import type { AdjustmentQuery, InventoryItem, InventoryQuery, ReceiptQuery, SupplierQuery } from '../types/inventory';

export const useSuppliers = (query: SupplierQuery = {}) =>
  useQuery({ queryKey: ['inventory', 'suppliers', query], queryFn: () => inventoryApi.listSuppliers(query) });

export const useReceipts = (query: ReceiptQuery) =>
  useQuery({ queryKey: ['inventory', 'receipts', query], queryFn: () => inventoryApi.listReceipts(query), placeholderData: keepPreviousData });

export const useReceipt = (receiptId: number | null) =>
  useQuery({ queryKey: ['inventory', 'receipt', receiptId], queryFn: () => inventoryApi.getReceipt(receiptId!), enabled: receiptId != null });

export const useInventoryItems = (query: InventoryQuery, enabled = true) =>
  useQuery({ queryKey: ['inventory', 'items', query], queryFn: () => inventoryApi.listInventory(query), placeholderData: keepPreviousData, enabled });

/** Tải đủ sản phẩm theo từng nhóm (DRUG, VACCINE, GOODS) để tránh trần 100 dòng/trang của BE cắt mất vaccine/thuốc. */
export function useAllInventoryItems(medicalOnly = false): { items: InventoryItem[]; totalElements: number } {
  const drugs = useInventoryItems({ productType: 'DRUG', page: 0, size: 100 });
  const vaccines = useInventoryItems({ productType: 'VACCINE', page: 0, size: 100 });
  const goods1 = useInventoryItems({ productType: 'GOODS', page: 0, size: 100 }, !medicalOnly);
  const goods2 = useInventoryItems({ productType: 'GOODS', page: 1, size: 100 }, !medicalOnly && (goods1.data?.totalPages ?? 0) > 1);
  const merged = [
    ...(drugs.data?.content ?? []),
    ...(vaccines.data?.content ?? []),
    ...(medicalOnly ? [] : [...(goods1.data?.content ?? []), ...(goods2.data?.content ?? [])]),
  ];
  const items = Array.from(new Map(merged.map((it) => [it.productId, it])).values()).sort((a, b) =>
    a.productName.localeCompare(b.productName, 'vi'),
  );
  const totalElements =
    (drugs.data?.totalElements ?? 0) + (vaccines.data?.totalElements ?? 0) + (medicalOnly ? 0 : (goods1.data?.totalElements ?? 0));
  return { items, totalElements };
}

export const useStockLots = (productId: number | null) =>
  useQuery({ queryKey: ['inventory', 'lots', productId], queryFn: () => inventoryApi.listLots(productId!), enabled: productId != null });

export const useAdjustments = (query: AdjustmentQuery) =>
  useQuery({
    queryKey: ['inventory', 'adjustments', query],
    queryFn: () => inventoryApi.listAdjustments(query),
    placeholderData: keepPreviousData,
  });

export const useAdjustment = (adjustmentId: number | null) =>
  useQuery({
    queryKey: ['inventory', 'adjustment', adjustmentId],
    queryFn: () => inventoryApi.getAdjustment(adjustmentId!),
    enabled: adjustmentId != null,
  });

export function useInventoryMutation<A, R>(fn: (args: A) => Promise<R>) {
  const queryClient = useQueryClient();
  // onSettled: BE từ chối vì tồn đã đổi sau lúc mở form (vd BR-KO-06) thì ô chọn lô phải nạp lại, không giữ số cũ.
  return useMutation({ mutationFn: fn, onSettled: () => queryClient.invalidateQueries({ queryKey: ['inventory'] }) });
}
