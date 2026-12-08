// Seed dev nội dung và danh mục dịch vụ bổ sung: bài viết (content-v1) và dịch vụ (catalog-v1) + bật dịch vụ cho chi nhánh (branch-v1).
// Mọi thứ đi qua HTTP API của BE nên BE tự áp business rule. Chạy SAU seed giai đoạn 1 và 2 (cli.ts, cli-phase2.ts), không đụng gì ngoài bài viết và dịch vụ:
//   cd FE && SEED_API_URL=http://localhost:8083 npx vite-node scripts/seed-dev/cli-content.ts
// Cấu hình bằng biến môi trường (cùng tên với cli.ts): SEED_API_URL (mặc định http://localhost:8081), SEED_PASSWORD (mặc định Petcare@2026).
// Chạy lại được nhiều lần: bài khóa theo tiêu đề (hoặc slug) sau khi chuẩn hóa, KHÔNG theo trạng thái; dịch vụ khóa theo tên. Đã có thì bỏ qua, lần chạy thứ hai ghi 0 lần.
// Ngoại lệ đã chủ ý: (1) bài còn DRAFT mà đáng ra đã xuất bản (lần chạy trước chết giữa chừng) thì xuất bản tiếp; (2) dịch vụ trong danh sách này đang tắt ở chi nhánh
// thì bật lại (chỉ khi dịch vụ còn kinh doanh). Chi nhánh không có quản lý (chi nhánh 2) bỏ qua: không ai bật dịch vụ cho nó được.
// Không tạo chuồng (POST /api/kennels thuộc phần lưu trú): loại chuồng mới chưa có chuồng vật lý nên đặt chỗ vào loại đó sẽ báo hết chỗ cho tới khi có người tạo chuồng.
// Mã thoát: 0 xong và khớp kỳ vọng; 1 lỗi giữa chừng (chạy lại để làm tiếp); 3 xong nhưng thống kê khác kỳ vọng (ai đó đã sửa dữ liệu).
import axios, { isAxiosError } from 'axios';
import { DEV_PASSWORD, SEED, type ServiceSeed } from './data';

const client = axios.create({ baseURL: process.env.SEED_API_URL || 'http://localhost:8081', timeout: 30_000 });
const password = process.env.SEED_PASSWORD || DEV_PASSWORD;

let writes = 0; // mọi yêu cầu khác GET (trừ đăng nhập): bằng chứng "chạy lại ghi 0 lần"

async function call<T>(token: string | null, method: string, path: string, body?: unknown, params?: object): Promise<T> {
  if (method !== 'GET' && token) writes++;
  try {
    const res = await client.request({ method, url: path, data: body, params, headers: token ? { Authorization: `Bearer ${token}` } : undefined });
    return res.data.data as T;
  } catch (e) {
    if (isAxiosError(e)) throw new Error(`${method} ${path} -> ${e.response?.status} ${e.response?.data?.errorCode ?? ''}: ${e.response?.data?.message ?? e.message}`);
    throw e;
  }
}

interface Page<T> { content: T[]; totalPages: number }
interface ArticleRow { articleId: number; title: string; slug: string; status: Status }
interface ServiceRow { serviceId: number; name: string; group: string; price: number; isActive: boolean }
interface BranchServiceRow { serviceId: number; enabled: boolean }
type Status = 'DRAFT' | 'PUBLISHED' | 'HIDDEN';

/** Ca bài viết cần có. `category` là slug chuyên mục có sẵn (không tạo chuyên mục mới). HIDDEN = xuất bản rồi gỡ (BE chỉ cho ẩn bài đã xuất bản). */
interface ArticleWant { category: string; title: string; slug: string; summary: string; author: string; status: Status; content: string }

const html = (...blocks: string[]) => blocks.join('');
const TEAM = 'Đội ngũ PetCare Tây Hồ';
const KHOI = SEED.branchStaff.find((s) => s.email.startsWith('khoi.vo'))!.fullName;
const HANG = SEED.branchStaff.find((s) => s.email.startsWith('hang.dang'))!.fullName;

const ARTICLES: ArticleWant[] = [
  {
    category: 'suc-khoe-tiem-phong',
    title: 'Tiêm phòng cho mèo: những điều chủ nuôi cần biết',
    slug: 'tiem-phong-cho-meo-nhung-dieu-can-biet',
    summary: 'Mèo nuôi hoàn toàn trong nhà vẫn có thể mắc bệnh truyền nhiễm. Bài viết giải thích vì sao cần tiêm phòng, nên chuẩn bị gì trước khi tiêm và theo dõi bé ra sao sau khi tiêm.',
    author: HANG,
    status: 'PUBLISHED',
    content: html(
      '<p>Nhiều người nghĩ mèo chỉ ở trong nhà thì không cần tiêm phòng. Thực tế mầm bệnh có thể theo giày dép, quần áo hoặc bàn tay của người trong nhà vào đến tận chỗ bé nằm, và mèo con thì chưa có hệ miễn dịch hoàn chỉnh. Tiêm phòng đúng lịch là cách đơn giản, hiệu quả nhất để giảm nguy cơ mắc các bệnh truyền nhiễm nguy hiểm.</p>',
      '<h2>Trước khi tiêm</h2>',
      '<ul>',
      '<li>Bé khỏe mạnh: ăn uống, đi vệ sinh và vận động bình thường, không nôn, không tiêu chảy, không sốt.</li>',
      '<li>Mang theo sổ sức khỏe hoặc thông tin các lần tiêm, tẩy giun trước đó (nếu có) để bác sĩ nắm rõ tiền sử.</li>',
      '<li>Báo cho bác sĩ nếu bé đang dùng thuốc, từng có phản ứng bất thường sau tiêm, hoặc đang mang thai.</li>',
      '<li>Đưa bé đi trong túi hoặc hộp vận chuyển chắc chắn để bé không hoảng sợ, không xổng chuồng.</li>',
      '</ul>',
      '<h2>Sau khi tiêm</h2>',
      '<p>Nên cho bé nghỉ ngơi ở nơi yên tĩnh và theo dõi trong 24 đến 48 giờ đầu. Bé mệt nhẹ, ăn ít hơn thường ngày hoặc hơi đau chỗ tiêm là thường gặp. Hãy liên hệ phòng khám ngay nếu thấy sưng mặt, khó thở, nôn nhiều, lả đi hoặc co giật.</p>',
      '<h2>Lịch tiêm do bác sĩ quyết định</h2>',
      '<p>Mũi nào cần tiêm, khi nào tiêm và khi nào nhắc lại phụ thuộc vào độ tuổi, tình trạng sức khỏe và môi trường sống của từng bé, nên bác sĩ sẽ tư vấn trực tiếp khi khám. Tại PetCare Tây Hồ, các mũi tiêm được ghi vào hồ sơ của bé và hệ thống sẽ nhắc bạn khi đến hạn tái chủng.</p>',
    ),
  },
  {
    category: 'suc-khoe-tiem-phong',
    title: 'Những dấu hiệu bất thường ở chó mèo không nên chờ đợi',
    slug: 'dau-hieu-bat-thuong-o-cho-meo-khong-nen-cho-doi',
    summary: 'Thú cưng không biết nói nên cơ thể và hành vi là cách duy nhất chúng báo hiệu mình không ổn. Danh sách các dấu hiệu cần đưa đi khám sớm và những việc nên làm trong lúc chờ.',
    author: KHOI,
    status: 'PUBLISHED',
    content: html(
      '<p>Chó mèo thường che giấu cảm giác khó chịu rất giỏi, nên khi chủ nuôi nhận ra bé có vấn đề thì tình trạng đã diễn ra một thời gian. Biết trước những dấu hiệu dưới đây giúp bạn quyết định kịp thời có nên đưa bé đi khám hay không.</p>',
      '<h2>Nên đưa đi khám trong ngày</h2>',
      '<ul>',
      '<li>Nôn hoặc tiêu chảy nhiều lần, có máu, hoặc kéo dài hơn một ngày.</li>',
      '<li>Bỏ ăn, bỏ uống, lờ đờ, nằm một chỗ, trốn vào góc tối.</li>',
      '<li>Ho kéo dài, thở nhanh, thở khò khè hoặc há miệng để thở.</li>',
      '<li>Đi tiểu khó, rặn nhiều, nước tiểu có máu hoặc không đi tiểu được.</li>',
      '<li>Gãi, liếm hoặc cắn một chỗ liên tục, da đỏ, rụng lông thành mảng.</li>',
      '<li>Đi khập khiễng, không chịu đặt chân xuống đất hoặc kêu đau khi chạm vào.</li>',
      '</ul>',
      '<h2>Cần xử lý khẩn cấp</h2>',
      '<p>Co giật, ngất, khó thở nặng, chảy máu không cầm được, bụng chướng căng, nghi ăn phải dị vật hoặc chất độc là những tình huống không nên chờ. Hãy gọi điện cho phòng khám trước để chúng tôi chuẩn bị và hướng dẫn bạn sơ cứu ban đầu trên đường đưa bé đến.</p>',
      '<h2>Trong lúc chờ đi khám</h2>',
      '<ol>',
      '<li>Giữ bé ở nơi yên tĩnh, thoáng mát, hạn chế vận động mạnh.</li>',
      '<li>Ghi lại thời điểm bắt đầu, số lần nôn hoặc đi ngoài, lần ăn gần nhất và những thứ bé có thể đã nuốt phải.</li>',
      '<li>Chụp ảnh hoặc quay video đoạn bất thường để bác sĩ dễ đánh giá.</li>',
      '<li>Không tự cho bé uống thuốc dành cho người vì nhiều loại rất độc với chó mèo.</li>',
      '</ol>',
    ),
  },
  {
    category: 'suc-khoe-tiem-phong',
    title: 'Chăm sóc răng miệng cho chó mèo: vì sao không nên bỏ qua?',
    slug: 'cham-soc-rang-mieng-cho-cho-meo',
    summary: 'Hôi miệng, cao răng và viêm nướu rất phổ biến ở chó mèo trưởng thành nhưng thường bị bỏ sót. Cách nhận biết sớm, tập chải răng tại nhà và thời điểm nên nhờ bác sĩ làm sạch cao răng.',
    author: KHOI,
    status: 'PUBLISHED',
    content: html(
      '<p>Răng miệng không chỉ ảnh hưởng đến hơi thở của bé. Cao răng tích tụ lâu ngày có thể gây viêm nướu, đau khi nhai, làm bé ăn kém đi, và vi khuẩn từ miệng còn có thể ảnh hưởng đến sức khỏe chung. Vì vậy chăm sóc răng miệng nên là một phần của lịch chăm sóc thường xuyên.</p>',
      '<h2>Dấu hiệu cần chú ý</h2>',
      '<ul>',
      '<li>Hơi thở có mùi nặng, kéo dài.</li>',
      '<li>Răng ngả vàng hoặc nâu, có lớp cao bám ở chân răng.</li>',
      '<li>Nướu đỏ, sưng hoặc dễ chảy máu.</li>',
      '<li>Bé nhai một bên, rơi thức ăn, chảy dãi nhiều hoặc dùng chân gãi vào miệng.</li>',
      '</ul>',
      '<h2>Chải răng tại nhà</h2>',
      '<p>Hãy dùng bàn chải và kem đánh răng dành riêng cho thú cưng, không dùng kem đánh răng của người vì bé nuốt phải sẽ không an toàn. Bắt đầu bằng cách cho bé làm quen với mùi vị kem, sau đó chạm nhẹ vào môi, rồi mới chải từng vùng nhỏ. Kiên nhẫn vài tuần, thưởng cho bé sau mỗi lần và chải đều đặn nhiều lần trong tuần sẽ hiệu quả hơn chải thật lâu nhưng thưa.</p>',
      '<h2>Khi nào cần nhờ bác sĩ</h2>',
      '<p>Khi cao răng đã bám dày hoặc nướu đã viêm, chải răng tại nhà không còn đủ. Bác sĩ sẽ khám răng miệng, đánh giá tình trạng của bé và tư vấn phương án làm sạch cao răng phù hợp. PetCare Tây Hồ có dịch vụ Cạo vôi răng; bạn có thể đặt lịch trực tuyến hoặc đến trực tiếp để bác sĩ kiểm tra trước.</p>',
    ),
  },
  {
    category: 'suc-khoe-tiem-phong',
    title: 'Xét nghiệm máu và siêu âm: khi nào bác sĩ chỉ định cho thú cưng?',
    slug: 'xet-nghiem-mau-va-sieu-am-khi-nao-duoc-chi-dinh',
    summary: 'Khám lâm sàng đôi khi chưa đủ để biết chuyện gì đang xảy ra bên trong cơ thể bé. Xét nghiệm máu và siêu âm bổ sung thông tin gì, cần chuẩn bị ra sao và vì sao không nên tự kết luận từ kết quả.',
    author: KHOI,
    status: 'PUBLISHED',
    content: html(
      '<p>Khi bé có biểu hiện bất thường, bác sĩ thường bắt đầu bằng việc hỏi bệnh, quan sát và khám trực tiếp. Nếu cần thêm thông tin, bác sĩ có thể đề nghị xét nghiệm máu hoặc siêu âm. Đây là các công cụ hỗ trợ chẩn đoán, không phải lúc nào cũng cần thiết cho mọi lần khám.</p>',
      '<h2>Xét nghiệm máu cho biết điều gì?</h2>',
      '<p>Xét nghiệm máu giúp bác sĩ đánh giá tình trạng chung của cơ thể như số lượng các loại tế bào máu và chức năng của một số cơ quan. Kết quả hữu ích khi bé bỏ ăn, nôn, mệt kéo dài, trước khi gây mê hoặc phẫu thuật, hoặc khi kiểm tra sức khỏe định kỳ cho bé lớn tuổi.</p>',
      '<h2>Siêu âm giúp quan sát gì?</h2>',
      '<p>Siêu âm cho phép nhìn hình ảnh của các cơ quan trong ổ bụng như gan, thận, bàng quang và đường tiêu hóa mà không cần can thiệp. Bác sĩ có thể chỉ định siêu âm khi bé đau bụng, bụng chướng, đi tiểu bất thường hoặc khi cần xác nhận một nghi ngờ sau khi khám.</p>',
      '<h2>Chuẩn bị trước khi làm</h2>',
      '<ul>',
      '<li>Hỏi bác sĩ xem bé có cần nhịn ăn hoặc nhịn uống trước khi làm hay không, và nhịn trong bao lâu.</li>',
      '<li>Với siêu âm, bé nên được giữ yên; bé quá lo lắng có thể cần thêm thời gian làm quen.</li>',
      '<li>Mang theo kết quả các lần xét nghiệm trước để bác sĩ so sánh.</li>',
      '</ul>',
      '<p>Lưu ý: một chỉ số lệch khỏi mức tham chiếu chưa chắc là bệnh, và kết quả bình thường cũng không loại trừ mọi vấn đề. Hãy để bác sĩ đọc kết quả cùng với tình trạng thực tế của bé thay vì tự kết luận.</p>',
    ),
  },
  {
    category: 'suc-khoe-tiem-phong',
    title: 'Chuẩn bị cho bé đi khám lần đầu tại phòng khám',
    slug: 'chuan-bi-cho-be-di-kham-lan-dau',
    summary: 'Bản nháp: những thứ nên mang theo, cách đưa chó mèo đến phòng khám an toàn và cách giúp bé bớt lo lắng.',
    author: TEAM,
    status: 'DRAFT',
    content: html(
      '<p>Lần đầu đến phòng khám có thể khiến bé bối rối vì mùi lạ, tiếng động và nhiều người. Chuẩn bị trước giúp buổi khám nhanh và nhẹ nhàng hơn cho cả bạn lẫn bé.</p>',
      '<h2>Nên mang theo</h2>',
      '<ul>',
      '<li>Sổ tiêm phòng hoặc ảnh chụp các lần tiêm, tẩy giun trước đó.</li>',
      '<li>Tên thức ăn đang dùng, thuốc hoặc thực phẩm chức năng đang cho bé uống.</li>',
      '<li>Ghi chú hoặc video về điều bất thường bạn đã quan sát được.</li>',
      '</ul>',
      '<h2>Đưa bé đến phòng khám</h2>',
      '<p>Mèo nên ở trong túi hoặc hộp vận chuyển có thông gió; chó nên có dây dắt chắc chắn. Đến sớm vài phút để bé làm quen với không gian trước khi vào khám.</p>',
    ),
  },
  {
    category: 'dinh-duong-cham-soc',
    title: 'Cho thú cưng uống đủ nước: dấu hiệu thiếu nước và cách khuyến khích',
    slug: 'cho-thu-cung-uong-du-nuoc',
    summary: 'Nước sạch là nhu cầu thiết yếu nhưng thường bị xem nhẹ, nhất là với mèo vốn ít chủ động uống. Cách nhận biết bé uống quá ít và những mẹo đơn giản giúp bé uống nhiều hơn.',
    author: TEAM,
    status: 'PUBLISHED',
    content: html(
      '<p>Cơ thể chó mèo cần nước để tiêu hóa, điều hòa thân nhiệt và thải chất cặn bã qua thận. Thiếu nước kéo dài làm bé mệt mỏi và có thể ảnh hưởng đến đường tiết niệu. Mèo đặc biệt dễ uống ít vì tổ tiên của chúng vốn lấy nước chủ yếu từ con mồi.</p>',
      '<h2>Dấu hiệu bé có thể đang uống quá ít</h2>',
      '<ul>',
      '<li>Nước tiểu ít hoặc sẫm màu, đi tiểu thưa hơn thường ngày.</li>',
      '<li>Nướu và miệng khô, dãi đặc dính.</li>',
      '<li>Lờ đờ, kém hoạt bát, ăn ít hơn thường ngày.</li>',
      '</ul>',
      '<p>Nếu bé có những dấu hiệu này kèm nôn, tiêu chảy hoặc sốt, hãy đưa bé đi khám thay vì chỉ cố cho uống thêm.</p>',
      '<h2>Giúp bé uống nhiều hơn</h2>',
      '<ol>',
      '<li>Đặt nhiều bát nước ở những nơi bé hay đến, tránh đặt sát khay cát hoặc bát thức ăn.</li>',
      '<li>Thay nước sạch mỗi ngày và rửa bát thường xuyên; nhiều bé từ chối nước có mùi.</li>',
      '<li>Thử bát rộng, bát sứ hoặc máy lọc nước phun dành cho mèo vì nhiều bé thích nước chảy.</li>',
      '<li>Bổ sung thức ăn ướt hoặc pate để tăng lượng nước đi vào cơ thể mỗi ngày.</li>',
      '<li>Mang đủ nước sạch khi đi dạo hoặc đi xa, nhất là những ngày nắng nóng.</li>',
      '</ol>',
    ),
  },
  {
    category: 'dinh-duong-cham-soc',
    title: 'Huấn luyện chó con đi vệ sinh đúng chỗ',
    slug: 'huan-luyen-cho-con-di-ve-sinh-dung-cho',
    summary: 'Chó con cần thời gian để học thói quen đi vệ sinh đúng chỗ. Một lịch sinh hoạt đều đặn, phần thưởng đúng lúc và sự kiên nhẫn quan trọng hơn mọi mẹo vặt.',
    author: TEAM,
    status: 'PUBLISHED',
    content: html(
      '<p>Hầu hết chó con chưa kiểm soát tốt việc đi vệ sinh trong những tháng đầu đời, nên những lần bé đi sai chỗ là điều bình thường. Mục tiêu là giúp bé hiểu rằng đi vệ sinh ở một vị trí cố định sẽ được khen thưởng, thay vì sợ bị mắng.</p>',
      '<h2>Xây dựng lịch đều đặn</h2>',
      '<ul>',
      '<li>Cho ăn vào những giờ cố định để thời điểm đi vệ sinh cũng dễ đoán hơn.</li>',
      '<li>Đưa bé đến đúng chỗ vệ sinh ngay sau khi ngủ dậy, sau bữa ăn và sau khi chơi.</li>',
      '<li>Quan sát dấu hiệu bé sắp đi như đánh hơi vòng quanh, đi vòng tròn hoặc bỗng nhiên dừng chơi.</li>',
      '</ul>',
      '<h2>Thưởng đúng lúc</h2>',
      '<p>Ngay khi bé đi xong đúng chỗ, hãy khen bằng giọng vui vẻ và cho một món ăn vặt nhỏ. Phần thưởng cần đến trong vài giây thì bé mới gắn được với hành động vừa làm.</p>',
      '<h2>Khi bé đi sai chỗ</h2>',
      '<p>Không mắng hoặc dí mũi bé vào chỗ vừa đi vì điều này chỉ khiến bé sợ và giấu đi khi vệ sinh. Hãy lau sạch bằng chất tẩy mùi chuyên dụng cho thú cưng để bé không bị mùi cũ thu hút quay lại, rồi tiếp tục lịch đều đặn. Nếu bé đột nhiên đi sai chỗ nhiều lần dù đã quen, hoặc đi tiểu nhiều bất thường, hãy đưa bé đi khám để loại trừ nguyên nhân sức khỏe.</p>',
    ),
  },
  {
    category: 'dinh-duong-cham-soc',
    title: 'Giúp mèo làm quen nhà mới trong tuần đầu tiên',
    slug: 'giup-meo-lam-quen-nha-moi',
    summary: 'Mèo gắn bó với lãnh thổ nên môi trường mới dễ khiến bé lo lắng. Cách chuẩn bị một căn phòng yên tĩnh và mở rộng không gian dần dần để bé thấy an toàn.',
    author: TEAM,
    status: 'PUBLISHED',
    content: html(
      '<p>Dù là mèo con hay mèo trưởng thành, những ngày đầu ở nhà mới thường khiến bé sợ hãi, trốn kỹ hoặc bỏ ăn một vài bữa. Đây là phản ứng bình thường; chủ nuôi chỉ cần giúp bé cảm thấy an toàn rồi để bé tự khám phá theo nhịp của mình.</p>',
      '<h2>Chuẩn bị một căn phòng riêng</h2>',
      '<ul>',
      '<li>Chọn một phòng nhỏ yên tĩnh, ít người qua lại, có thể đóng cửa.</li>',
      '<li>Đặt sẵn bát thức ăn, bát nước, khay cát và chỗ trốn như hộp giấy hoặc nhà mèo; để khay cát cách xa bát ăn.</li>',
      '<li>Mang theo món đồ có mùi quen thuộc của bé, như chiếc chăn ở nơi cũ, nếu có.</li>',
      '</ul>',
      '<h2>Để bé tự quyết định</h2>',
      '<p>Không ép bé ra khỏi chỗ trốn. Ngồi yên trong phòng, nói chuyện nhẹ nhàng và để bé tự đến gần khi sẵn sàng. Khi bé đã ăn uống, đi vệ sinh bình thường và bắt đầu tò mò, hãy mở rộng dần sang các phòng khác.</p>',
      '<h2>Theo dõi sức khỏe</h2>',
      '<p>Ghi nhận lượng ăn, uống và số lần đi vệ sinh mỗi ngày. Mèo bỏ ăn kéo dài hơn một ngày, nôn, tiêu chảy hoặc không đi tiểu cần được bác sĩ kiểm tra sớm. Nên đưa bé đi khám tổng quát trong vài tuần đầu để bác sĩ đánh giá sức khỏe và lên kế hoạch tiêm phòng, tẩy giun.</p>',
    ),
  },
  {
    category: 'dinh-duong-cham-soc',
    title: 'Chải lông và vệ sinh lông: lịch chăm sóc theo từng loại lông',
    slug: 'chai-long-va-ve-sinh-long-cho-cho-meo',
    summary: 'Lông ngắn, lông dài hay lông xoăn đều cần chăm sóc khác nhau. Gợi ý tần suất chải lông, cắt móng, vệ sinh tai và khi nào nên nhờ đến dịch vụ thẩm mỹ chuyên nghiệp.',
    author: TEAM,
    status: 'PUBLISHED',
    content: html(
      '<p>Chải lông đều đặn giúp loại bỏ lông rụng, hạn chế rối và vón cục, đồng thời là cơ hội để bạn kiểm tra da, phát hiện sớm vết thương, ve hoặc bọ chét. Với mèo, chải lông còn giúp giảm lượng lông bé nuốt vào khi tự liếm.</p>',
      '<h2>Tần suất tham khảo</h2>',
      '<ul>',
      '<li><strong>Lông ngắn</strong>: chải khoảng một đến hai lần mỗi tuần, tăng lên khi bé rụng lông nhiều.</li>',
      '<li><strong>Lông dài hoặc lông xoăn</strong>: nên chải gần như mỗi ngày, chú ý vùng sau tai, nách và đùi, nơi lông dễ rối nhất.</li>',
      '<li>Chải nhẹ, theo chiều lông, dùng lược phù hợp; gặp búi rối thì gỡ từng chút thay vì kéo mạnh.</li>',
      '</ul>',
      '<h2>Móng và tai</h2>',
      '<p>Móng dài có thể quặp vào đệm chân hoặc làm bé đi lại khó chịu; nên kiểm tra khoảng vài tuần một lần và chỉ cắt phần đầu móng, tránh vùng có mạch máu. Tai cần được kiểm tra định kỳ: tai sạch có màu hồng nhạt và ít mùi. Nếu thấy tai đỏ, nhiều dịch, có mùi hôi hoặc bé lắc đầu liên tục, hãy để bác sĩ kiểm tra thay vì tự bơm rửa nhiều lần.</p>',
      '<h2>Khi nào nên nhờ dịch vụ chuyên nghiệp</h2>',
      '<p>Bé lông dày, lông vón nặng, sợ bị cắt móng hoặc không chịu cho vệ sinh tai thường cần người có kinh nghiệm. PetCare Tây Hồ có các dịch vụ Tắm &amp; sấy, Cắt tỉa lông, Cắt móng, Vệ sinh tai và Tắm trị ve bọ chét. Bạn có thể đặt lịch trực tuyến trước ít nhất 24 giờ.</p>',
    ),
  },
  {
    category: 'dinh-duong-cham-soc',
    title: 'Thú cưng thừa cân: hướng dẫn kiểm soát cân nặng từng bước',
    slug: 'thu-cung-thua-can-kiem-soat-can-nang',
    summary: 'Bản nháp: cách nhận biết bé thừa cân, vì sao không nên giảm cân đột ngột và những thay đổi nhỏ trong khẩu phần, vận động.',
    author: TEAM,
    status: 'DRAFT',
    content: html(
      '<p>Thừa cân làm tăng gánh nặng cho khớp, tim và nhiều cơ quan khác ở chó mèo. Việc kiểm soát cân nặng nên bắt đầu bằng việc đánh giá thể trạng của bé cùng bác sĩ.</p>',
      '<h2>Nhận biết</h2>',
      '<ul>',
      '<li>Khó sờ thấy xương sườn dưới lớp mỡ, bụng xệ, vùng eo không còn rõ.</li>',
      '<li>Bé nhanh mệt, thở gấp khi vận động nhẹ.</li>',
      '</ul>',
      '<h2>Nguyên tắc</h2>',
      '<p>Không bắt bé nhịn ăn hoặc giảm khẩu phần đột ngột, đặc biệt với mèo vì nhịn ăn có thể gây hại cho gan. Hãy hỏi bác sĩ về khẩu phần phù hợp, hạn chế đồ ăn vặt và tăng vận động từ từ.</p>',
    ),
  },
  {
    category: 'dinh-duong-cham-soc',
    title: 'Lưu ý chăm sóc thú cưng trong những ngày rét đậm',
    slug: 'luu-y-cham-soc-thu-cung-trong-ngay-ret-dam',
    summary: 'Những ngày trời lạnh, chó mèo nhỏ, lớn tuổi hoặc lông ngắn dễ bị lạnh. Cách giữ ấm, tắm sấy và theo dõi sức khỏe an toàn trong mùa rét.',
    author: TEAM,
    status: 'HIDDEN',
    content: html(
      '<p>Khi nhiệt độ xuống thấp, chó mèo nhỏ, bé lớn tuổi, bé lông ngắn hoặc bé có bệnh nền thường chịu lạnh kém hơn. Một vài điều chỉnh đơn giản trong sinh hoạt giúp bé qua mùa rét thoải mái hơn.</p>',
      '<h2>Giữ ấm cho bé</h2>',
      '<ul>',
      '<li>Chỗ nằm khô ráo, kê cao khỏi sàn lạnh, tránh gió lùa; lót thêm chăn hoặc đệm dày.</li>',
      '<li>Không để bé ngủ ngoài trời hoặc ngoài ban công vào ban đêm.</li>',
      '<li>Với bé lông ngắn hoặc nhỏ con, có thể mặc áo ấm khi ra ngoài nhưng cần chọn vừa vặn, không cản vận động.</li>',
      '</ul>',
      '<h2>Tắm và sấy</h2>',
      '<p>Hạn chế tắm vào ngày quá lạnh; nếu tắm, dùng nước ấm và sấy thật khô lông đến tận gốc trước khi cho bé ra khỏi phòng ấm. Lông ẩm lâu dễ làm bé bị lạnh và sinh vấn đề về da.</p>',
      '<h2>Theo dõi sức khỏe</h2>',
      '<p>Bé run kéo dài, lờ đờ, ho, hắt hơi nhiều hoặc bỏ ăn là những dấu hiệu cần đưa đi khám. Không dùng bóng đèn sưởi, miếng dán nhiệt hay chăn điện cho thú cưng nếu không chắc về độ an toàn.</p>',
    ),
  },
  {
    category: 'luu-tru-dong-hanh',
    title: 'Gửi thú cưng dịp lễ, Tết: đặt chỗ sớm và những lưu ý',
    slug: 'gui-thu-cung-dip-le-tet-dat-cho-som',
    summary: 'Dịp lễ, Tết nhu cầu gửi thú cưng tăng cao nên số chỗ có thể hết sớm. Những việc nên làm trước ngày gửi và quy định nhận, trả thú tại PetCare Tây Hồ.',
    author: TEAM,
    status: 'PUBLISHED',
    content: html(
      '<p>Mùa du lịch, về quê hay những kỳ nghỉ dài là lúc nhiều gia đình cần gửi bé cưng. Vì số chuồng của chi nhánh có hạn, bạn nên đặt chỗ sớm thay vì chờ đến sát ngày đi.</p>',
      '<h2>Quy định đặt chỗ</h2>',
      '<ul>',
      '<li>Mỗi đợt lưu trú từ 1 đến 30 đêm.</li>',
      '<li>Đặt trực tuyến trước ngày nhận ít nhất 1 ngày, hoặc đặt trực tiếp tại quầy nếu còn chỗ.</li>',
      '<li>Chọn loại chuồng theo loài và cân nặng của bé.</li>',
      '</ul>',
      '<h2>Việc nên làm trước ngày gửi</h2>',
      '<ol>',
      '<li>Kiểm tra lịch tiêm phòng: với chó, bé cần có mũi vaccine 5 bệnh còn hạn và được ghi nhận trong hệ thống của PetCare. Nếu chưa, hãy đặt lịch tiêm trước ngày gửi.</li>',
      '<li>Mang theo đồ quen thuộc của bé như đệm, đồ chơi, thức ăn quen kèm hướng dẫn chia bữa.</li>',
      '<li>Ghi rõ thuốc bé đang dùng (nếu có) và số điện thoại liên hệ khẩn.</li>',
      '</ol>',
      '<h2>Nhận và trả thú</h2>',
      '<p>Nhận và trả thú trong giờ mở cửa của chi nhánh. Giờ trả quy định là 12:00, trả muộn hơn sẽ được tính thêm một đêm. Thú cưng chỉ được giao lại sau khi hóa đơn lưu trú đã thanh toán. Trong thời gian bé ở lại, nhân viên chăm sóc ghi nhật ký hằng ngày và bạn xem được ngay trong tài khoản của mình.</p>',
    ),
  },
  {
    category: 'luu-tru-dong-hanh',
    title: 'Các dịch vụ tại PetCare Tây Hồ: từ khám bệnh đến lưu trú',
    slug: 'cac-dich-vu-tai-petcare-tay-ho',
    summary: 'Tổng quan ba nhóm dịch vụ của PetCare Tây Hồ gồm khám và tiêm phòng, thẩm mỹ, lưu trú; cách đặt lịch, giờ mở cửa và địa chỉ chi nhánh.',
    author: TEAM,
    status: 'PUBLISHED',
    content: html(
      '<p>PetCare Tây Hồ là phòng khám và dịch vụ chăm sóc thú cưng dành cho chó, mèo. Chúng tôi gom những nhu cầu chăm sóc thường gặp vào cùng một nơi, để bạn không phải đưa bé đi nhiều địa điểm.</p>',
      '<h2>Khám và tiêm phòng</h2>',
      '<p>Gồm khám tổng quát, khám chuyên khoa, siêu âm, xét nghiệm máu, tẩy giun định kỳ, cạo vôi răng và tiêm phòng. Bác sĩ sẽ khám, giải thích tình trạng và tư vấn hướng chăm sóc phù hợp với từng bé.</p>',
      '<h2>Thẩm mỹ</h2>',
      '<p>Gồm tắm và sấy, cắt tỉa lông, cắt móng, vệ sinh tai và tắm trị ve bọ chét, thực hiện bởi nhân viên chăm sóc có kinh nghiệm với chó mèo.</p>',
      '<h2>Lưu trú</h2>',
      '<p>Chuồng lưu trú theo loài và cân nặng, có nhân viên chăm sóc theo dõi hằng ngày và ghi nhật ký để bạn xem ngay trong tài khoản. Điều kiện tiêm phòng và quy định nhận, trả thú được nêu trong bài hướng dẫn gửi thú cưng.</p>',
      '<h2>Đặt lịch và giờ mở cửa</h2>',
      '<ul>',
      '<li>Đặt lịch khám, tiêm và thẩm mỹ trực tuyến trước ít nhất 24 giờ, hoặc đến quầy để được sắp xếp nếu còn chỗ.</li>',
      '<li>Giờ mở cửa: thứ Hai đến thứ Bảy từ 08:00 đến 12:00 và từ 13:30 đến 19:00; Chủ nhật từ 08:00 đến 12:00.</li>',
      '<li>Địa chỉ: 25 Xuân Diệu, Quảng An, Tây Hồ, Hà Nội.</li>',
      '</ul>',
    ),
  },
  {
    category: 'luu-tru-dong-hanh',
    title: 'Thông báo lịch hoạt động dịp Quốc khánh 2/9 năm 2026',
    slug: 'thong-bao-lich-hoat-dong-dip-quoc-khanh-2026',
    summary: 'Thông báo cũ về việc tiếp nhận khám, thẩm mỹ và lưu trú trong kỳ nghỉ Quốc khánh. Bài đã được gỡ khỏi trang công khai vì hết hiệu lực.',
    author: TEAM,
    status: 'HIDDEN',
    content: html(
      '<p>Nhân dịp nghỉ lễ Quốc khánh, PetCare Tây Hồ xin thông báo đến quý khách một số lưu ý khi sử dụng dịch vụ.</p>',
      '<ul>',
      '<li>Lịch mở cửa và khả năng tiếp nhận trong kỳ nghỉ có thể khác ngày thường; quý khách vui lòng xem giờ mở cửa hiện hành trên trang chi nhánh.</li>',
      '<li>Nhu cầu lưu trú tăng cao trong kỳ nghỉ, quý khách nên đặt chỗ sớm.</li>',
      '<li>Trường hợp khẩn cấp, vui lòng liên hệ trực tiếp chi nhánh bằng điện thoại.</li>',
      '</ul>',
      '<p>Xin cảm ơn sự đồng hành của quý khách.</p>',
    ),
  },
];

const SERVICES: ServiceSeed[] = [
  { name: 'Khám chuyên khoa', group: 'MEDICAL', medicalType: 'EXAM', price: 250_000, priceIsFrom: false, description: 'Bác sĩ khám sâu theo vấn đề cụ thể của bé như da, tiêu hóa, hô hấp, xương khớp. Chưa gồm xét nghiệm và thuốc.' },
  { name: 'Siêu âm ổ bụng', group: 'MEDICAL', medicalType: 'EXAM', price: 350_000, priceIsFrom: false, description: 'Siêu âm quan sát gan, thận, bàng quang và đường tiêu hóa theo chỉ định của bác sĩ. Bác sĩ sẽ hướng dẫn việc nhịn ăn trước khi làm.' },
  { name: 'Xét nghiệm máu tổng quát', group: 'MEDICAL', medicalType: 'EXAM', price: 300_000, priceIsFrom: true, description: 'Công thức máu và một số chỉ số cơ bản giúp bác sĩ đánh giá tình trạng sức khỏe. Xét nghiệm chuyên sâu tính riêng.' },
  { name: 'Tẩy giun định kỳ', group: 'MEDICAL', medicalType: 'EXAM', price: 60_000, priceIsFrom: true, description: 'Công thực hiện và tư vấn lịch tẩy giun theo tuổi và cân nặng của bé. Chưa gồm tiền thuốc.' },
  { name: 'Cạo vôi răng', group: 'MEDICAL', medicalType: 'EXAM', price: 450_000, priceIsFrom: true, description: 'Làm sạch cao răng sau khi bác sĩ đánh giá tình trạng răng miệng. Giá tùy mức độ cao răng và cân nặng của bé.' },
  { name: 'Tắm trị ve bọ chét', group: 'GROOMING', price: 220_000, priceIsFrom: true, description: 'Tắm bằng sản phẩm chuyên dụng, kiểm tra và loại bỏ ve, bọ chét trên da lông. Giá tùy cân nặng và mức độ.' },
  { name: 'Cắt móng', group: 'GROOMING', price: 40_000, priceIsFrom: false, description: 'Cắt, dũa móng và vệ sinh đệm chân, phù hợp với bé khó cắt móng tại nhà.' },
  { name: 'Vệ sinh tai', group: 'GROOMING', price: 60_000, priceIsFrom: false, description: 'Làm sạch tai ngoài bằng dung dịch chuyên dụng. Nếu thấy tai đỏ, nhiều dịch hoặc có mùi hôi, nhân viên sẽ đề nghị bác sĩ kiểm tra.' },
  // Loại chuồng: cân nặng tối đa khác loại đã có (chó 10 / 35 kg, mèo 8 kg) để chọn theo cân nặng không bị nhập nhằng.
  { name: 'Chuồng chó vừa', group: 'BOARDING', price: 260_000, priceIsFrom: false, description: 'Chuồng lưu trú cho chó cỡ vừa.', kennelType: { species: 'DOG', maxWeightKg: 20 } },
  { name: 'Phòng mèo rộng', group: 'BOARDING', price: 250_000, priceIsFrom: false, description: 'Phòng lưu trú rộng hơn cho mèo, có chỗ leo và chỗ ẩn.', kennelType: { species: 'CAT', maxWeightKg: 12 } },
];

/** Số bài / dịch vụ đã có trước lần chạy đầu (đếm từ DB demo 24/11/2026): kỳ vọng tổng = nền + danh sách trên. */
const BASELINE_ARTICLES: Record<Status, number> = { PUBLISHED: 5, DRAFT: 1, HIDDEN: 0 };
const BASELINE_SERVICES = 7;

const log = (line: string) => console.log(line);
/** Chuẩn hóa để so sánh tiêu đề / tên: NFC, bỏ khoảng trắng thừa, không phân biệt hoa thường. */
const norm = (s: string) => s.normalize('NFC').trim().replace(/\s+/g, ' ').toLowerCase();

async function login(email: string): Promise<string> {
  const d = await call<{ accessToken: string }>(null, 'POST', '/api/auth/login', { email, password });
  return d.accessToken;
}

async function listAll<T>(token: string, path: string, params: object): Promise<T[]> {
  const out: T[] = [];
  for (let page = 0; ; page++) {
    const p = await call<Page<T>>(token, 'GET', path, undefined, { ...params, page, size: 100 });
    out.push(...p.content);
    if (page + 1 >= p.totalPages) return out;
  }
}

const countBy = (rows: ArticleRow[]) => rows.reduce<Record<Status, number>>((acc, r) => ({ ...acc, [r.status]: acc[r.status] + 1 }), { PUBLISHED: 0, DRAFT: 0, HIDDEN: 0 });

async function seedArticles(sm: string): Promise<void> {
  const categories = new Map((await call<{ categoryId: number; slug: string }[]>(sm, 'GET', '/api/article-categories')).map((c) => [c.slug, c.categoryId]));
  const rows = await listAll<ArticleRow>(sm, '/api/articles', {});
  const byTitle = new Map(rows.map((r) => [norm(r.title), r]));
  const bySlug = new Map(rows.map((r) => [r.slug, r]));
  let created = 0;
  let skipped = 0;
  for (const a of ARTICLES) {
    const existing = byTitle.get(norm(a.title)) ?? bySlug.get(a.slug);
    let id: number;
    let status: Status;
    if (existing) {
      id = existing.articleId;
      status = existing.status;
      if (norm(existing.title) !== norm(a.title)) {
        log(`  CẢNH BÁO: slug "${a.slug}" đã thuộc bài khác (#${id} "${existing.title}"), bỏ qua "${a.title}"`);
        skipped++;
        continue;
      }
    } else {
      const categoryId = categories.get(a.category);
      if (categoryId === undefined) throw new Error(`Không có chuyên mục "${a.category}" (bài "${a.title}")`);
      const made = await call<{ articleId: number }>(sm, 'POST', '/api/articles', { categoryId, title: a.title, slug: a.slug, summary: a.summary, content: a.content, authorDisplayName: a.author });
      id = made.articleId;
      status = 'DRAFT';
      created++;
      log(`  bài tạo #${id}: ${a.title}`);
    }
    // Chỉ đi tiếp từ DRAFT (bài vừa tạo, hoặc lần chạy trước chết trước khi xuất bản). Bài đã PUBLISHED/HIDDEN do ai đó đổi thì giữ nguyên.
    if (status === 'DRAFT' && a.status !== 'DRAFT') {
      await call(sm, 'POST', `/api/articles/${id}/publish`);
      if (a.status === 'HIDDEN') await call(sm, 'POST', `/api/articles/${id}/hide`);
      log(`  bài #${id} -> ${a.status}`);
    } else if (existing) skipped++;
  }
  log(`Bài viết: tạo ${created}, đã có ${skipped}`);
}

async function seedServices(sm: string, bm: string): Promise<void> {
  const have = new Set((await call<ServiceRow[]>(sm, 'GET', '/api/services')).map((s) => norm(s.name)));
  let created = 0;
  for (const s of SERVICES) {
    if (have.has(norm(s.name))) continue;
    await call(sm, 'POST', '/api/services', {
      name: s.name,
      group: s.group,
      ...(s.medicalType === undefined ? {} : { medicalType: s.medicalType }),
      price: s.price,
      priceIsFrom: s.priceIsFrom, // gửi tường minh: BE coi vắng là true
      ...(s.description === undefined ? {} : { description: s.description }),
      ...(s.kennelType === undefined ? {} : { kennelType: s.kennelType }),
    });
    created++;
    log(`  dịch vụ tạo: ${s.name} (${s.group})`);
  }
  log(`Dịch vụ: tạo ${created}, đã có ${SERVICES.length - created}`);

  // Bật tại chi nhánh bằng BRANCH_MANAGER. GET /branches/{id}/services chỉ liệt kê dịch vụ còn kinh doanh; dịch vụ chưa có dòng = chưa bật.
  const branch = (await call<{ branchId: number; name: string }[]>(bm, 'GET', '/api/branches')).find((b) => b.name === SEED.branch.name);
  if (!branch) throw new Error(`BRANCH_MANAGER không thấy chi nhánh "${SEED.branch.name}"`);
  const ids = new Map((await call<ServiceRow[]>(sm, 'GET', '/api/services')).map((s) => [norm(s.name), s.serviceId]));
  const enabled = new Map((await call<BranchServiceRow[]>(bm, 'GET', `/api/branches/${branch.branchId}/services`)).map((s) => [s.serviceId, s.enabled]));
  let turnedOn = 0;
  for (const s of SERVICES) {
    const id = ids.get(norm(s.name));
    if (id === undefined || !enabled.has(id) || enabled.get(id)) continue; // không thấy ở chi nhánh = đã ngừng kinh doanh, bật sẽ bị 400
    await call(bm, 'PUT', `/api/branches/${branch.branchId}/services/${id}`, { enabled: true });
    turnedOn++;
    log(`  bật tại chi nhánh #${branch.branchId}: ${s.name}`);
  }
  log(`Bật tại chi nhánh #${branch.branchId}: ${turnedOn} dịch vụ mới bật`);
}

/** Đối chiếu từng mục rồi tới tổng; trả số dòng khác kỳ vọng. */
async function verify(sm: string, bm: string): Promise<number> {
  let bad = 0;
  const flag = (ok: boolean, text: string) => {
    if (!ok) bad++;
    log(`  ${ok ? 'ok   ' : 'KHÁC '} ${text}`);
  };
  log('\nTự kiểm bài viết:');
  const rows = await listAll<ArticleRow>(sm, '/api/articles', {});
  const byTitle = new Map(rows.map((r) => [norm(r.title), r]));
  for (const a of ARTICLES) {
    const row = byTitle.get(norm(a.title));
    flag(row?.status === a.status, `${a.title}: ${row?.status ?? '(không thấy)'}, kỳ vọng ${a.status}`);
  }
  const wantTotals = ARTICLES.reduce<Record<Status, number>>((acc, a) => ({ ...acc, [a.status]: acc[a.status] + 1 }), { PUBLISHED: 0, DRAFT: 0, HIDDEN: 0 });
  const got = countBy(rows);
  for (const st of ['PUBLISHED', 'DRAFT', 'HIDDEN'] as const) {
    flag(got[st] === BASELINE_ARTICLES[st] + wantTotals[st], `tổng bài ${st}: ${got[st]}, kỳ vọng ${BASELINE_ARTICLES[st] + wantTotals[st]}`);
  }
  log(`  tổng bài: ${rows.length}`);

  log('\nTự kiểm dịch vụ:');
  const services = await call<ServiceRow[]>(sm, 'GET', '/api/services');
  const byName = new Map(services.map((s) => [norm(s.name), s]));
  const branch = (await call<{ branchId: number; name: string }[]>(bm, 'GET', '/api/branches')).find((b) => b.name === SEED.branch.name);
  const enabled = new Map((await call<BranchServiceRow[]>(bm, 'GET', `/api/branches/${branch?.branchId}/services`)).map((s) => [s.serviceId, s.enabled]));
  for (const s of SERVICES) {
    const row = byName.get(norm(s.name));
    const on = row ? enabled.get(row.serviceId) === true : false;
    flag(row?.group === s.group && on, `${s.name}: ${row ? `${row.group}, ${row.price.toLocaleString('vi-VN')} đ, ${on ? 'bật' : 'CHƯA bật'} tại chi nhánh` : '(không thấy)'}`);
  }
  flag(services.length === BASELINE_SERVICES + SERVICES.length, `tổng dịch vụ: ${services.length}, kỳ vọng ${BASELINE_SERVICES + SERVICES.length}`);
  return bad;
}

async function main(): Promise<void> {
  const sm = await login(SEED.superManager.email);
  const bm = await login(SEED.branchManager.email);
  log(`Seed nội dung: BE ${client.defaults.baseURL}`);
  await seedArticles(sm);
  await seedServices(sm, bm);
  log(`\nTổng số lần ghi (không tính đăng nhập): ${writes}`);
  const bad = await verify(sm, bm);
  if (bad > 0) {
    log(`\n${bad} dòng khác kỳ vọng: dữ liệu đã bị sửa tay hoặc seed chạy trên DB không còn nguyên trạng.`);
    process.exitCode = 3;
  } else log('\nXong, khớp kỳ vọng.');
}

main().catch((e: unknown) => {
  console.error(`\nLỖI (đã ghi ${writes} lần): ${e instanceof Error ? e.message : String(e)}\nChạy lại để làm tiếp (script bỏ qua phần đã có).`);
  process.exitCode = 1;
});
