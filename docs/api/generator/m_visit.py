from lib import Module

m = Module(
    key="visit", title="Visit & Clinical API v1", codes="TN, KB", owner="BE-1",
    sources="01 UC25, UC44–UC49, UC52, UC53; 02 BR-TN-01…09, BR-KB-01…06, BR-KH-04, 05, 07, BR-CN-05, BR-BH-02; 03 #4 Visit (+ Lịch hẹn#3, #7, #8, Order#1, #4, #6, Care Task#5, #6); 04 §6; 05 §6 (visits, visit_assignments, medical_records, medical_record_addenda, prescription_items, vaccinations)",
    intro="Tiếp nhận, hàng đợi, gán / gọi / gán lại lượt, hoàn tất / hủy lượt; bệnh án, bản bổ sung, kê đơn, tiêm chủng; hồ sơ sức khỏe thú cưng.",
    frozen=[
        "UC55–UC56 nội trú là tầng 3 (UC50 phẫu thuật đã bỏ, ADR-0125).",
        "Thêm / đổi / xóa dòng dịch vụ, hàng của Order nguồn VISIT (UC67) thuộc module sales: `/orders/{orderId}/lines`.",
        "ST04 nhắc tái chủng / tái khám, ST06 trừ kho khi tiêm (chạy trong `POST …/vaccinations`) và ST07 (tầng 3) không có endpoint riêng.",
        "Lịch sử cân nặng đọc ở module customer: `GET /pets/{petId}/weights`.",
    ],
    tags={
        "Queue": "Tiếp nhận và hàng đợi (UC44–UC47)",
        "Completion": "Hoàn tất, hủy lượt (UC45, UC48, UC49, UC52)",
        "Medical record": "Bệnh án, cân nặng, bản bổ sung (UC48, UC53)",
        "Prescriptions": "Kê đơn (UC48, BR-KB-03)",
        "Vaccinations": "Tiêm chủng (UC49, BR-KB-04)",
        "Health record": "Hồ sơ sức khỏe thú cưng (UC25, UC53)",
    },
    security=[
        "Nhân viên chỉ thấy và thao tác Visit của chi nhánh mình. Chỉ người được gán gọi lượt, ghi bệnh án, kê đơn, tiêm, hoàn tất (BR-TN-05, BR-KB-01).",
        "Tiếp nhận tạo Visit, chuyển lịch hẹn và mở Order trong một transaction (03 Phụ lục, 06 §4.1). Hoàn tất / hủy lượt tương tự.",
        "Ghi mũi tiêm: sinh dòng Order, khóa lô FEFO, ghi mũi, trừ kho, đánh dấu mũi cũ và hủy Care Task trong một transaction theo thứ tự ở 06-module-contracts §3 (docs/adr/0074). Xóa mũi ghi nhầm đi ngược lại.",
        "`internalNote` và bản bổ sung `isInternal` không bao giờ trả cho khách (BR-KB-01, BR-KH-07).",
        "Gán lại lượt đã gọi, bản bổ sung bệnh án ghi audit (BR-TN-08, BR-KB-01, BR-QT-15).",
        "Thú đã mất không được tiếp nhận (BR-TN-01, BR-KH-05).",
    ],
    assumptions=[
        ("A1", "Danh sách hàng đợi trả theo thứ tự ưu tiên của BR-TN-04 (`priorityClass` EMERGENCY → APPOINTMENT → WALK_IN, rồi `queueSortKey`, rồi `visitId`). Không gửi `date`: lượt WAITING / IN_PROGRESS của mọi ngày (lượt dở hôm trước không bị giấu); `status` COMPLETED / CANCELLED thì chỉ lượt check-in hôm nay. Không gửi `status`: chỉ WAITING + IN_PROGRESS. Gửi `date`: lượt check-in trong ngày đó (giờ Việt Nam), không gửi `status` thì mọi trạng thái (docs/adr/0060)", "BR-TN-04; BR-QT-08 (lượt dở phải tìm được)"),
        ("A2", "UC47 'Xác định ca cấp cứu' sau khi đã tiếp nhận: `POST …/mark-emergency` khi Visit còn WAITING; hạng → EMERGENCY, `queueSortKey` = thời điểm đánh dấu (như A10). VET nào của chi nhánh cũng đánh dấu được (docs/adr/0061)", "UC47 có actor A07, A06; tiếp nhận chỉ do A06"),
        ("A3", "Sắp lại thứ tự hàng đợi bằng cách đặt Visit trước một Visit khác; server tính lại `queue_sort_key`. Lượt được sắp nhận hạng (`priorityClass`) của lượt đích, khóa = khóa đích − 1 µs, các lượt cùng hạng phía sau bị trùng thì dồn +1 µs. Ca cấp cứu chỉ sắp giữa các ca cấp cứu (vào nhóm cấp cứu dùng mark-emergency). Đã đứng ngay trước lượt đích: 200, không đổi gì (docs/adr/0061)", "05 `visits.queue_sort_key`: lễ tân sắp lại thì sửa cột này; BR-TN-04"),
        ("A4", "Lý do hủy lượt không bắt buộc", "BR-TN-07 không yêu cầu; `visits.cancel_reason` cho phép null"),
        ("A5", "Thiếu tồn khi kê đơn: request đầu trả 400 `BR-KB-03` kèm số tồn trong message; FE gửi lại với `shortageResolution`", "BR-KB-03: báo số tồn rồi VET chọn giảm số lượng hoặc mua ngoài"),
        ("A6", "Ngày tiêm = ngày hiện tại theo giờ Việt Nam, không cho chọn", "BR-KB-04 trừ kho ngay khi ghi nhận; 05 `administered_on` không ở tương lai"),
        ("A7", "Bản bổ sung bệnh án do VET của chi nhánh nơi khám ghi, sau khi Visit COMPLETED", "BR-KB-01: chỉ VET; sau khi khóa mới có bản bổ sung"),
        ("A8", "Cân nặng khi khám ghi bằng endpoint riêng, mỗi lần là một bản ghi", "05 `weight_records` là LOG"),
        ("A9", "Ngoài giờ mở cửa (trước giờ mở, giờ nghỉ giữa ca, ngày nghỉ) chỉ tiếp nhận ca đánh dấu cấp cứu ở chi nhánh có cờ, kể cả check-in lịch hẹn đến sớm trong cửa sổ BR-TN-02", "03 #1 Visit liệt kê cả điều kiện giờ mở cửa / cấp cứu lẫn cửa sổ check-in (docs/adr/0059 Q1)"),
        ("A10", "`isEmergency` = true → hạng `EMERGENCY`, `queueSortKey` = giờ check-in, cả trong giờ và khi có lịch hẹn", "Endpoint gộp UC47 cho A06 (docs/adr/0059 Q2)"),
        ("A11", "Có `appointmentId` thì `serviceId` bị bỏ qua (dịch vụ của lịch); `petId` phải là thú của lịch, khác → 400 `BR-TN-01`", "BR-TN-01: 1 Visit cho đúng 1 thú; BR-LH-01: lịch có 1 thú, 1 dịch vụ"),
        ("A12", "Lịch hẹn mà dịch vụ bị tắt tại chi nhánh hoặc đã ngừng kinh doanh sau khi đặt vẫn tiếp nhận được (giá snapshot theo giá lúc tiếp nhận); khách walk-in vẫn bị từ chối 400 `BR-LH-01` nếu dịch vụ đã ngừng hoặc đang tắt", "BR-LH-01 là điều kiện đặt lịch (UC39); 03 #1 không liệt kê (docs/adr/0088, thay 0059 Q3)"),
        ("A13", "CARETAKER xem hàng đợi chung của chi nhánh (#2) và chi tiết mọi lượt của chi nhánh (#4); 01 không có use case cho A08 xem lượt của người khác (docs/adr/0060)", "BR-TN-04 'một hàng đợi chung'; UC23 cho A08 tra khách / thú toàn chuỗi; schema `Visit` không có dữ liệu y tế"),
        ("A14", "SUPER_MANAGER xem chi tiết lượt (#4) của mọi chi nhánh, để xem lượt cần gán lại khi chi nhánh không còn BRANCH_MANAGER hoạt động; `visitId` lấy từ thông báo khóa tài khoản gửi SUPER_MANAGER. Hàng đợi chi nhánh (#2) vẫn chỉ cho A05–A08 (docs/adr/0063)", "03 Visit#4; BR-QT-11 (thông báo kèm việc dở); trả Q2"),
        ("A15", "Gán lại lượt đã gọi (#9) khi người phụ trách hiện tại không còn đủ điều kiện phụ trách lượt: không ACTIVE hoặc bị khóa, khác chi nhánh, hoặc sai chức vụ với nhóm dịch vụ (đổi chức vụ khi còn lượt, docs/adr/0031 Q4). Không xét cờ `needsReassign`; gán lại thì gỡ cờ (docs/adr/0063)", "BR-TN-08 'không còn ACTIVE (bị khóa)'; BR-TN-05"),
        ("A16", "Lượt Khám/Tiêm (MEDICAL) hoàn tất khi Order không còn dòng dịch vụ loại Khám hoặc Tiêm nào (VET xóa dòng tự sinh) thì bị từ chối 400 `BR-KB-02`; 03 Visit#5 chỉ nêu điều kiện cho 'có Khám' và 'chỉ có Tiêm' (docs/adr/0069)", "BR-KB-02; tránh Order PENDING không có dịch vụ"),
        ("A17", "Bản bổ sung (#15) cho lượt MEDICAL đã COMPLETED chưa có dòng bệnh án (lượt chỉ tiêm): tạo bệnh án rỗng đã khóa rồi thêm bản bổ sung; thú đã mất hoặc đã chuyển chủ vẫn thêm được (BR-KH-05 'chỉ đọc' hiểu là hồ sơ thú) (docs/adr/0070)", "BR-KB-01, BR-KB-04: sai sót sau COMPLETED ghi bằng bản bổ sung; FK addenda cần dòng bệnh án"),
        ("A18", "Mũi gợi ý (#18): chưa từng tiêm loại đó → mũi nhỏ nhất đang dùng; đã tiêm → mũi đang dùng nhỏ nhất lớn hơn số mũi đã chụp của mũi gần nhất; không còn mũi lớn hơn → mũi lớn nhất (nhắc lại định kỳ); phác đồ rỗng → null (docs/adr/0073)", "BR-KB-04; BR-SP-02 mọi mũi có khoảng cách tới mũi kế tiếp > 0; erd `vaccinations.next_due_date` NOT NULL"),
        ("A19", "#18 chỉ đọc: VET đang phụ trách lượt xem được ở mọi trạng thái; ghi mũi (#19) mới chặn lượt không IN_PROGRESS (docs/adr/0073)", "Contract #18 không có 409; khuôn #12"),
        ("A20", "#18: `products` chỉ gồm sản phẩm đang kinh doanh có tồn khả dụng > 0 tại chi nhánh của lượt, theo tên (rỗng vẫn 200); `lastDose` là mũi gần nhất ở mọi chi nhánh, kể cả mũi của chính lượt; thú không có ngày sinh → `underMinAge` false (docs/adr/0073)", "BR-KB-04, BR-KO-01; 04 nguyên tắc 8 (thú dùng chung toàn chuỗi)"),
        ("A21", "Ghi mũi (#19): mũi phải thuộc phác đồ đang dùng của đúng loài và đúng loại đã chọn; sản phẩm phải là vaccine đang kinh doanh của loại đó và còn tồn khả dụng tại chi nhánh của lượt; cùng thú, cùng loại: mọi mũi cũ chưa bị thay thế được đánh dấu `superseded` và Care Task `VACCINE_*` còn OPEN của chúng bị hủy (docs/adr/0074)", "BR-KB-04, BR-TB-03; 03 Care Task#5"),
        ("A22", "Hết tồn: kiểm trước nên trả `BR-KB-04`; nếu lô bị lấy hết giữa lúc kiểm và lúc ghi thì trả `BR-KO-05` (vẫn 400, không ghi gì) (docs/adr/0074)", "BR-KB-04, BR-KO-05; exception qua callee MANDATORY đã đánh rollback-only"),
        ("A23", "Gửi lại cùng request ghi thêm một mũi nữa (không chống trùng); ghi nhầm thì xóa bằng #20 khi lượt còn IN_PROGRESS (docs/adr/0074)", "Docs không có rule chặn trùng mũi trong một lượt"),
        ("A24", "Xóa mũi (#20): người gọi phải là VET phụ trách **hiện tại** của lượt, không cần là người đã ghi mũi. Chỉ người phụ trách ghi được mũi (#19) và gán lại lượt đã gọi chuyển quyền của người cũ sang người mới (BR-TN-08), nên 'VET đã ghi mũi đó' trùng với người phụ trách hiện tại; sau khi gán lại, người cũ không xóa được nữa (docs/adr/0075)", "BR-KB-04 'VET xóa được mũi mình đã ghi nhận'; BR-TN-08"),
        ("A25", "Sau khi xóa mũi X chưa bị thay thế, mũi còn lại mới nhất cùng thú và cùng loại vaccine (ngày tiêm mới nhất, cùng ngày thì ghi sau) hết `superseded` để nhắc tái chủng tính lại theo nó; xóa mũi đã bị thay thế thì mũi khác không đổi. Care Task đã hủy khi ghi X không mở lại (docs/adr/0075)", "BR-TB-03 'mũi đã tiêm lại khi có mũi mới hơn cùng loại'; 03 Care Task CANCELLED là trạng thái cuối"),
        ("A26", "Kê đơn (#16) gửi `shortageResolution` nhưng tồn khả dụng lúc ghi đã đủ: bỏ qua lựa chọn, sinh dòng Order DRUG với số lượng yêu cầu (docs/adr/0077)", "BR-KB-03 'Đủ tồn: sinh 1 dòng Order'; mua ngoài chỉ khi thiếu tồn"),
        ("A27", "`REDUCE_TO_AVAILABLE` khi tồn khả dụng bằng 0: 400 `BR-KB-03`, không ghi gì — chỉ chọn được mua ngoài (docs/adr/0077)", "05 `prescription_items.quantity > 0`"),
        ("A28", "Tồn khả dụng khi kê đơn = tổng các lô chưa hết hạn tại chi nhánh của lượt, không trừ thuốc đã kê chưa thu; thiếu thật sẽ bị chặn lúc thu (BR-BH-04) (docs/adr/0077)", "BR-KO-01; tầng 1 không giữ hàng"),
        ("A29", "Gửi lại cùng request kê thêm một dòng nữa (không chống trùng); lượt chưa có bệnh án thì tạo bệnh án rỗng trong cùng transaction; thuốc không tồn tại, không phải thuốc kê đơn hoặc đã ngừng kinh doanh là 400 `BR-KB-03`, kể cả khi chọn mua ngoài (docs/adr/0077)", "Docs không có rule chặn trùng (khuôn A23); FK `prescription_items.medical_record_id`; BR-SP-01"),
        ("A30", "Xóa dòng đơn thuốc (#17): người gọi phải là VET phụ trách **hiện tại**, không cần là người đã kê. Dòng mua ngoài cũng xóa được (chỉ xóa dòng đơn, không có dòng Order). Bệnh án rỗng do #16 tạo được giữ nguyên khi xóa dòng cuối, nên thú vẫn bị khóa đổi loài. Xóa cứng, ghi audit `PRESCRIPTION_ITEM_REMOVED` (docs/adr/0078)", "BR-BH-02 'chỉ người thêm được xóa dòng khi OPEN', BR-TN-08; contract #17 'xóa dòng đơn thuốc'; erd §0 / §13 mục 21; không có rule xóa bệnh án"),
        ("A31", "`GET /visits` nhận thêm `page` / `size` (tùy chọn). Gửi một trong hai: `data` vẫn là mảng nhưng chỉ một trang (mặc định 20, tối đa 100), thứ tự như A1, tổng số lượt ở header `X-Total-Count`. Không gửi cả hai: trả hết như trước, để quầy lễ tân thấy đủ hàng đợi. Màn hình xem theo `date` nên gửi `page` / `size` (docs/adr/0180)", "Đo 500 VU: danh sách cả ngày trả hơn 1.000 lượt mỗi lần"),
    ],
    questions=[
        ("Q1", "Dòng dịch vụ tự sinh khi tiếp nhận có thể bị VET đổi (BR-TN-01). Nếu đổi từ dịch vụ thường sang dịch vụ loại Khám thì có hủy nhắc tái khám như Visit#1 có dịch vụ Khám không?", "TBD (PO), tạm chỉ xét tại Visit#1 (06 G5)", "03 Care Task#6"),
        ("Q2", "Visit#4 cho SUPER_MANAGER gán lại lượt đã gọi khi chi nhánh không còn BRANCH_MANAGER ACTIVE, nhưng #2 / #4 chỉ cho A05–A08 xem lượt. SUPER_MANAGER tìm lượt cần gán lại bằng cách nào?", "Đã chốt: A14 (docs/adr/0063)", "03 Visit#4; 00-method §3.3"),
        ("Q3", "Khóa tài khoản đánh dấu lượt IN_PROGRESS của người bị khóa là cần gán lại (needsReassign). Mở khóa có gỡ cờ này không, khi người phụ trách đã ACTIVE trở lại?", "Đã chốt 2026-11-01 (người dùng thay PO, docs/adr/0088): mở khóa gỡ cờ của lượt mà người đó lại phụ trách được (ACTIVE, đúng chi nhánh, đúng chức vụ); giữ cờ nếu không (A15)", "03 Tài khoản#7, #8; BR-QT-12; erd visits.needs_reassign"),
        ("Q4", "Xóa mũi ghi nhầm (#20) có mở lại Care Task tái chủng đã bị hủy khi ghi mũi đó (Care Task#5) không?", "TBD (PO); tạm không mở lại — CANCELLED là trạng thái cuối (03 §10), mũi cũ hết `superseded` nên ST04 nhắc lại được (docs/adr/0075)", "03 Care Task#5; BR-TB-03"),
    ],
)

m.param("VisitId", "visitId", "path", "int64")
m.param("PetId", "petId", "path", "int64")
m.param("PrescriptionItemId", "itemId", "path", "int64")
m.param("VaccinationId", "vaccinationId", "path", "int64")

m.schema("VisitStatus", None, enum=["WAITING", "IN_PROGRESS", "COMPLETED", "CANCELLED"], desc="03 #4")
m.schema("PriorityClass", None, enum=["EMERGENCY", "APPOINTMENT", "WALK_IN"], desc="BR-TN-03, 04. Hạng trong hàng đợi; lễ tân sắp lại / xác định cấp cứu có thể đổi (A2, A3) — có lịch hẹn hay không xem `appointmentId`")
m.schema("CreateVisitRequest", {
    "petId": "int64",
    "appointmentId": "int64?|Có = check-in lịch hẹn; không = walk-in",
    "serviceId": "int64?|Bắt buộc với walk-in; có lịch hẹn thì lấy dịch vụ của lịch",
    "isEmergency": "bool?|Bắt buộc true khi tiếp nhận ngoài giờ (BR-CN-05)",
}, required=["petId"])
m.schema("Visit", {
    "visitId": "int64", "code": "string", "branchId": "int64", "customerId": "int64",
    "customerName": "string|Họ tên chủ tại thời điểm tiếp nhận",
    "petId": "int64", "petName": "string", "species": "enum:DOG,CAT,OTHER", "appointmentId": "int64?",
    "serviceGroup": "enum:MEDICAL,GROOMING", "status": "ref:VisitStatus", "priorityClass": "ref:PriorityClass",
    "queueSortKey": "datetime", "assigneeId": "int64?", "assigneeName": "string?",
    "needsReassign": "bool|Người phụ trách bị khóa (BR-QT-11, BR-TN-08)", "orderId": "int64",
    "checkedInAt": "datetime", "calledAt": "datetime?", "completedAt": "datetime?", "cancelledAt": "datetime?",
    "cancelReason": "string?",
})
m.schema("AssignRequest", {"assigneeId": "int64|VET cho MEDICAL, CARETAKER cho GROOMING (BR-TN-05)"})
m.schema("AssignResult", {
    "visit": "ref:Visit",
    "assigneeOffline": "bool|true = đã cảnh báo người được gán đang offline, không chặn (BR-TN-06)",
})
m.schema("MoveVisitRequest", {"placeBeforeVisitId": "int64|Visit WAITING cùng chi nhánh (A3)"})
m.schema("ReassignRequest", {"assigneeId": "int64|Người phụ trách mới: VET cho MEDICAL, CARETAKER cho GROOMING (BR-TN-05)",
                            "reason": "string:300|Lý do gán lại, bắt buộc (BR-TN-08)"})
m.schema("CancelVisitRequest", {"reason": "string:300?|Lý do hủy (không bắt buộc, A4)"}, required=[])
m.schema("PrescriptionItem", {
    "itemId": "int64", "productId": "int64", "productName": "string", "quantity": "int",
    "dosageInstructions": "string:500", "isExternalPurchase": "bool|Mua ngoài: vẫn in trên đơn, không sinh dòng Order",
    "externalReason": "enum:OUT_OF_STOCK_AT_PRESCRIBE,OUT_OF_STOCK_AT_PAYMENT?", "orderLineId": "int64?",
})
m.schema("Addendum", {
    "addendumId": "int64", "content": "string", "isInternal": "bool", "createdBy": "int64",
    "createdByName": "string", "createdAt": "datetime",
})
m.schema("VaccinationRecord", {
    "vaccinationId": "int64", "visitId": "int64", "branchId": "int64", "vaccineTypeId": "int64",
    "vaccineTypeName": "string", "protocolId": "int64", "doseNumber": "int", "productId": "int64",
    "productName": "string", "lotNumber": "string?", "expiryDate": "date?", "administeredOn": "date",
    "nextDueDate": "date|= ngày tiêm + khoảng cách của mũi trong phác đồ (BR-KB-04)",
    "superseded": "bool|Đã có mũi mới hơn cùng loại vaccine (BR-TB-03)", "recordedBy": "int64",
    "orderLineId": "int64",
})
m.schema("MedicalRecord", {
    "visitId": "int64", "examination": "string?", "diagnosis": "string?", "treatmentPlan": "string?",
    "internalNote": "string?|Chỉ nhân viên", "followUpDate": "date?",
    "locked": "bool|Visit COMPLETED: chỉ thêm bản bổ sung (BR-KB-01)", "lastEditedBy": "int64?",
    "prescriptions": "array:ref:PrescriptionItem", "vaccinations": "array:ref:VaccinationRecord",
    "addenda": "array:ref:Addendum",
})
m.schema("UpdateMedicalRecordRequest", {
    "examination": "string?|Gồm tiền sử tiêm do chủ khai (04 nguyên tắc 9)", "diagnosis": "string?",
    "treatmentPlan": "string?", "internalNote": "string?",
    "followUpDate": "date?|Sau ngày khám, xa nhất 180 ngày [CFG] (BR-KB-06)",
}, required=[])
m.schema("RecordWeightRequest", {"weightKg": "decimal|> 0 (BR-KH-04)"})
m.schema("WeightRecordRef", {"weightRecordId": "int64", "weightKg": "decimal", "measuredAt": "datetime"})
m.schema("AddendumRequest", {"content": "string", "isInternal": "bool?|Bổ sung cho ghi chú nội bộ, khách không thấy"},
         required=["content"])
m.schema("AddPrescriptionRequest", {
    "productId": "int64|Thuốc kê đơn (BR-KB-03, BR-SP-01)", "quantity": "int|> 0",
    "dosageInstructions": "string:500",
    "shortageResolution": "enum:REDUCE_TO_AVAILABLE,EXTERNAL_PURCHASE?|Chỉ gửi khi lần trước bị từ chối vì thiếu tồn (A5)",
})
m.schema("VaccineProductOption", {"productId": "int64", "name": "string", "availableQuantity": "int"})
m.schema("VaccinationOptions", {
    "vaccineTypeId": "int64",
    "protocol": "array:ref:ProtocolDoseOption|Các mũi đang dùng trong phác đồ của loài, theo mũi tăng dần",
    "suggestedProtocolId": "int64?|Gợi ý theo lịch sử tiêm cùng loại tại hệ thống, chỉ tham khảo (BR-KB-04, A18)",
    "lastDose": "ref:VaccinationRecord?|Mũi gần nhất cùng loại tại hệ thống; null nếu chưa tiêm (A20)",
    "products": "array:ref:VaccineProductOption|Chỉ sản phẩm thuộc loại còn tồn khả dụng tại chi nhánh",
    "underMinAge": "bool|Thú chưa đủ tuổi tối thiểu của mũi gợi ý — cảnh báo, không chặn",
}, required=["vaccineTypeId", "protocol", "products", "underMinAge"])
m.schema("ProtocolDoseOption", {
    "protocolId": "int64", "doseNumber": "int", "intervalDays": "int", "minAgeWeeks": "int",
    "requiredForBoarding": "bool",
})
m.schema("RecordVaccinationRequest", {
    "vaccineTypeId": "int64", "protocolId": "int64|Mũi VET chọn, có thể khác gợi ý",
    "productId": "int64|Vaccine thuộc loại đã chọn, còn tồn khả dụng",
})
m.schema("RecordVaccinationResult", {
    "vaccination": "ref:VaccinationRecord",
    "warnings": "array:string|Ví dụ UNDER_MIN_AGE",
})
m.schema("HealthVisitEntry", {
    "visitId": "int64", "visitDate": "date", "branchName": "string", "serviceGroup": "enum:MEDICAL,GROOMING",
    "examination": "string?", "diagnosis": "string?", "treatmentPlan": "string?",
    "internalNote": "string?|Chỉ trả cho nhân viên", "followUpDate": "date?",
    "prescriptions": "array:ref:PrescriptionItem", "addenda": "array:ref:Addendum|Khách không thấy bản isInternal",
})
m.schema("UpcomingVaccination", {"vaccineTypeId": "int64", "vaccineTypeName": "string", "nextDueDate": "date"})
m.schema("HealthRecord", {
    "petId": "int64", "visits": "array:ref:HealthVisitEntry", "vaccinations": "array:ref:VaccinationRecord",
    "upcomingVaccinations": "array:ref:UpcomingVaccination|Mũi chưa bị thay thế",
    "upcomingFollowUpDate": "date?",
})

VET_ASSIGNED = "Người được gán lượt"
m.op("post", "/visits", "checkInVisit", "Tiếp nhận (check-in lịch hẹn / walk-in / cấp cứu)", "Queue", "UC44, UC47",
     "BR-TN-01…04, BR-CN-05, BR-LH-01, BR-KH-05, BR-LT-18", "A06", "Lễ tân; chi nhánh của lễ tân",
     "— → WAITING (Visit#1) · Lịch hẹn#3 · Order#1 (OPEN + dòng dịch vụ tự sinh) · có dịch vụ Khám → Care Task#6",
     body="CreateVisitRequest", resp="Visit", status=201, errors=(400, 401, 403, 404, 409),
     err_desc={400: "`BR-TN-01` walk-in thiếu dịch vụ / thú không khớp lịch hẹn / thú đã mất · `BR-TN-02` lịch hẹn của chi nhánh khác hoặc ngoài cửa sổ check-in · `BR-CN-01` chi nhánh chưa ACTIVE · `BR-CN-05` ngoài giờ mà chi nhánh không có cờ hoặc chưa đánh dấu cấp cứu · `BR-LH-01` walk-in: dịch vụ đã ngừng, đang tắt tại chi nhánh hoặc không thuộc MEDICAL / GROOMING · `BR-LT-18` dịch vụ nội trú (kể cả lịch hẹn mang dịch vụ này) · body sai (`VALIDATION_FAILED`, `MALFORMED_REQUEST`); BR-TK-17",
               409: "Lịch hẹn không còn BOOKED (đã check-in / NO_SHOW: tiếp nhận như walk-in, BR-TN-03)"},
     notes="Trễ quá `visit.late_priority_minutes` (15 phút) [CFG] xếp như walk-in. A9, A10, A11, A12. Thứ tự lỗi: 404 → 400 → 409 (docs/adr/0059). Có dịch vụ Khám: hủy nhắc tái khám đang chờ của thú và Care Task tái khám tương ứng (BR-TB-06, docs/adr/0084). Lịch có dịch vụ đã ngừng vẫn tiếp nhận (A12, docs/adr/0088); ngoại lệ: dịch vụ nội trú không tiếp nhận được, kể cả từ lịch hẹn (BR-LT-18, docs/adr/0149). Khách mang nhiều thú thì tạo nhiều Visit.")
m.op("get", "/visits", "listQueue", "Hàng đợi của chi nhánh", "Queue", "UC45", "BR-TN-04, 09", "A05, A06, A07, A08",
     "Nhân viên chi nhánh", resp="array:Visit",
     query=["date=date|Ngày check-in (giờ Việt Nam). Không gửi: lượt chưa kết thúc của mọi ngày; với status COMPLETED / CANCELLED là hôm nay (A1)",
            "status=enum:WAITING,IN_PROGRESS,COMPLETED,CANCELLED",
            "serviceGroup=enum:MEDICAL,GROOMING", "assigneeId=int64",
            "needsReassign=bool", "page=int32", "size=int32"], errors=(400, 401, 403),
     err_desc={400: "Tham số sai kiểu (`MALFORMED_REQUEST`); BR-TK-17"},
     notes="A1, A13, A31.")
m.op("get", "/me/queue", "listMyQueue", "Hàng đợi của tôi", "Queue", "UC46", "BR-TN-05", "A07, A08",
     "VET, CARETAKER", resp="array:Visit", errors=(400, 401, 403), err_desc={400: "BR-TK-17"},
     notes="Visit WAITING / IN_PROGRESS gán cho tôi.")
m.op("get", "/visits/{visitId}", "getVisit", "Chi tiết lượt", "Queue", "UC45, UC46", "—", "A04–A08",
     "Nhân viên chi nhánh; SUPER_MANAGER toàn chuỗi", resp="Visit", path_params=["VisitId"],
     errors=(400, 401, 403, 404),
     err_desc={400: "Tham số sai kiểu (`MALFORMED_REQUEST`); BR-TK-17",
               403: "Sai vai trò · nhân viên xem lượt của chi nhánh khác"},
     notes="A13, A14.")
m.op("post", "/visits/{visitId}/assign", "assignVisit", "Gán / gán lại nhân viên (lượt chưa gọi)", "Queue", "UC45",
     "BR-TN-05, 06, 08", "A06", "Lễ tân chi nhánh", "WAITING → WAITING (Visit#2)", body="AssignRequest",
     resp="AssignResult", path_params=["VisitId"], errors=(400, 401, 403, 404, 409),
     err_desc={400: "`BR-TN-05` nhân viên không ACTIVE, khác chi nhánh hoặc sai chức vụ · body sai (`VALIDATION_FAILED`, "
                    "`MALFORMED_REQUEST`); BR-TK-17",
               403: "Sai vai trò · lượt của chi nhánh khác", 409: "Lượt đã được gọi"},
     notes="Dòng dịch vụ tự sinh và các dòng người được gán cũ đã thêm chuyển quyền cho người được gán (docs/adr/0061). "
           "Gán đúng người đang được gán: 200, không ghi gì.")
m.op("post", "/visits/{visitId}/move", "moveVisitInQueue", "Sắp lại thứ tự hàng đợi", "Queue", "UC45", "BR-TN-04",
     "A06", "Lễ tân chi nhánh", body="MoveVisitRequest", resp="array:Visit", path_params=["VisitId"],
     errors=(400, 401, 403, 404, 409),
     err_desc={400: "`BR-TN-04` lượt đích là chính lượt này, thuộc chi nhánh khác, hoặc sắp vượt ranh giới ca cấp cứu · "
                    "body sai (`VALIDATION_FAILED`, `MALFORMED_REQUEST`); BR-TK-17",
               403: "Sai vai trò · lượt của chi nhánh khác", 404: "Không có lượt hoặc lượt đích",
               409: "Lượt hoặc lượt đích không còn WAITING"},
     notes="A3. Trả hàng đợi sau khi sắp.")
m.op("post", "/visits/{visitId}/mark-emergency", "markVisitEmergency", "Xác định ca cấp cứu", "Queue", "UC47",
     "BR-TN-04", "A06, A07", "Nhân viên chi nhánh", resp="Visit", path_params=["VisitId"],
     errors=(400, 401, 403, 404, 409),
     err_desc={400: "Tham số sai kiểu (`MALFORMED_REQUEST`); BR-TK-17", 403: "Sai vai trò · lượt của chi nhánh khác",
               409: "Lượt đã được gọi hoặc đã là cấp cứu"},
     notes="Lượt lên đầu hàng đợi (A2).")
m.op("post", "/visits/{visitId}/call", "callVisit", "Gọi lượt", "Queue", "UC46", "BR-TN-05, 09", "A07, A08",
     "Người được gán lượt", "WAITING → IN_PROGRESS (Visit#3)", resp="Visit", path_params=["VisitId"],
     errors=(400, 401, 403, 404, 409),
     err_desc={400: "`BR-TN-05` người gọi không còn hoạt động tại chi nhánh hoặc sai chức vụ với nhóm dịch vụ (đổi "
                    "chức vụ sau khi được gán) · tham số sai kiểu (`MALFORMED_REQUEST`); BR-TK-17",
               403: "Sai vai trò · lượt của chi nhánh khác · lượt không gán cho người gọi, kể cả lượt chưa gán "
                    "(BR-TN-05, 09)",
               409: "Lượt không còn WAITING"},
     notes="Người gọi được kiểm lại dưới khóa tài khoản của chính mình (docs/adr/0062).")
m.op("post", "/visits/{visitId}/reassign", "reassignCalledVisit", "Gán lại lượt đã gọi", "Queue", "UC45",
     "BR-TN-05, 08, BR-QT-15", "A05 (A04 khi chi nhánh không còn BRANCH_MANAGER ACTIVE)",
     "BRANCH_MANAGER chi nhánh; SUPER_MANAGER theo điều kiện", "IN_PROGRESS → IN_PROGRESS (Visit#4)",
     body="ReassignRequest", resp="Visit", path_params=["VisitId"], errors=(400, 401, 403, 404, 409),
     err_desc={400: "`BR-TN-08` người phụ trách hiện tại vẫn đủ điều kiện (A15) · `BR-TN-05` người mới không ACTIVE, "
                    "khác chi nhánh hoặc sai chức vụ · thiếu lý do / body sai (`VALIDATION_FAILED`, "
                    "`MALFORMED_REQUEST`); BR-TK-17",
               403: "Sai vai trò · BRANCH_MANAGER của chi nhánh khác · SUPER_MANAGER khi chi nhánh còn BRANCH_MANAGER "
                    "hoạt động",
               409: "Lượt không IN_PROGRESS · lượt vừa được gán lại bởi thao tác khác (`CONCURRENCY_CONFLICT`)"},
     notes="A15. Thứ tự lỗi: 404 → 403 → 409 → 400 (docs/adr/0063). Gỡ cờ needsReassign. Bệnh án giữ nguyên kèm tên "
           "người ghi; quyền xóa dòng Order người cũ đã thêm chuyển cho người mới; ghi audit.")

m.op("post", "/visits/{visitId}/complete", "completeVisit", "Hoàn tất lượt", "Completion", "UC48, UC49, UC52",
     "BR-KB-01, 02, BR-SP-06, BR-LH-11, BR-LT-14", "A07, A08", VET_ASSIGNED,
     "IN_PROGRESS → COMPLETED (Visit#5) · Lịch hẹn#7 · Order#4 (→ PENDING) · bệnh án khóa", resp="Visit",
     path_params=["VisitId"], errors=(400, 401, 403, 404, 409),
     err_desc={400: "`BR-KB-02` có dịch vụ loại Khám mà chưa có chẩn đoán · chỉ có dịch vụ loại Tiêm mà chưa ghi mũi "
                    "nào · lượt Khám/Tiêm không còn dịch vụ Khám, Tiêm hoặc nội trú nào (A16) · `BR-TN-05` chức vụ "
                    "hiện tại không phụ trách được nhóm dịch vụ của lượt (đổi chức vụ sau khi được gán) · tham số sai "
                    "kiểu (`MALFORMED_REQUEST`); BR-TK-17",
               403: "Sai vai trò · lượt của chi nhánh khác · không phải người phụ trách hiện tại, kể cả lượt chưa gán",
               409: "Lượt không IN_PROGRESS · lượt còn ca nội trú `ADMITTED` (BR-LT-14, xuất viện trước)"},
     notes="A16. Lượt chỉ có dịch vụ `INPATIENT` (Visit điều trị) hoàn tất không cần chẩn đoán hay mũi tiêm (BR-LT-14). "
           "Thứ tự lỗi: 403 vai trò → 404 → 403 chi nhánh → 403 người phụ trách → 400 BR-TN-05 → 409 trạng thái → 409 "
           "còn ca nội trú → 400 BR-KB-02 (docs/adr/0069, docs/adr/0149). Gỡ cờ needsReassign. Lỗi BR-KB-02 hoàn tác "
           "cả lịch hẹn, Order và bệnh án.")
m.op("post", "/visits/{visitId}/cancel", "cancelVisit", "Hủy lượt khách bỏ về", "Completion", "UC45", "BR-TN-07",
     "A06", "Lễ tân chi nhánh", "WAITING → CANCELLED (Visit#6) · Lịch hẹn#8 · Order#6", body="CancelVisitRequest",
     resp="Visit", path_params=["VisitId"], errors=(400, 401, 403, 404, 409),
     err_desc={400: "Lý do quá 300 ký tự (`VALIDATION_FAILED`) · body / tham số sai (`MALFORMED_REQUEST`); BR-TK-17",
               403: "Sai vai trò · lượt của chi nhánh khác",
               409: "Lượt đã được gọi (BR-TN-07 — nhân viên hoàn tất theo BR-KB-02) hoặc đã kết thúc"},
     notes="Lịch hẹn → CANCELLED, không tính hủy muộn. Không gửi body: hủy không lý do (A4).")

m.op("get", "/visits/{visitId}/medical-record", "getMedicalRecord", "Xem bệnh án của lượt", "Medical record",
     "UC48, UC53", "BR-KB-01", "A07, A08", "VET, CARETAKER chi nhánh (CARETAKER chỉ xem)", resp="MedicalRecord",
     path_params=["VisitId"], errors=(400, 401, 403, 404),
     err_desc={400: "Tham số sai kiểu (`MALFORMED_REQUEST`); BR-TK-17",
               403: "Sai vai trò · lượt của chi nhánh khác",
               404: "Không có Visit hoặc Visit nhóm GROOMING (không có bệnh án)"},
     notes="Thứ tự lỗi: 403 vai trò → 404 → 403 chi nhánh → 404 GROOMING (docs/adr/0067). Lượt MEDICAL chưa ghi bệnh án "
           "trả khung rỗng; locked = Visit COMPLETED.")
m.op("put", "/visits/{visitId}/medical-record", "updateMedicalRecord", "Ghi bệnh án / hẹn tái khám",
     "Medical record", "UC48", "BR-KB-01, 06", "A07", "VET được gán lượt", body="UpdateMedicalRecordRequest",
     resp="MedicalRecord", path_params=["VisitId"], errors=(400, 401, 403, 404, 409),
     err_desc={400: "`BR-KB-06` ngày tái khám không sau ngày khám hoặc quá 180 ngày [CFG] · body sai "
                    "(`MALFORMED_REQUEST`); BR-TK-17",
               403: "Sai vai trò · lượt của chi nhánh khác · không phải VET phụ trách hiện tại",
               409: "Lượt không IN_PROGRESS — bệnh án đã khóa, dùng bản bổ sung"},
     notes="Thứ tự lỗi: 400 body → 403 vai trò → 404 → 403 chi nhánh → 404 GROOMING → 403 người phụ trách → 409 → "
           "400 BR-KB-06 (docs/adr/0067). PUT thay toàn bộ 5 trường; lần ghi đầu tạo bệnh án; ngày tái khám chỉ kiểm "
           "khi đổi; nội dung không đổi: 200, không ghi, không audit.")
m.op("post", "/visits/{visitId}/weight", "recordVisitWeight", "Ghi cân nặng khi khám", "Medical record", "UC48",
     "BR-KH-04", "A07", "VET được gán lượt", body="RecordWeightRequest", resp="WeightRecordRef", status=201,
     path_params=["VisitId"], errors=(400, 401, 403, 404, 409),
     err_desc={400: "`BR-KH-04` cân nặng ≤ 0 hoặc vượt 9999.99 kg · thiếu `weightKg` · body sai (`MALFORMED_REQUEST`); BR-TK-17",
               403: "Sai vai trò · lượt của chi nhánh khác · không phải VET phụ trách hiện tại",
               404: "Không có Visit hoặc Visit nhóm GROOMING (không có bệnh án)",
               409: "Lượt không IN_PROGRESS"},
     notes="source = VET (A8). Thứ tự lỗi như #13: 400 body → 403 vai trò → 404 → 403 chi nhánh → 404 GROOMING → "
           "403 người phụ trách → 409 → 400 BR-KH-04 (docs/adr/0068). Mỗi lần gọi là một bản ghi; không audit.")
m.op("post", "/visits/{visitId}/medical-record/addenda", "addMedicalRecordAddendum", "Thêm bản bổ sung bệnh án",
     "Medical record", "UC53", "BR-KB-01, BR-QT-15", "A07", "VET chi nhánh nơi khám (A7)", body="AddendumRequest",
     resp="Addendum", status=201, path_params=["VisitId"], errors=(400, 401, 403, 404, 409),
     err_desc={400: "Thiếu `content` · body sai (`MALFORMED_REQUEST`); BR-TK-17",
               403: "Sai vai trò · lượt của chi nhánh khác",
               404: "Không có Visit hoặc Visit nhóm GROOMING (không có bệnh án)",
               409: "Visit chưa COMPLETED — sửa trực tiếp bệnh án"},
     notes="Thứ tự lỗi: 400 body → 403 vai trò → 404 → 403 chi nhánh → 404 GROOMING → 409 (docs/adr/0070). Mọi VET của "
           "chi nhánh nơi khám ghi được, không cần là người phụ trách. Lượt chưa có bệnh án: tạo bệnh án rỗng đã khóa "
           "(A17). Không sửa / xóa nội dung cũ; ghi audit.")

m.op("post", "/visits/{visitId}/prescriptions", "addPrescriptionItem", "Kê đơn một dòng thuốc", "Prescriptions",
     "UC48, UC67", "BR-KB-03, BR-SP-01, BR-BH-02, BR-QT-15", "A07", "VET được gán lượt",
     "IN_PROGRESS giữ nguyên · dòng Order DRUG (đủ tồn / giảm số lượng) · bệnh án rỗng nếu chưa có",
     body="AddPrescriptionRequest", resp="PrescriptionItem", status=201, path_params=["VisitId"],
     errors=(400, 401, 403, 404, 409),
     err_desc={400: "`BR-KB-03` thuốc không tồn tại, không phải thuốc kê đơn hoặc đã ngừng kinh doanh · thiếu tồn khả "
                    "dụng (message ghi số tồn hiện có) — gửi lại kèm shortageResolution · `REDUCE_TO_AVAILABLE` khi "
                    "tồn bằng 0 (A27) · body sai (`VALIDATION_FAILED`, `MALFORMED_REQUEST`); BR-TK-17",
               403: "Sai vai trò · lượt của chi nhánh khác · không phải VET phụ trách hiện tại",
               404: "Không có Visit hoặc Visit nhóm GROOMING",
               409: "Lượt không IN_PROGRESS"},
     notes="A5, A26, A27, A28, A29. Thứ tự lỗi: 400 body → 403 vai trò → 404 → 403 chi nhánh → 404 GROOMING → 403 người "
           "phụ trách → 409 → 400 BR-KB-03 (thuốc) → 400 BR-KB-03 (tồn) (docs/adr/0077). Đủ tồn → 1 dòng Order DRUG "
           "giá snapshot; giảm số lượng → dòng DRUG bằng tồn; mua ngoài → không sinh dòng, giữ số lượng; không tách "
           "dòng. Kho trừ lúc thu tiền (BR-BH-04). Ghi audit.")
m.op("delete", "/visits/{visitId}/prescriptions/{itemId}", "removePrescriptionItem", "Xóa dòng đơn thuốc",
     "Prescriptions", "UC48", "BR-KB-03, BR-BH-02, BR-QT-15", "A07", "VET phụ trách hiện tại (A30)",
     "IN_PROGRESS giữ nguyên · xóa dòng Order DRUG đi kèm (trừ dòng mua ngoài) · bệnh án giữ nguyên",
     status=204, path_params=["VisitId", "PrescriptionItemId"], errors=(400, 401, 403, 404, 409),
     err_desc={400: "`MALFORMED_REQUEST` id sai kiểu; BR-TK-17",
               403: "Sai vai trò · lượt của chi nhánh khác · không phải VET phụ trách hiện tại (A30)",
               404: "Không có Visit, Visit nhóm GROOMING hoặc dòng đơn thuốc không thuộc lượt này",
               409: "Lượt không IN_PROGRESS — sau COMPLETED, sai sót ghi bằng bản bổ sung"},
     notes="A30. Thứ tự lỗi: 400 id → 403 vai trò → 404 lượt → 403 chi nhánh → 404 GROOMING → 403 người phụ trách → 409 → "
           "404 dòng đơn (docs/adr/0078). Xóa dòng đơn rồi xóa dòng Order DRUG tương ứng trong cùng transaction; dòng mua "
           "ngoài chỉ xóa dòng đơn. Kho không đổi (thuốc chỉ trừ lúc thu tiền). Ghi audit.")

m.op("get", "/visits/{visitId}/vaccination-options", "getVaccinationOptions", "Gợi ý mũi và sản phẩm vaccine",
     "Vaccinations", "UC49", "BR-KB-04, BR-SP-02, 07, BR-KO-01", "A07", "VET được gán lượt", resp="VaccinationOptions",
     path_params=["VisitId"], query=["vaccineTypeId!=int64|Loại vaccine đúng loài của thú"],
     errors=(400, 401, 403, 404),
     err_desc={400: "`BR-KB-04` loại vaccine không áp dụng cho loài của thú · `BR-SP-07` loại vaccine đã ngừng sử dụng · "
                    "thiếu / sai kiểu `vaccineTypeId` (`MALFORMED_REQUEST`); BR-TK-17",
               403: "Sai vai trò · lượt của chi nhánh khác · không phải VET phụ trách hiện tại",
               404: "Không có Visit, Visit nhóm GROOMING hoặc không có loại vaccine"},
     notes="A18, A19, A20. Thứ tự lỗi: 400 tham số → 403 vai trò → 404 → 403 chi nhánh → 404 GROOMING → 403 người "
           "phụ trách → 404 loại vaccine → 400 BR-KB-04 → 400 BR-SP-07 (docs/adr/0073). Chỉ đọc, không khóa.")
m.op("post", "/visits/{visitId}/vaccinations", "recordVaccination", "Ghi nhận mũi tiêm", "Vaccinations", "UC49, ST06",
     "BR-KB-04, BR-KO-05, BR-TB-03", "A07", "VET được gán lượt",
     "IN_PROGRESS giữ nguyên · dòng Order VACCINE · trừ kho FEFO · Care Task#5", body="RecordVaccinationRequest",
     resp="RecordVaccinationResult", status=201, path_params=["VisitId"], errors=(400, 401, 403, 404, 409),
     err_desc={400: "`BR-KB-04` loại vaccine không áp dụng cho loài của thú · mũi không thuộc phác đồ đang dùng của loại và loài · "
                    "sản phẩm không phải vaccine đang kinh doanh của loại đã chọn · sản phẩm không còn tồn khả dụng · "
                    "`BR-SP-07` loại vaccine đã ngừng sử dụng · `BR-KO-05` hết lô chưa hết hạn khi đang ghi (A22) · "
                    "body sai (`VALIDATION_FAILED`, `MALFORMED_REQUEST`); BR-TK-17",
               403: "Sai vai trò · lượt của chi nhánh khác · không phải VET phụ trách hiện tại",
               404: "Không có Visit, Visit nhóm GROOMING hoặc không có loại vaccine",
               409: "Lượt không IN_PROGRESS"},
     notes="A6, A21, A22, A23. Thứ tự lỗi: 400 body → 403 vai trò → 404 → 403 chi nhánh → 404 GROOMING → 403 người phụ "
           "trách → 409 → 404 loại vaccine → 400 BR-KB-04 → 400 BR-SP-07 → 400 BR-KB-04 (mũi, sản phẩm, tồn) (docs/adr/0074). "
           "Ngày tiêm = hôm nay (A6). Chưa đủ tuổi: cảnh báo trong warnings, không chặn. Không audit.")
m.op("delete", "/visits/{visitId}/vaccinations/{vaccinationId}", "deleteVaccination", "Xóa mũi tiêm ghi nhầm",
     "Vaccinations", "UC49", "BR-KB-04, BR-TB-03", "A07", "VET phụ trách hiện tại (A24)",
     "IN_PROGRESS giữ nguyên · hoàn kho đúng lô · xóa dòng Order VACCINE · mũi cũ mới nhất hết `superseded` (A25)",
     status=204, path_params=["VisitId", "VaccinationId"], errors=(400, 401, 403, 404, 409),
     err_desc={400: "`MALFORMED_REQUEST` id sai kiểu; BR-TK-17",
               403: "Sai vai trò · lượt của chi nhánh khác · không phải VET phụ trách hiện tại (A24)",
               404: "Không có Visit, Visit nhóm GROOMING hoặc mũi tiêm không thuộc lượt này",
               409: "Lượt không IN_PROGRESS — sau COMPLETED, sai sót ghi bằng bản bổ sung"},
     notes="A24, A25, Q4. Thứ tự lỗi: 400 id → 403 vai trò → 404 lượt → 403 chi nhánh → 404 GROOMING → 403 người phụ trách "
           "→ 409 → 404 mũi (docs/adr/0075). Hoàn kho đúng lô (kể cả lô đã hết hạn), xóa dòng Order vaccine trong cùng "
           "transaction. Không audit. Care Task đã hủy của mũi cũ không mở lại (Q4).")

m.op("get", "/pets/{petId}/health-record", "getPetHealthRecord", "Hồ sơ sức khỏe thú cưng", "Health record",
     "UC25, UC53", "BR-KH-07, BR-KB-01, 04, 06", "A02, A06, A07, A08", "Khách là chủ hiện tại; nhân viên",
     resp="HealthRecord", path_params=["PetId"], errors=(400, 401, 403, 404),
     err_desc={400: "`BR-TK-19` hồ sơ còn chờ quyết định liên kết", 403: "Không phải chủ hiện tại"},
     notes="Khách không nhận internalNote và bản bổ sung nội bộ. Chỉ mũi tiêm tại hệ thống.")
