-- =====================================================================================================================
-- 03-articles.sql — chuyên mục, bài viết (đủ 5 trạng thái), bình luận mẫu.
-- Chạy SAU 01-base.sql (cần tài khoản SUPER_MANAGER, 4 bác sĩ và 4 khách có tài khoản của file đó):
--
--   docker exec -i petcare-postgres psql -U postgres -d petcare -v ON_ERROR_STOP=1 --single-transaction \
--       < BE/scripts/seed/03-articles.sql
--
-- Không phụ thuộc 02-catalog-stock.sql. Chạy được trên DB đã dùng một thời gian: chỉ từ chối khi trùng tên / slug
-- chuyên mục hoặc slug bài viết của chính file này.
--
-- Ghi đúng như service sẽ ghi (content ArticleService, DoctorArticleService ở origin/dev; BR-BV-01…08, FSM #21 `08` §F.3):
--   * Bài của SUPER_MANAGER: author_account_id NULL, created_by = SUPER_MANAGER, không qua duyệt (BR-BV-07).
--   * Bài của VET: author_account_id = created_by = bác sĩ, tên hiển thị = staff_profiles.full_name (BR-BV-05);
--     PUBLISHED / REJECTED có reviewed_by = SUPER_MANAGER; REJECTED có review_note; PENDING_REVIEW có submitted_at.
--   * first_published_at chỉ có ở bài đã từng xuất bản (PUBLISHED, HIDDEN); mọi bài đều có chuyên mục (V77 chỉ cho
--     DRAFT thiếu chuyên mục, nhánh chưa có V77 thì bắt buộc).
--   * Nội dung là HTML chỉ dùng thẻ Safelist.relaxed() giữ lại (ArticleHtml), không có link / ảnh trong bài.
--   * Ảnh bìa là đường dẫn tương đối /imgs/... trong FE/public (giống tin mặc định của HomePage). API chỉ nhận https
--     khi ảnh bìa được GỬI LÊN; màn sửa bài chỉ gửi ảnh bìa khi đổi, nên sửa bài khác vẫn lưu được.
-- Không ghi audit_logs (việc duyệt bài qua UI có audit), không gửi thông báo duyệt bài.
-- Sau khi chạy: cache công khai (ADR-0173, nếu bật) cũ tối đa 3 phút; job ST22 đưa các bài PUBLISHED vào kho tri thức AI
-- ở lượt kế tiếp (tốn lượt gọi embedding, tắt bằng AI_INDEXING_ENABLED=false).
-- =====================================================================================================================

-- ---------------------------------------------------------------------------------------------------------------------
-- 0. Dữ liệu nguồn
-- ---------------------------------------------------------------------------------------------------------------------
CREATE TEMP TABLE seed_article_category (
    name text PRIMARY KEY,
    slug text NOT NULL UNIQUE
) ON COMMIT DROP;

INSERT INTO seed_article_category VALUES
    ('Tiêm phòng',          'tiem-phong'),
    ('Dinh dưỡng',          'dinh-duong'),
    ('Chăm sóc – làm đẹp',  'cham-soc-lam-dep'),
    ('Bệnh thường gặp',     'benh-thuong-gap'),
    ('Lưu trú',             'luu-tru'),
    ('Tin PetCare',         'tin-petcare');

CREATE TEMP TABLE seed_article (
    slug          text PRIMARY KEY,
    category_slug text     NOT NULL,
    title         text     NOT NULL,
    summary       text,
    cover         text,
    author_email  text,             -- NULL = bài của SUPER_MANAGER (ban biên tập)
    status        text     NOT NULL,
    created_ago   interval NOT NULL,
    published_ago interval,         -- lần xuất bản đầu (PUBLISHED, HIDDEN)
    submitted_ago interval,         -- lần gửi duyệt gần nhất (bài VET)
    reviewed_ago  interval,         -- lần duyệt / từ chối (bài VET)
    updated_ago   interval NOT NULL,
    review_note   text,
    content       text     NOT NULL
) ON COMMIT DROP;

INSERT INTO seed_article VALUES
-- 1. VET Lý Thị Ngọc (Tiêm chủng) — PUBLISHED. Khớp phác đồ của 02-catalog-stock.sql (bảng C của input.md).
('lich-tiem-phong-co-ban-cho-cho-con', 'tiem-phong',
 'Lịch tiêm phòng cơ bản cho chó con: mũi nào, khi nào?',
 'Chó con cần tiêm vaccine 7 bệnh hai mũi cách nhau 3 tuần và vaccine dại từ 12 tuần tuổi, sau đó nhắc lại hằng năm.',
 '/imgs/slide3.png', 'ly_thi_ngoc@gmail.com', 'PUBLISHED',
 interval '44 days', interval '40 days', interval '42 days', interval '40 days', interval '40 days', NULL,
$html$<p>Kháng thể mẹ truyền qua sữa chỉ bảo vệ chó con trong vài tuần đầu đời. Sau đó, tiêm phòng là cách chắc chắn nhất để phòng các bệnh truyền nhiễm nguy hiểm như Care, Parvo hay dại.</p>
<h2>Lịch tiêm tại PetCare</h2>
<ul>
<li><strong>Vaccine 7 bệnh – mũi 1:</strong> từ 6 tuần tuổi.</li>
<li><strong>Vaccine 7 bệnh – mũi 2:</strong> 21 ngày sau mũi 1, khi chó đủ 9 tuần tuổi.</li>
<li><strong>Vaccine dại:</strong> từ 12 tuần tuổi.</li>
<li><strong>Nhắc lại:</strong> mỗi loại vaccine nhắc lại 1 lần mỗi năm.</li>
</ul>
<p>Hệ thống tính lịch theo <em>loại vaccine</em> chứ không theo nhãn hàng, nên dù lần sau tiêm nhãn khác, lịch nhắc của bé vẫn liền mạch. Chỉ các mũi tiêm được ghi nhận tại PetCare mới được dùng để tính mũi kế tiếp; nếu bé đã tiêm ở nơi khác, hãy mang sổ tiêm để bác sĩ ghi chú vào bệnh án.</p>
<h2>Trước và sau khi tiêm</h2>
<ul>
<li>Chỉ tiêm khi bé khỏe: ăn uống bình thường, không sốt, không tiêu chảy. Bác sĩ sẽ khám trước khi tiêm.</li>
<li>Tẩy giun trước khi tiêm khoảng 1 tuần để vaccine đạt hiệu quả tốt hơn.</li>
<li>Chưa tắm và hạn chế cho bé ra ngoài, tiếp xúc chó lạ cho tới khi hoàn tất mũi 2.</li>
</ul>
<blockquote>PetCare gửi email nhắc lịch tái chủng trước ngày đến hạn. Nếu chưa có email, lễ tân sẽ gọi điện nhắc bạn.</blockquote>$html$),

-- 2. VET Lý Thị Ngọc — PUBLISHED.
('lich-tiem-phong-cho-meo', 'tiem-phong',
 'Lịch tiêm phòng cho mèo: vaccine 4 bệnh và vaccine dại',
 'Mèo con tiêm vaccine 4 bệnh từ 8 tuần tuổi, mũi 2 sau 21 ngày, vaccine dại từ 12 tuần tuổi; nhắc lại hằng năm.',
 '/imgs/cat-vet.png', 'ly_thi_ngoc@gmail.com', 'PUBLISHED',
 interval '35 days', interval '32 days', interval '33 days', interval '32 days', interval '32 days', NULL,
$html$<p>Nhiều người nghĩ mèo nuôi trong nhà thì không cần tiêm phòng. Thực tế, virus giảm bạch cầu và các bệnh đường hô hấp ở mèo có thể theo giày dép, quần áo của chúng ta vào nhà.</p>
<h2>Lịch tiêm khuyến nghị</h2>
<ul>
<li><strong>Vaccine 4 bệnh – mũi 1:</strong> từ 8 tuần tuổi.</li>
<li><strong>Vaccine 4 bệnh – mũi 2:</strong> 21 ngày sau mũi 1, khi mèo đủ 11 tuần tuổi.</li>
<li><strong>Vaccine dại:</strong> từ 12 tuần tuổi.</li>
<li><strong>Nhắc lại:</strong> 1 lần mỗi năm cho từng loại.</li>
</ul>
<h2>Một vài lưu ý</h2>
<ul>
<li>Mèo thường căng thẳng khi di chuyển: dùng lồng vận chuyển có lót khăn quen mùi.</li>
<li>Sau tiêm, bé có thể mệt, bỏ ăn nhẹ trong 1 ngày. Nếu sưng to chỗ tiêm, nôn nhiều hoặc khó thở, hãy đưa bé quay lại phòng khám ngay.</li>
<li>Mèo muốn gửi lưu trú cần tiêm đủ vaccine 4 bệnh mũi 2 và vaccine dại mũi 1.</li>
</ul>$html$),

-- 3. SUPER_MANAGER — PUBLISHED.
('dinh-duong-cho-cho-con-12-thang-dau', 'dinh-duong',
 'Chế độ dinh dưỡng giúp chó con phát triển toàn diện trong 12 tháng đầu',
 'Chia nhỏ bữa, chọn thức ăn đúng giai đoạn và theo dõi cân nặng hằng tháng là ba việc quan trọng nhất trong năm đầu đời của chó.',
 '/imgs/slide1.png', NULL, 'PUBLISHED',
 interval '30 days', interval '28 days', NULL, NULL, interval '28 days', NULL,
$html$<p>Năm đầu tiên là giai đoạn chó tăng trưởng nhanh nhất. Ăn thiếu hay thừa đều để lại ảnh hưởng lâu dài lên xương khớp và cân nặng khi trưởng thành.</p>
<h2>Số bữa theo độ tuổi</h2>
<table>
<thead><tr><th>Độ tuổi</th><th>Số bữa mỗi ngày</th></tr></thead>
<tbody>
<tr><td>2 – 3 tháng</td><td>4 bữa</td></tr>
<tr><td>3 – 6 tháng</td><td>3 bữa</td></tr>
<tr><td>6 – 12 tháng</td><td>2 bữa</td></tr>
</tbody>
</table>
<h2>Chọn thức ăn</h2>
<ul>
<li>Ưu tiên thức ăn ghi rõ dành cho chó con (puppy) và đúng kích cỡ giống: giống nhỏ và giống lớn có nhu cầu năng lượng khác nhau.</li>
<li>Đổi loại thức ăn từ từ trong 7 ngày, trộn tăng dần tỷ lệ thức ăn mới để tránh tiêu chảy.</li>
<li>Không cho ăn sô-cô-la, nho, hành, tỏi, xylitol (kẹo cao su không đường) và xương gà nấu chín.</li>
</ul>
<h2>Theo dõi cân nặng</h2>
<p>Cân bé mỗi tháng. Mỗi lần khám, bác sĩ ghi cân nặng vào hồ sơ của bé, nhờ đó bạn xem được đường tăng trưởng trên ứng dụng và nhận tư vấn kịp thời khi bé tăng hoặc sụt cân bất thường.</p>$html$),

-- 4. VET Đặng Minh Khôi (Nội khoa) — PUBLISHED.
('meo-uong-it-nuoc', 'dinh-duong',
 'Mèo uống ít nước: nguyên nhân và cách khắc phục',
 'Mèo vốn ít khát nên dễ thiếu nước, làm tăng nguy cơ sỏi và bệnh thận. Vài thay đổi nhỏ trong nhà giúp bé uống nhiều hơn.',
 '/imgs/cat-food.png', 'dang_minh_khoi@gmail.com', 'PUBLISHED',
 interval '25 days', interval '21 days', interval '23 days', interval '21 days', interval '21 days', NULL,
$html$<p>Tổ tiên của mèo sống ở vùng khô hạn và lấy phần lớn nước từ con mồi. Vì vậy mèo nhà thường không thấy khát, nhất là khi chỉ ăn hạt khô.</p>
<h2>Vì sao cần quan tâm</h2>
<p>Uống ít nước kéo dài làm nước tiểu đặc, dễ tạo sỏi và viêm đường tiết niệu, đặc biệt ở mèo đực đã triệt sản. Đây cũng là yếu tố bất lợi cho thận ở mèo lớn tuổi.</p>
<h2>Giúp mèo uống nhiều hơn</h2>
<ul>
<li>Đặt bát nước xa khay vệ sinh và xa bát ăn.</li>
<li>Dùng bát rộng, nông để râu không chạm thành bát; thay nước mỗi ngày.</li>
<li>Thử máy lọc nước dạng vòi chảy: nhiều mèo thích nước chuyển động.</li>
<li>Bổ sung pate hoặc thức ăn ướt vào khẩu phần.</li>
</ul>
<blockquote>Đưa bé đi khám ngay nếu bé rặn tiểu nhiều lần mà không ra nước tiểu, tiểu ra máu hoặc liếm vùng sinh dục liên tục: đây là tình trạng cấp cứu.</blockquote>$html$),

-- 5. VET Bùi Thị Hằng (Da liễu) — PUBLISHED.
('cham-soc-long-va-da-cho-meo-tai-nha', 'cham-soc-lam-dep',
 'Chăm sóc lông và da cho mèo tại nhà',
 'Chải lông đều đặn, tắm đúng cách và để ý các dấu hiệu bất thường trên da giúp mèo có bộ lông óng mượt, ít bệnh da.',
 '/imgs/slide2.png', 'bui_thi_hang@gmail.com', 'PUBLISHED',
 interval '20 days', interval '18 days', interval '19 days', interval '18 days', interval '18 days', NULL,
$html$<p>Mèo tự liếm lông mỗi ngày, nhưng như thế không đủ, nhất là với mèo lông dài hoặc mèo đang thay lông.</p>
<h2>Chải lông</h2>
<ul>
<li>Mèo lông ngắn: chải 1 – 2 lần mỗi tuần. Mèo lông dài: chải mỗi ngày để tránh lông vón cục.</li>
<li>Chải giúp giảm lượng lông mèo nuốt vào, hạn chế búi lông trong dạ dày.</li>
</ul>
<h2>Tắm</h2>
<ul>
<li>Phần lớn mèo chỉ cần tắm khi thật sự bẩn, khoảng 1 – 2 tháng một lần.</li>
<li>Dùng sữa tắm dành riêng cho mèo, không dùng dầu gội của người vì độ pH khác nhau.</li>
<li>Sấy khô hoàn toàn, nhất là vào mùa lạnh.</li>
</ul>
<h2>Khi nào cần gặp bác sĩ da liễu</h2>
<p>Rụng lông thành mảng tròn, gãi liên tục, da đỏ, có vảy hoặc mùi lạ có thể là nấm, ký sinh trùng hay dị ứng. Đừng tự bôi thuốc của người: một số thành phần gây độc cho mèo khi bé liếm phải.</p>$html$),

-- 6. SUPER_MANAGER — PUBLISHED.
('tam-cho-cho-bao-lau-mot-lan', 'cham-soc-lam-dep',
 'Tắm cho chó bao lâu một lần là đủ?',
 'Tắm quá thường xuyên làm khô da, tắm quá thưa thì dễ có mùi và ký sinh trùng. Tần suất phù hợp phụ thuộc loại lông và thói quen sinh hoạt.',
 '/imgs/blog_post02-BG3_aPUh.jpg', NULL, 'PUBLISHED',
 interval '15 days', interval '14 days', NULL, NULL, interval '14 days', NULL,
$html$<p>Không có một con số chung cho mọi bé chó. Hãy dựa vào loại lông, mức độ vận động và tình trạng da.</p>
<h2>Gợi ý tần suất</h2>
<ul>
<li><strong>Chó lông ngắn, ít ra ngoài:</strong> 3 – 4 tuần một lần.</li>
<li><strong>Chó lông dài hoặc lông xoăn:</strong> 2 – 3 tuần một lần, kết hợp chải lông hằng ngày.</li>
<li><strong>Chó hay chạy nhảy ngoài trời:</strong> có thể 1 – 2 tuần một lần.</li>
</ul>
<h2>Những điều nên tránh</h2>
<ul>
<li>Dùng sữa tắm của người.</li>
<li>Để tai ướt sau khi tắm: dễ viêm tai, nhất là giống tai cụp.</li>
<li>Tắm cho chó con chưa tiêm đủ mũi vaccine hoặc vừa tiêm xong.</li>
</ul>
<p>Dịch vụ <strong>Tắm vệ sinh</strong> tại PetCare gồm tắm, sấy, vệ sinh tai và cắt móng; dịch vụ <strong>Cắt tỉa lông</strong> đã bao gồm tắm. Bạn có thể đặt lịch trực tuyến để không phải chờ.</p>$html$),

-- 7. VET Bùi Thị Hằng — PUBLISHED.
('ve-ran-bo-chet-nhan-biet-va-phong-ngua', 'benh-thuong-gap',
 'Ve, rận và bọ chét: nhận biết và phòng ngừa',
 'Ký sinh trùng ngoài da không chỉ gây ngứa mà còn truyền bệnh máu nguy hiểm. Phòng định kỳ luôn rẻ và an toàn hơn chữa.',
 '/imgs/blog_post03-CuqvOIWv.jpg', 'bui_thi_hang@gmail.com', 'PUBLISHED',
 interval '12 days', interval '10 days', interval '11 days', interval '10 days', interval '10 days', NULL,
$html$<p>Khí hậu nóng ẩm khiến ve và bọ chét sinh sôi quanh năm. Một con bọ chét trưởng thành có thể đẻ hàng chục trứng mỗi ngày trong chăn, thảm, khe sàn nhà.</p>
<h2>Dấu hiệu nhận biết</h2>
<ul>
<li>Thú gãi, cắn liếm liên tục, nhất là vùng gốc đuôi, sau tai, nách.</li>
<li>Thấy hạt đen nhỏ như hạt tiêu trên da (phân bọ chét).</li>
<li>Ve bám ở kẽ ngón chân, trong tai, quanh cổ.</li>
</ul>
<h2>Phòng ngừa</h2>
<ul>
<li>Dùng thuốc phòng ký sinh trùng ngoài da định kỳ theo chỉ định của bác sĩ (thuốc nhỏ gáy, viên nhai hoặc vòng cổ).</li>
<li>Giặt chăn nệm của thú bằng nước nóng, hút bụi nhà thường xuyên.</li>
<li>Kiểm tra lông sau mỗi lần cho thú đi dạo ở bãi cỏ.</li>
</ul>
<blockquote>Thú bỏ ăn, lừ đừ, nướu nhợt nhạt sau khi bị ve bám có thể đã nhiễm bệnh máu do ve truyền: cần xét nghiệm máu sớm.</blockquote>$html$),

-- 8. VET Phan Quang Huy (Ngoại khoa) — PUBLISHED, mới nhất.
('dau-hieu-can-dua-thu-cung-di-kham-ngay', 'benh-thuong-gap',
 '8 dấu hiệu cần đưa thú cưng đi khám ngay',
 'Một số triệu chứng không thể chờ đến lịch hẹn. Nhận biết sớm giúp tăng đáng kể cơ hội điều trị thành công.',
 '/imgs/blog_post01-Ic8URbXk.jpg', 'phan_quang_huy@gmail.com', 'PUBLISHED',
 interval '8 days', interval '7 days', interval '8 days', interval '7 days', interval '7 days', NULL,
$html$<p>Chó mèo thường che giấu cơn đau. Khi bạn nhận ra bất thường, bệnh có thể đã tiến triển. Hãy liên hệ phòng khám ngay khi thấy một trong các dấu hiệu sau:</p>
<ol>
<li>Khó thở, thở há miệng (ở mèo), lưỡi tím tái.</li>
<li>Bụng chướng to nhanh, nôn khan nhiều lần mà không ra gì, nhất là ở chó giống lớn.</li>
<li>Nôn hoặc tiêu chảy ra máu.</li>
<li>Co giật, đi loạng choạng, mất ý thức.</li>
<li>Rặn tiểu mà không ra nước tiểu.</li>
<li>Nghi ăn phải chất độc: thuốc của người, thuốc diệt chuột, sô-cô-la, nho.</li>
<li>Chấn thương: bị xe va, ngã cao, vết cắn sâu, chảy máu không cầm.</li>
<li>Bỏ ăn hoàn toàn trên 24 giờ ở mèo, hoặc kèm lừ đừ, sốt ở chó.</li>
</ol>
<h2>Trên đường đến phòng khám</h2>
<ul>
<li>Giữ thú yên tĩnh, ủ ấm; với chấn thương, đặt thú lên mặt phẳng cứng để di chuyển.</li>
<li>Mang theo bao bì của chất nghi ngộ độc nếu có.</li>
<li>Không tự cho uống thuốc giảm đau của người.</li>
</ul>$html$),

-- 9. SUPER_MANAGER — PUBLISHED. Khớp điều kiện lưu trú (BR-LT-05 theo phác đồ) và loại chuồng của 01-base.sql.
('chuan-bi-truoc-khi-gui-thu-cung-luu-tru', 'luu-tru',
 'Chuẩn bị gì trước khi gửi thú cưng lưu trú?',
 'Điều kiện tiêm phòng, cách chọn loại chuồng theo cân nặng và những đồ nên mang theo để bé yên tâm trong những ngày xa nhà.',
 '/imgs/cat-boarding.png', NULL, 'PUBLISHED',
 interval '6 days', interval '5 days', NULL, NULL, interval '5 days', NULL,
$html$<p>Đi công tác hay về quê dịp lễ, bạn có thể gửi bé ở khu lưu trú của PetCare. Chuẩn bị trước vài việc dưới đây giúp thủ tục nhận chuồng nhanh gọn.</p>
<h2>1. Điều kiện tiêm phòng</h2>
<p>Để bảo vệ tất cả các bé đang lưu trú, hệ thống kiểm tra lịch sử tiêm tại PetCare khi bạn đặt chỗ:</p>
<ul>
<li><strong>Chó:</strong> đã tiêm vaccine 7 bệnh mũi 2 và vaccine dại mũi 1.</li>
<li><strong>Mèo:</strong> đã tiêm vaccine 4 bệnh mũi 2 và vaccine dại mũi 1.</li>
</ul>
<p>Mũi tiêm ở nơi khác chưa được hệ thống ghi nhận, vì vậy nên cho bé tiêm bổ sung tại PetCare trước ngày gửi.</p>
<h2>2. Chọn loại chuồng</h2>
<table>
<thead><tr><th>Loại chuồng</th><th>Phù hợp</th></tr></thead>
<tbody>
<tr><td>Chuồng chó nhỏ</td><td>Chó đến 10 kg</td></tr>
<tr><td>Chuồng chó lớn</td><td>Chó đến 40 kg</td></tr>
<tr><td>Chuồng mèo</td><td>Mèo đến 8 kg</td></tr>
</tbody>
</table>
<h2>3. Nên mang theo</h2>
<ul>
<li>Thức ăn bé đang dùng, đủ cho số ngày gửi, để tránh rối loạn tiêu hóa.</li>
<li>Thuốc đang điều trị (nếu có) kèm hướng dẫn liều.</li>
<li>Một món đồ quen mùi như khăn hoặc đồ chơi.</li>
</ul>
<p>Khi đón bé, bạn thanh toán tại quầy trước khi nhận lại thú cưng.</p>$html$),

-- 10. SUPER_MANAGER — HIDDEN (đã xuất bản rồi ẩn vì hết hiệu lực; không xóa được, BR-BV-02).
('thong-bao-lich-lam-viec-dip-nghi-le', 'tin-petcare',
 'Thông báo lịch làm việc dịp nghỉ lễ',
 'Các chi nhánh PetCare làm việc buổi sáng trong những ngày nghỉ lễ; khu lưu trú vẫn hoạt động bình thường.',
 '/imgs/SpaHotel.svg', NULL, 'HIDDEN',
 interval '104 days', interval '102 days', NULL, NULL, interval '95 days', NULL,
$html$<p>PetCare trân trọng thông báo lịch làm việc trong những ngày nghỉ lễ:</p>
<ul>
<li>Khám, tiêm và làm đẹp: chỉ nhận khách buổi sáng, từ 8:00 đến 12:00.</li>
<li>Khu lưu trú: chăm sóc các bé đang gửi bình thường cả ngày.</li>
</ul>
<p>Lịch hẹn buổi chiều đã đặt trước sẽ được lễ tân liên hệ để đổi giờ. Chúc quý khách và các bé kỳ nghỉ vui vẻ!</p>$html$),

-- 11. VET Đặng Minh Khôi — PENDING_REVIEW (chờ SUPER_MANAGER duyệt).
('non-va-tieu-chay-o-cho', 'benh-thuong-gap',
 'Nôn và tiêu chảy ở chó: khi nào tự theo dõi, khi nào cần đi khám?',
 'Phần lớn trường hợp nôn, tiêu chảy nhẹ tự khỏi sau 24 giờ, nhưng có những dấu hiệu cảnh báo bạn không nên bỏ qua.',
 '/imgs/dog_3344414_1920_1200x675_2dccbb4050.jpg', 'dang_minh_khoi@gmail.com', 'PENDING_REVIEW',
 interval '3 days', NULL, interval '1 day', NULL, interval '1 day', NULL,
$html$<p>Chó hay ăn bậy, nên nôn hoặc đi ngoài phân lỏng một vài lần là chuyện thường gặp. Điều quan trọng là phân biệt lúc nào có thể theo dõi ở nhà và lúc nào cần đến phòng khám.</p>
<h2>Có thể theo dõi tại nhà khi</h2>
<ul>
<li>Bé vẫn tỉnh táo, chơi đùa, uống nước được.</li>
<li>Nôn hoặc tiêu chảy 1 – 2 lần, không lẫn máu.</li>
</ul>
<p>Cho bé nhịn ăn vài giờ (không nhịn nước), sau đó cho ăn lượng nhỏ thức ăn dễ tiêu, chia nhiều bữa.</p>
<h2>Cần đi khám ngay khi</h2>
<ul>
<li>Chó con chưa tiêm đủ vaccine: có thể là Parvo, bệnh tiến triển rất nhanh.</li>
<li>Nôn liên tục, không giữ được nước.</li>
<li>Phân hoặc chất nôn có máu, phân đen như bã cà phê.</li>
<li>Lừ đừ, bụng đau khi chạm vào, kéo dài trên 24 giờ.</li>
</ul>$html$),

-- 12. VET Phan Quang Huy — REJECTED (có lý do, chờ bác sĩ sửa lại).
('cho-cho-an-xuong-co-an-toan-khong', 'dinh-duong',
 'Cho chó ăn xương có an toàn không?',
 'Xương giúp chó sạch răng nhưng cũng có thể gây gãy răng và tắc ruột. Bài viết phân tích lợi và hại.',
 NULL, 'phan_quang_huy@gmail.com', 'REJECTED',
 interval '6 days', NULL, interval '4 days', interval '2 days', interval '2 days',
 'Cần nói rõ không cho ăn xương gà nấu chín và bổ sung phần xử trí khi chó hóc xương, rồi gửi lại.',
$html$<p>Gặm xương là bản năng của chó và giúp làm sạch mảng bám trên răng. Tuy vậy, mỗi năm phòng khám vẫn tiếp nhận nhiều ca gãy răng, hóc xương và tắc ruột.</p>
<h2>Lợi ích</h2>
<ul>
<li>Giảm mảng bám, giúp chó giải tỏa căng thẳng.</li>
</ul>
<h2>Rủi ro</h2>
<ul>
<li>Gãy răng khi gặm xương ống to, cứng.</li>
<li>Mảnh xương sắc làm tổn thương miệng, thực quản, ruột.</li>
</ul>$html$),

-- 13. VET Lý Thị Ngọc — DRAFT (nháp riêng của bác sĩ, chưa gửi duyệt).
('cham-soc-thu-cung-sau-tiem-phong', 'tiem-phong',
 'Chăm sóc thú cưng sau tiêm phòng',
 'Những phản ứng thường gặp sau tiêm và khi nào cần quay lại phòng khám.',
 NULL, 'ly_thi_ngoc@gmail.com', 'DRAFT',
 interval '1 day', NULL, NULL, NULL, interval '20 hours', NULL,
$html$<p>Sau tiêm, bé có thể hơi mệt, ăn ít hoặc sưng nhẹ ở chỗ tiêm trong 1 – 2 ngày. Đây là phản ứng bình thường khi cơ thể tạo miễn dịch.</p>
<p>(Đang viết tiếp: các dấu hiệu dị ứng cần quay lại phòng khám ngay.)</p>$html$),

-- 14. SUPER_MANAGER — DRAFT.
('gioi-thieu-chi-nhanh-petcare-hai-ba-trung', 'tin-petcare',
 'Giới thiệu chi nhánh PetCare Hai Bà Trưng',
 'Chi nhánh thứ hai của PetCare tại 88 Bạch Mai với đủ dịch vụ khám, tiêm phòng, làm đẹp và lưu trú.',
 '/imgs/hero-dog.png', NULL, 'DRAFT',
 interval '2 days', NULL, NULL, NULL, interval '2 days', NULL,
$html$<p>PetCare Hai Bà Trưng tại 88 Bạch Mai, Cầu Dền, Hai Bà Trưng, Hà Nội mở cửa từ thứ Hai đến thứ Bảy (8:00 – 12:00 và 13:30 – 19:00), Chủ nhật làm việc buổi sáng.</p>
<p>Chi nhánh có đủ dịch vụ khám, tiêm phòng, tắm vệ sinh, cắt tỉa lông và khu lưu trú riêng cho chó và mèo.</p>$html$);

CREATE TEMP TABLE seed_article_comment (
    article_slug   text     NOT NULL,
    customer_email text     NOT NULL,   -- email tài khoản của khách ONLINE ở 01-base.sql
    created_ago    interval NOT NULL,
    status         text     NOT NULL,
    hide_reason    text,
    content        text     NOT NULL
) ON COMMIT DROP;

INSERT INTO seed_article_comment VALUES
    ('lich-tiem-phong-co-ban-cho-cho-con', 'nguyen_minh_anh@gmail.com', interval '38 days', 'ACTIVE', NULL,
     'Bài viết rất dễ hiểu. Bé nhà mình 7 tuần tuổi, cuối tuần này mang qua chi nhánh Cầu Giấy tiêm mũi đầu.'),
    ('lich-tiem-phong-co-ban-cho-cho-con', 'pham_quoc_viet@gmail.com', interval '30 days', 'ACTIVE', NULL,
     'Cho mình hỏi nếu lỡ trễ mũi 2 vài ngày thì có phải tiêm lại từ đầu không ạ?'),
    ('lich-tiem-phong-cho-meo', 'le_thi_hoa@gmail.com', interval '29 days', 'ACTIVE', NULL,
     'Mèo nhà mình chỉ ở trong nhà nên trước giờ chưa tiêm, đọc xong mới thấy cần đi tiêm sớm.'),
    ('meo-uong-it-nuoc', 'tran_gia_huy@gmail.com', interval '17 days', 'ACTIVE', NULL,
     'Mua máy lọc nước dạng vòi xong bé uống nhiều hẳn, cảm ơn bác sĩ!'),
    ('cham-soc-long-va-da-cho-meo-tai-nha', 'nguyen_minh_anh@gmail.com', interval '15 days', 'ACTIVE', NULL,
     'Mèo lông dài nhà mình hay bị vón lông ở bụng, giờ mới biết phải chải hằng ngày.'),
    ('dau-hieu-can-dua-thu-cung-di-kham-ngay', 'le_thi_hoa@gmail.com', interval '5 days', 'ACTIVE', NULL,
     'Nên lưu bài này lại, gặp chuyện là hoảng không nhớ gì cả.'),
    ('dau-hieu-can-dua-thu-cung-di-kham-ngay', 'pham_quoc_viet@gmail.com', interval '4 days', 'HIDDEN',
     'Quảng cáo dịch vụ bên ngoài, không liên quan nội dung bài viết',
     'Bên mình nhận chở thú cưng đi khám 24/7 giá rẻ, liên hệ số 09xx xxx xxx.'),
    ('chuan-bi-truoc-khi-gui-thu-cung-luu-tru', 'tran_gia_huy@gmail.com', interval '3 days', 'ACTIVE', NULL,
     'Tết này mình định gửi bé Corgi 12 kg, vậy là phải đặt chuồng chó lớn đúng không ạ?');

-- ---------------------------------------------------------------------------------------------------------------------
-- 1. Kiểm tra trước khi ghi
-- ---------------------------------------------------------------------------------------------------------------------
DO $$
DECLARE
    missing text;
BEGIN
    SELECT string_agg(e.email, ', ') INTO missing
    FROM (SELECT 'tran_thi_thu_ha@gmail.com' AS email
          UNION SELECT author_email FROM seed_article WHERE author_email IS NOT NULL
          UNION SELECT customer_email FROM seed_article_comment) e
    LEFT JOIN accounts a ON a.email = e.email
    WHERE a.id IS NULL;
    IF missing IS NOT NULL THEN
        RAISE EXCEPTION 'Thiếu tài khoản của 01-base.sql: % — chạy 01-base.sql trước', missing;
    END IF;

    SELECT string_agg(c.name, ', ') INTO missing
    FROM seed_article_category c
    JOIN article_categories ac ON ac.name = c.name OR ac.slug = c.slug;
    IF missing IS NOT NULL THEN
        RAISE EXCEPTION 'Chuyên mục đã có (trùng tên hoặc slug): % — 03-articles.sql chỉ chạy một lần', missing;
    END IF;

    SELECT string_agg(s.slug, ', ') INTO missing
    FROM seed_article s JOIN articles a ON a.slug = s.slug;
    IF missing IS NOT NULL THEN
        RAISE EXCEPTION 'Bài viết đã có (trùng slug): % — 03-articles.sql chỉ chạy một lần', missing;
    END IF;

    SELECT string_agg(s.slug, ', ') INTO missing
    FROM seed_article s
    LEFT JOIN accounts a ON a.email = s.author_email
    WHERE s.author_email IS NOT NULL AND a.role <> 'VET';
    IF missing IS NOT NULL THEN
        RAISE EXCEPTION 'Tác giả của bài % không phải VET', missing;
    END IF;
END $$;

-- ---------------------------------------------------------------------------------------------------------------------
-- 2. Chuyên mục (BR-BV-04), tạo trước bài viết cũ nhất.
-- ---------------------------------------------------------------------------------------------------------------------
INSERT INTO article_categories (name, slug, is_hidden, created_at, updated_at)
SELECT name, slug, false, now() - interval '110 days', now() - interval '110 days'
FROM seed_article_category;

-- ---------------------------------------------------------------------------------------------------------------------
-- 3. Bài viết
-- ---------------------------------------------------------------------------------------------------------------------
INSERT INTO articles (category_id, title, slug, cover_image_url, summary, content, author_display_name, status,
                      first_published_at, created_by, author_account_id, review_note, submitted_at, reviewed_by,
                      reviewed_at, created_at, updated_at)
SELECT ac.id, s.title, s.slug, s.cover, s.summary, s.content,
       COALESCE(sp.full_name, 'Ban biên tập PetCare'),
       s.status,
       now() - s.published_ago,
       COALESCE(author.id, sm.id),
       author.id,
       s.review_note,
       CASE WHEN s.status IN ('PENDING_REVIEW', 'PUBLISHED', 'REJECTED') THEN now() - s.submitted_ago END,
       CASE WHEN s.reviewed_ago IS NOT NULL THEN sm.id END,
       now() - s.reviewed_ago,
       now() - s.created_ago,
       now() - s.updated_ago
FROM seed_article s
JOIN article_categories ac ON ac.slug = s.category_slug
CROSS JOIN (SELECT id FROM accounts WHERE email = 'tran_thi_thu_ha@gmail.com') sm
LEFT JOIN accounts author ON author.email = s.author_email
LEFT JOIN staff_profiles sp ON sp.account_id = author.id;

-- ---------------------------------------------------------------------------------------------------------------------
-- 4. Bình luận của khách (BR-BV-08): chỉ trên bài PUBLISHED; bình luận ẩn do SUPER_MANAGER ẩn kèm lý do.
-- ---------------------------------------------------------------------------------------------------------------------
INSERT INTO article_comments (article_id, customer_id, content, status, hidden_by, hide_reason, hidden_at,
                              created_at, updated_at)
SELECT ar.id, cu.id, c.content, c.status,
       CASE WHEN c.status = 'HIDDEN' THEN sm.id END,
       c.hide_reason,
       CASE WHEN c.status = 'HIDDEN' THEN now() - c.created_ago + interval '3 hours' END,
       now() - c.created_ago,
       now() - c.created_ago + CASE WHEN c.status = 'HIDDEN' THEN interval '3 hours' ELSE interval '0' END
FROM seed_article_comment c
JOIN articles ar ON ar.slug = c.article_slug AND ar.status = 'PUBLISHED'
JOIN accounts a ON a.email = c.customer_email
JOIN customers cu ON cu.account_id = a.id
CROSS JOIN (SELECT id FROM accounts WHERE email = 'tran_thi_thu_ha@gmail.com') sm;

DO $$
BEGIN
    IF (SELECT count(*) FROM article_comments ac JOIN articles a ON a.id = ac.article_id
        WHERE a.slug IN (SELECT article_slug FROM seed_article_comment)) <> (SELECT count(*) FROM seed_article_comment) THEN
        RAISE EXCEPTION 'Có bình luận không ghi được (bài chưa PUBLISHED hoặc khách chưa liên kết tài khoản)';
    END IF;
END $$;

-- Tóm tắt (hiện ra khi chạy).
SELECT 'article_categories' AS bang, NULL AS trang_thai, count(*) FROM article_categories
UNION ALL
SELECT 'articles', status, count(*) FROM articles GROUP BY status
UNION ALL
SELECT 'article_comments', status, count(*) FROM article_comments GROUP BY status
ORDER BY 1, 2;
