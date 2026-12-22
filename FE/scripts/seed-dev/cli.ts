// Chạy seed dev giai đoạn 1 vào BE thật (xem README.md cùng thư mục):
//   cd FE && npx vite-node scripts/seed-dev/cli.ts
// Cấu hình bằng biến môi trường, đều có mặc định cho môi trường dev mặc định:
//   SEED_API_URL        http://localhost:8081   (mvn spring-boot:run; chạy BE bằng Docker thì là http://localhost:8080)
//   SEED_ADMIN_EMAIL    admin@petcare.local     (tài khoản do create-admin.sql tạo)
//   SEED_ADMIN_PASSWORD Petcare@2026
//   SEED_MAILPIT_URL    http://localhost:8025
import axios from 'axios';
import { DEFAULT_ADMIN_EMAIL, DEV_PASSWORD } from './data';
import { MailpitTempPasswordSource } from './mailbox';
import { AlreadySeededError, SeedError, runSeed, type SeedSummary } from './seed';

const apiUrl = process.env.SEED_API_URL || 'http://localhost:8081';
const adminEmail = process.env.SEED_ADMIN_EMAIL || DEFAULT_ADMIN_EMAIL;
const adminPassword = process.env.SEED_ADMIN_PASSWORD || DEV_PASSWORD;
const mailpitUrl = process.env.SEED_MAILPIT_URL || 'http://localhost:8025';

function printAccounts(summary: SeedSummary) {
  const rows = [['Email', 'Vai trò', 'Chi nhánh'], ...summary.accounts.map((a) => [a.email, a.role, a.branchName ?? '(toàn chuỗi)'])];
  const widths = rows[0].map((_, col) => Math.max(...rows.map((r) => r[col].length)));
  const line = (r: string[]) => '  ' + r.map((cell, col) => cell.padEnd(widths[col])).join('  ');
  console.log('\nTài khoản đã tạo:');
  console.log(line(rows[0]));
  console.log('  ' + widths.map((w) => '-'.repeat(w)).join('  '));
  for (const row of rows.slice(1)) console.log(line(row));
  console.log(`\nMật khẩu chung của mọi tài khoản trên: ${summary.devPassword}`);
  console.log(`ADMIN (tạo bằng create-admin.sql): ${adminEmail} / cùng mật khẩu nếu giữ mặc định`);
}

async function main(): Promise<void> {
  const startedAt = new Date();
  console.log(`Seed dev: BE ${apiUrl}, Mailpit ${mailpitUrl}, ADMIN ${adminEmail}\n`);
  const summary = await runSeed({
    client: axios.create({ baseURL: apiUrl, timeout: 20_000, headers: { 'Content-Type': 'application/json' } }),
    mailbox: new MailpitTempPasswordSource({ baseUrl: mailpitUrl, notBefore: startedAt }),
    log: (line) => console.log(line),
    now: new Date(),
    adminEmail,
    adminPassword,
  });
  printAccounts(summary);
  console.log('\nXong.');
}

main().catch((error: unknown) => {
  if (error instanceof AlreadySeededError) {
    console.error(`\nDỪNG: ${error.message}`);
  } else if (error instanceof SeedError) {
    console.error(`\nLỖI ở bước "${error.step}":\n  ${error.message}`);
    if (error.partial) console.error('Seed dừng giữa chừng nên DB đã có một phần dữ liệu. Reset (docker compose down -v), tạo lại ADMIN rồi chạy lại từ đầu.');
  } else {
    console.error(`\nLỖI: ${error instanceof Error ? error.message : String(error)}`);
  }
  process.exitCode = 1;
});
