package com.petcare.module.ai.chat;

/**
 * Câu mẫu cố định của chatbot, không do LLM sinh. Nguyên văn đặc tả: {@link #OUT_OF_SCOPE} (BR-AI-07),
 * {@link #MEDICAL_RECORD} và {@link #NEED_LOGIN} (BR-AI-28), {@link #EMERGENCY} và {@link #DISCLAIMER} (07 §10). Đặc tả
 * không nêu nguyên văn {@link #MEDICAL_REFUSAL} (BR-AI-02), {@link #UNAVAILABLE} (BR-AI-10) và {@link #EMERGENCY_NO_BRANCH}
 * (BR-AI-03, danh sách rỗng): lấy theo mock FE của T57 để giao diện và máy chủ cùng một chữ (ADR-0141).
 * <p>
 * Câu của UC91 (ADR-0142): {@link #NEED_PET_CHOICE} nguyên văn 07 §10; {@link #NO_APPOINTMENT} nguyên văn BR-AI-27 thêm dấu
 * chấm; {@link #NO_PET} đặc tả chỉ nói "câu mẫu hướng dẫn thêm thú" nên chữ do ADR-0142 chọn.
 */
public final class ChatTexts {

    public static final String OUT_OF_SCOPE =
            "Mình chưa có thông tin cho câu hỏi này. Bạn có thể đặt lịch để bác sĩ tư vấn trực tiếp.";
    public static final String MEDICAL_REFUSAL = "Mình không thể chẩn đoán bệnh, kê đơn hay nêu liều dùng thuốc. "
            + "Bạn vui lòng đặt lịch khám để bác sĩ thú y tư vấn trực tiếp.";
    public static final String MEDICAL_RECORD =
            "Mình không xem được hồ sơ bệnh án. Bạn xem ở Hồ sơ sức khỏe của thú hoặc hỏi bác sĩ.";
    public static final String UNAVAILABLE =
            "Trợ lý đang bận, bạn vui lòng thử lại sau ít phút hoặc đặt lịch để được tư vấn trực tiếp.";
    public static final String EMERGENCY = "Đây có thể là tình huống khẩn cấp. Hãy đưa thú tới ngay chi nhánh nhận "
            + "cấp cứu dưới đây hoặc gọi trước khi đến.";
    public static final String EMERGENCY_NO_BRANCH =
            "Đây có thể là tình huống khẩn cấp. Hãy gọi ngay cho chi nhánh Pet Care gần nhất để được hướng dẫn.";
    public static final String NEED_LOGIN = "Vui lòng đăng nhập để xem lịch hẹn / lịch tiêm của bạn.";
    public static final String NEED_LOGIN_PRODUCT = "Vui lòng đăng nhập để mình gợi ý sản phẩm phù hợp với hồ sơ thú cưng của bạn.";
    public static final String NEED_LOGIN_BOARDING = "Vui lòng đăng nhập để xem thông tin đặt chỗ lưu trú của bạn.";
    public static final String NEED_LOGIN_ORDER = "Vui lòng đăng nhập để xem thông tin đơn hàng của bạn.";
    public static final String DISCLAIMER = "Thông tin tham khảo, không thay thế khám thú y.";
    /** Tiền tố bắt buộc khi trả lời bằng kiến thức chung (không có tài liệu nội bộ làm căn cứ), BR-AI-33. */
    public static final String GENERAL_PREFIX = "Thông tin tham khảo chung:";
    /**
     * Chế độ mở (docs/adr/0136 "Đã cài ở T92 (phần 2)"): tiền tố bắt buộc của câu ngoài lĩnh vực thú cưng và câu lưu ý đi kèm.
     * Cố ý KHÔNG bắt đầu bằng {@link #GENERAL_PREFIX} (dấu hai chấm nằm sau "ngoài lĩnh vực thú cưng") để hai tiền tố không nhầm nhau.
     */
    public static final String OPEN_PREFIX = "Thông tin tham khảo chung (ngoài lĩnh vực thú cưng):";
    public static final String OPEN_DISCLAIMER = "Thông tin tham khảo chung, không thay thế ý kiến chuyên gia.";
    public static final String GREETING = "Chào bạn! Mình là trợ lý AI của Pet Care. Bạn cứ hỏi về chăm sóc, dinh dưỡng, "
            + "vệ sinh hay lịch tiêm của chó mèo nhé.";
    public static final String NEED_PET_CHOICE = "Bạn muốn xem lịch tiêm của bé nào?";
    public static final String NEED_PET_CHOICE_PRODUCT = "Bạn muốn gợi ý sản phẩm phù hợp cho bé nào?";
    public static final String NO_APPOINTMENT = "Bạn chưa có lịch hẹn sắp tới.";
    public static final String NO_PET = "Bạn chưa có thú cưng nào trong hồ sơ. Hãy thêm thú cưng để xem lịch tiêm.";
    public static final String NO_PET_PRODUCT = "Bạn chưa có thú cưng nào trong hồ sơ. Hãy thêm thú cưng để nhận gợi ý sản phẩm phù hợp.";
    public static final String NO_BOARDING = "Bạn chưa có đặt chỗ lưu trú nào sắp tới hoặc đang lưu trú.";
    public static final String NO_ORDER = "Bạn chưa có đơn hàng online nào.";
    /** Câu của đường BUSINESS (BR-AI-31, ADR-0134 "Đã cài ở T90"): {@link #BUSINESS_NO_PRICE} nguyên văn đặc tả thêm dấu chấm. */
    public static final String BUSINESS_NO_PRICE =
            "Mình chưa có dữ liệu giá cho dịch vụ này, bạn xem bảng giá hoặc hỏi lễ tân.";
    public static final String BUSINESS_PRICE_HEADER = "Giá dịch vụ tại Pet Care:";
    public static final String BUSINESS_PRICE_NOTE =
            "Giá có thể thay đổi theo từng thú; bạn xem bảng giá hoặc hỏi lễ tân để biết chính xác.";
    public static final String BUSINESS_PRODUCT_PRICE_HEADER = "Giá sản phẩm tại Pet Care:";
    public static final String BUSINESS_PRODUCT_PRICE_NOTE =
            "Bạn có thể bấm vào từng sản phẩm bên dưới để xem chi tiết tại cửa hàng Pet Care.";
    public static final String BUSINESS_NO_BRANCH = "Mình chưa có dữ liệu chi nhánh lúc này, bạn vui lòng hỏi lễ tân.";
    public static final String BUSINESS_BRANCH_HEADER = "Các chi nhánh Pet Care đang hoạt động:";

    public static String needLoginFor(PersonalIntent intent) {
        return switch (intent) {
            case PRODUCT_RECOMMENDATION -> NEED_LOGIN_PRODUCT;
            case BOARDING_UPCOMING -> NEED_LOGIN_BOARDING;
            case ORDER_RECENT -> NEED_LOGIN_ORDER;
            case APPOINTMENT_UPCOMING, VACCINATION_SCHEDULE -> NEED_LOGIN;
        };
    }

    private ChatTexts() {
    }
}
