package com.petcare.platform.cache;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;

/**
 * {@code app.cache.*}: cache Redis cho API công khai và bước tra phiên (docs/adr/0173). Không phải tham số [CFG]: hạ tầng,
 * cấu hình bằng biến môi trường {@code CACHE_*} như {@code app.rate-limit.*}. Mặc định tắt ({@code application.yml},
 * profile {@code test}); profile {@code docker} bật.
 *
 * @param enabled        tắt thì mọi lời gọi đọc thẳng DB, không gọi Redis
 * @param ttl            thời gian sống của một bản cache (mặc định 3 phút)
 * @param breakerSeconds Redis hỏng (lỗi kết nối, hoặc treo quá {@code stallSeconds}) thì bỏ qua Redis bấy nhiêu giây rồi
 *                       thử lại
 * @param stallSeconds   một lệnh quá timeout không mở breaker; chỉ mở khi các lệnh liên tục quá timeout bấy nhiêu giây
 *                       mà không lệnh nào thành công (docs/adr/0179)
 * @param hmacSecret     khóa ký bản cache (Redis không mật khẩu, D056); trống thì dùng {@code jwt.secret}
 */
@Validated
@ConfigurationProperties("app.cache")
public record CacheProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("3m") Duration ttl,
        @DefaultValue("30") @Min(value = 1, message = "breaker-seconds phải từ 1 trở lên") int breakerSeconds,
        @DefaultValue("3") @Min(value = 1, message = "stall-seconds phải từ 1 trở lên") int stallSeconds,
        @DefaultValue("") String hmacSecret) {
}
