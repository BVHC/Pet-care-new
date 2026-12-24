"""Chấm một phép kiểm chứng giả thuyết visit chậm: python kiem_chung.py <phép> <thư mục mới> <thư mục mốc>.

Tiêu chí đặt TRƯỚC khi đo (24/12/2026); không sửa sau khi có kết quả. In bảng và ghi <thư mục mới>/kiem-chung.md.
"""
import json
import re
import sys
from pathlib import Path


def load(folder):
    folder = Path(folder)
    server = json.loads((folder / 'server.json').read_text(encoding='utf-8-sig'))
    rows = [l.split('\t') for l in (folder / 'timeline.txt').read_text(encoding='utf-8-sig').splitlines() if l.strip()]
    col = {name: [float(r[i]) for r in rows[1:]] for i, name in enumerate(rows[0])}
    p95 = {}
    for line in (folder / 'bang-api.md').read_text(encoding='utf-8-sig').splitlines():
        m = re.match(r'\| (KB-\S+) \|.*?\| \d+ \| \d+ \| (\d+) \|', line)
        if m:
            p95[m[1]] = int(m[2])
    return {
        'avg': server['be_avg_ms'], 'rps': server['be_rps'], 'cpu': 100 * server['be_cpu']['avg'],
        'acquire': server['hikari']['acquire_avg_ms'],
        'gc': 100 * server['gc_pause_seconds'] / server['window']['seconds'],
        'gc_cuoi': col['gc_%'][-1], 'dau': col['avg_ms'][0], 'cuoi': col['avg_ms'][-1],
        'tang': col['avg_ms'][-1] / col['avg_ms'][0], 'kb02': p95['KB-02.theo-ngay'], 'kb01': p95['KB-01'],
    }


# Mỗi tiêu chí: (mô tả, hàm(mới, mốc) -> đạt?)
TESTS = {
    'phan-trang-300': ('Danh sách theo ngày làm visit chậm dần', [
        ('Độ trễ cuối / đầu bài đo <= 2 (không còn chậm dần)', lambda n, b: n['tang'] <= 2),
        ('GC ở 3 phút cuối <= một nửa mốc', lambda n, b: n['gc_cuoi'] <= b['gc_cuoi'] / 2),
        ('p95 xem theo ngày < 500 ms', lambda n, b: n['kb02'] < 500),
    ]),
    'phan-trang-500': ('Danh sách theo ngày gây GC và chậm dần, phần chậm còn lại là do thiếu CPU', [
        ('Độ trễ cuối / đầu bài đo <= 1,3', lambda n, b: n['tang'] <= 1.3),
        ('Thời gian GC <= một nửa mốc', lambda n, b: n['gc'] <= b['gc'] / 2),
        ('CPU backend vẫn >= 90 %', lambda n, b: n['cpu'] >= 90),
    ]),
    'parallel-gc-500': ('Serial GC khuếch đại, nhưng không phải gốc', [
        ('Thời gian GC giảm ít nhất 40 %', lambda n, b: n['gc'] <= 0.6 * b['gc']),
        ('Vẫn chậm dần: độ trễ cuối / đầu >= 1,5', lambda n, b: n['tang'] >= 1.5),
    ]),
}
ROWS = [('Độ trễ tb (ms)', 'avg'), ('Request/giây', 'rps'), ('CPU backend (%)', 'cpu'), ('Chờ kết nối tb (ms)', 'acquire'),
        ('GC cả bài (%)', 'gc'), ('GC 3 phút cuối (%)', 'gc_cuoi'), ('Độ trễ 3 phút đầu (ms)', 'dau'),
        ('Độ trễ 3 phút cuối (ms)', 'cuoi'), ('Cuối / đầu', 'tang'), ('p95 KB-02 theo ngày', 'kb02'), ('p95 KB-01', 'kb01')]


def main():
    test, new_dir, base_dir = sys.argv[1:4]
    claim, checks = TESTS[test]
    new, base = load(new_dir), load(base_dir)
    results = [(text, check(new, base)) for text, check in checks]
    passed = sum(ok for _, ok in results)
    verdict = 'ĐÚNG' if passed == len(results) else 'SAI' if passed == 0 else 'CHƯA RÕ (đạt một phần)'
    out = [f'# Kiểm chứng: {test}', '', f'**Giả thuyết:** {claim}. **Kết quả: {verdict}** ({passed}/{len(results)} tiêu chí).', '',
           f'Mốc: `{Path(base_dir).name}`. Mới: `{Path(new_dir).name}`.', '',
           '| Chỉ số | Mốc | Mới |', '|---|---|---|',
           *[f'| {name} | {base[k]:.1f} | {new[k]:.1f} |' for name, k in ROWS], '',
           '| Tiêu chí | Kết quả |', '|---|---|', *[f"| {t} | {'đạt' if ok else 'KHÔNG'} |" for t, ok in results], '',
           'Một lần đo mỗi bên; chênh lệch nhỏ không có ý nghĩa.']
    text = '\n'.join(out) + '\n'
    if '--khong-ghi' not in sys.argv:
        (Path(new_dir) / 'kiem-chung.md').write_text(text, encoding='utf-8')
    print(text)


if __name__ == '__main__':
    main()
