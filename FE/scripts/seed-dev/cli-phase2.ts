// Chạy seed dev giai đoạn 2 vào BE thật (xem README-phase2.md cùng thư mục). Phải chạy SAU seed giai đoạn 1 (cli.ts):
//   cd FE && npx vite-node scripts/seed-dev/cli-phase2.ts [--check] [--with-feedback] [--close-shift] [--no-checkout-cycle] [--only=a,b,c]
// Cấu hình bằng biến môi trường, đều có mặc định cho môi trường dev mặc định (cùng tên biến với cli.ts):
//   SEED_API_URL         http://localhost:8081   (BE chạy bằng Docker thì là http://localhost:8080)
//   SEED_PASSWORD        Petcare@2026            (mật khẩu chung của nhân viên giai đoạn 1)
//   SEED_MAILPIT_URL     http://localhost:8025   (chỉ dùng với --with-feedback, để đọc OTP đăng ký)
// Mã thoát: 0 xong; 1 lỗi giữa chừng (đã in những gì đã tạo, KHÔNG tự dọn); 2 bị từ chối vì điều kiện trước (đã có dữ liệu giai đoạn 2, hoặc
// ngoài giờ mở cửa): cả hai trường hợp từ chối không ghi gì.
import axios from 'axios';
import { DEV_PASSWORD } from './data';
import { MailpitOtpSource } from './otp';
import { ALL_STAGES, DEFAULT_STAGES, Phase2AlreadySeededError, Phase2ClosedError, Phase2Error, runSeedPhase2, type Phase2Summary, type StageName } from './seed-phase2';

const apiUrl = process.env.SEED_API_URL || 'http://localhost:8081';
const password = process.env.SEED_PASSWORD || DEV_PASSWORD;
const mailpitUrl = process.env.SEED_MAILPIT_URL || 'http://localhost:8025';

const HELP = `Seed dev giai đoạn 2 (README-phase2.md)

  npx vite-node scripts/seed-dev/cli-phase2.ts [cờ]

  --check               chỉ kiểm điều kiện (đăng nhập, chưa có dữ liệu giai đoạn 2, giờ mở cửa, danh mục), không ghi gì
  --with-feedback       thêm: 2 khách đăng ký tài khoản (OTP qua Mailpit) và gửi feedback
  --close-shift         thêm: thu ngân chốt ca, BRANCH_MANAGER đối soát (mặc định ca còn mở)
  --counted-cash=<đồng> với --close-shift chạy riêng: tiền mặt thực đếm (mặc định: tiền mặt đã thu trong chính lần chạy)
  --no-checkout-cycle   bỏ chu trình trả thú (nhận → bắt đầu trả → thu → giao)
  --only=a,b,c          chỉ chạy các giai đoạn con này (công cụ phục hồi sau lỗi giữa chừng): ${ALL_STAGES.join(', ')}
  --help

Mã thoát: 0 xong; 1 lỗi; 2 từ chối (đã có dữ liệu giai đoạn 2 hoặc ngoài giờ mở cửa).`;

function parseArgs(argv: string[]): { stages: StageName[]; skipCheckoutCycle: boolean; checkOnly: boolean; countedCash?: number } | null {
  let stages: StageName[] = [...DEFAULT_STAGES];
  let skipCheckoutCycle = false;
  let checkOnly = false;
  let countedCash: number | undefined;
  let only: StageName[] | null = null;
  const add = (stage: StageName) => {
    if (!stages.includes(stage)) stages.push(stage);
  };
  for (const arg of argv) {
    if (arg === '--help' || arg === '-h') return null;
    else if (arg === '--with-feedback') add('feedback');
    else if (arg === '--close-shift') add('close-shift');
    else if (arg === '--no-checkout-cycle') skipCheckoutCycle = true;
    else if (arg === '--check') checkOnly = true;
    else if (arg.startsWith('--counted-cash=')) {
      countedCash = Number(arg.slice('--counted-cash='.length));
      if (!Number.isInteger(countedCash) || countedCash < 0) throw new Error('--counted-cash: cần số nguyên đồng không âm');
    }
    else if (arg.startsWith('--only=')) {
      const names = arg.slice('--only='.length).split(',').map((s) => s.trim()).filter(Boolean);
      const unknown = names.filter((n) => !(ALL_STAGES as readonly string[]).includes(n));
      if (unknown.length > 0 || names.length === 0) throw new Error(`--only: giai đoạn con không có: ${unknown.join(', ') || '(rỗng)'}. Hợp lệ: ${ALL_STAGES.join(', ')}`);
      only = names as StageName[];
    } else throw new Error(`Cờ không hiểu: ${arg}. Chạy với --help để xem danh sách.`);
  }
  if (only) stages = only;
  return { stages, skipCheckoutCycle, checkOnly, countedCash };
}

function printSummary(summary: Phase2Summary, title: string) {
  console.log(`\n${title}`);
  for (const [section, lines] of Object.entries(summary.sections)) {
    console.log(`\n  ${section} (${lines.length}):`);
    for (const line of lines) console.log(`    - ${line}`);
  }
}

async function main(): Promise<void> {
  const startedAt = new Date();
  const parsed = parseArgs(process.argv.slice(2));
  if (!parsed) {
    console.log(HELP);
    return;
  }
  console.log(`Seed dev giai đoạn 2: BE ${apiUrl}, giai đoạn con: ${parsed.stages.join(', ')}\n`);
  const summary = await runSeedPhase2({
    client: axios.create({ baseURL: apiUrl, timeout: 30_000, headers: { 'Content-Type': 'application/json' } }),
    log: (line) => console.log(line),
    now: new Date(),
    password,
    stages: parsed.stages,
    skipCheckoutCycle: parsed.skipCheckoutCycle,
    checkOnly: parsed.checkOnly,
    countedCash: parsed.countedCash,
    otp: parsed.stages.includes('feedback') ? new MailpitOtpSource({ baseUrl: mailpitUrl, notBefore: startedAt }) : undefined,
  });
  if (Object.keys(summary.sections).length > 0) printSummary(summary, 'Dữ liệu giai đoạn 2 đã tạo:');
  if (summary.cashCollected > 0) console.log(`\nTiền mặt đã thu trong lần chạy này: ${summary.cashCollected.toLocaleString('vi-VN')}đ`);
  if (summary.notes.length > 0) {
    console.log('\nLưu ý:');
    for (const note of summary.notes) console.log(`  - ${note}`);
  }
  console.log(`\nXong sau ${Math.round((Date.now() - startedAt.getTime()) / 1000)} giây.`);
}

main().catch((error: unknown) => {
  if (error instanceof Phase2AlreadySeededError) {
    console.error(`\nDỪNG (không ghi gì): ${error.message}`);
    process.exitCode = 2;
  } else if (error instanceof Phase2ClosedError) {
    console.error(`\nDỪNG (không ghi gì): ${error.message}`);
    process.exitCode = 2;
  } else if (error instanceof Phase2Error) {
    console.error(`\nLỖI ở bước "${error.step}":\n  ${error.message}`);
    if (error.partial) {
      console.error('\nSeed dừng giữa chừng nên DB đã có MỘT PHẦN dữ liệu giai đoạn 2 (script không tự dọn). Những gì đã tạo tới lúc lỗi:');
      printSummary({ stages: [], sections: error.created, cashCollected: 0, notes: [] }, '');
      console.error('\nReset DB rồi seed lại từ đầu, hoặc xử lý lỗi rồi chạy tiếp phần còn lại bằng --only=<giai đoạn con> (README-phase2.md).');
    }
    process.exitCode = 1;
  } else {
    console.error(`\nLỖI: ${error instanceof Error ? error.message : String(error)}`);
    process.exitCode = 1;
  }
});
