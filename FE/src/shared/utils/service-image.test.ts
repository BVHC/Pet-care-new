import { describe, expect, it } from 'vitest';
import { serviceImage } from './service-image';

describe('serviceImage', () => {
  it.each([
    ['Tắm & sấy', 'GROOMING', '/services/bath.jpg'],
    ['Tắm trị ve bọ chét', 'GROOMING', '/services/bath.jpg'],
    ['Cắt tỉa lông', 'GROOMING', '/services/haircut.jpg'],
    ['Cắt móng', 'GROOMING', '/services/nail.jpg'],
    ['Vệ sinh tai', 'GROOMING', '/services/ear.jpg'],
    ['Chuồng chó nhỏ', 'BOARDING', '/services/dog-room-small.jpg'],
    ['Chuồng chó vừa', 'BOARDING', '/services/dog-room-medium.jpg'],
    ['Chuồng chó lớn', 'BOARDING', '/services/dog-room-large.jpg'],
    ['Chuồng chó', 'BOARDING', '/services/dog-kennel.jpg'],
    ['Chuồng mèo', 'BOARDING', '/services/cat-boarding.jpg'],
    ['Phòng mèo rộng', 'BOARDING', '/services/cat-room.jpg'],
    ['Tiêm phòng', 'MEDICAL', '/services/vaccine.jpg'],
    ['Siêu âm ổ bụng', 'MEDICAL', '/services/ultrasound.jpg'],
    ['Xét nghiệm máu tổng quát', 'MEDICAL', '/services/blood-test.jpg'],
    ['Cạo vôi răng', 'MEDICAL', '/services/dental.jpg'],
    ['Khám tổng quát', 'MEDICAL', '/imgs/vet-counter.jpg'],
  ])('%s (%s) -> %s', (name, group, expected) => expect(serviceImage(name, group)).toBe(expected));

  it('không phải dịch vụ: không có ảnh', () => expect(serviceImage('Hạt Royal Canin', 'PRODUCT')).toBeUndefined());
});
