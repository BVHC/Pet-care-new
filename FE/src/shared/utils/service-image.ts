// Ảnh minh họa dịch vụ chỉ ở FE: catalog dịch vụ chưa có cột ảnh (xem FE/public/services/SOURCES.md). Ghép theo nhóm + từ khóa trong tên.
// shortcut: dịch vụ mới thêm sau sẽ dùng ảnh theo nhóm, muốn ảnh riêng thì thêm cột ảnh vào catalog.
const plain = (s: string) => s.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/g, 'd');

const GROOMING: [string, string][] = [['cat tia', 'haircut'], ['cat mong', 'nail'], ['tai', 'ear'], ['tam', 'bath']];
// Chuồng: mèo theo phòng/rộng, chó theo cỡ trong tên (nhỏ, vừa, lớn).
const BOARDING_CAT: [string, string][] = [['phong', 'cat-room'], ['rong', 'cat-room']];
const BOARDING_DOG: [string, string][] = [['nho', 'dog-room-small'], ['vua', 'dog-room-medium'], ['lon', 'dog-room-large']];
const MEDICAL: [string, string][] = [['tiem', 'vaccine'], ['sieu am', 'ultrasound'], ['xet nghiem', 'blood-test'], ['voi rang', 'dental'], ['rang', 'dental']];

/** Đường dẫn ảnh minh họa cho dịch vụ, hoặc `undefined` nếu không phải dịch vụ (vd. sản phẩm). */
export function serviceImage(name: string, group: string): string | undefined {
  const n = plain(name);
  const hit = (rules: [string, string][]) => rules.find(([k]) => n.includes(k))?.[1];
  if (group === 'GROOMING') return `/services/${hit(GROOMING) ?? 'bath'}.jpg`;
  if (group === 'BOARDING') return `/services/${n.includes('meo') ? (hit(BOARDING_CAT) ?? 'cat-boarding') : (hit(BOARDING_DOG) ?? 'dog-kennel')}.jpg`;
  if (group === 'MEDICAL') {
    const k = hit(MEDICAL);
    return k ? `/services/${k}.jpg` : '/imgs/vet-counter.jpg';
  }
  return undefined;
}
