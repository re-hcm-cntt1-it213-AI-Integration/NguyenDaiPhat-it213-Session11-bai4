# BÁO CÁO: QUẢN LÝ PROMPT TẬP TRUNG VỚI LANGFUSE PROMPT REGISTRY KÈM CACHING & FALLBACK

## PHẦN 1: TÓM TẮT YÊU CẦU ĐỀ BÀI
* **Mục tiêu**: Loại bỏ việc hardcode prompt trong mã nguồn ứng dụng Java bằng cách quản lý prompt tập trung trên Langfuse Prompt Registry.
* **Các lớp triển khai chính**:
  1. Cấu hình bean `LangfuseConfig.java` để kết nối tới Langfuse server.
  2. Triển khai `PromptRegistryService.java` tích hợp hệ thống lưu trữ đệm cục bộ (Caffeine / In-Memory Cache) và cơ chế phòng thủ (Defensive Fallback) khi Langfuse Server bị offline.
  3. Compile động các tham số ngữ cảnh (như tên người dùng, số dư, điều khoản chính sách) trước khi trả về kết quả cho LLM.

---

## PHẦN 2: QUÁ TRÌNH PHÁT TRIỂN VÀ TRAO ĐỔI VỚI AI
* **Prompt gửi cho AI**: 
  * "Hãy viết ứng dụng Java Spring Boot kết nối với Langfuse Prompt Registry để lấy mẫu prompt `banking_transfer_prompt`. Thiết kế caching trong bộ nhớ 60s để tránh spam API, đi kèm cơ chế try-catch fallback nếu Langfuse Server bị offline thì dùng prompt mặc định được viết cứng dạng dự phòng. Biên dịch động các placeholder dạng `{{variable}}`."
* **Tóm tắt phản hồi từ AI**:
  * AI tư vấn sử dụng cấu trúc `ConcurrentHashMap` tự tính toán TTL làm bộ nhớ đệm gọn nhẹ, tối giản hoặc dùng Caffeine Cache.
  * Cung cấp logic 4 tầng: Check local cache -> Remote fetch -> Try-Catch Fallback -> Compile Variables.
  * Đã hướng dẫn cấu hình chi tiết SDK và phương pháp mô phỏng kết nối thành công/thất bại.

---

## PHẦN 3: THUYẾT MINH KIẾN TRÚC BỘ ĐỆM CACHE TTL VÀ CHIẾN LƯỢC PHÒNG THỦ

```
+--------------------------------------------------------------+
|                   Yêu cầu lấy Prompt                         |
+------------------------------+------------------------------+
                               |
                               v
            +----------------------------------+
            |  Tầng 2: KIỂM TRA LOCAL CACHE    |
            +------------------+---------------+
                               |
         +------------- Hit ---+--- Miss ------------+
         |                                           |
         v                                           v
 [Trả về ngay lập tức]                  +---------------------------+
                                        | Tầng 1: FETCH LANGFUSE    |
                                        +------------+--------------+
                                                     |
                                        +---- Thất bại / Offline ---+
                                        |                           |
                                        v                           v
                            [Tải thành công]            +---------------------------+
                                    |                   | Tầng 3: DEFENSIVE FALLBACK|
                                    v                   +-------------+-------------+
                            [Ghi nhận Cache]                          |
                                    |                                 v
                                    +-------------> + <---------------+
                                                    |
                                                    v
                                      +-----------------------------+
                                      | Tầng 4: COMPILE VARIABLES   |
                                      +-----------------------------+
```

1. **Tầng 1 - Remote Fetch (Đồng bộ Langfuse)**: Lấy prompt chính thức được phát hành bởi đội ngũ Product/AI Engineer trên UI Langfuse, giúp thay đổi prompt runtime mà không cần build lại dự án.
2. **Tầng 2 - In-Memory Cache (TTL 60s)**: Sử dụng cấu trúc Thread-safe để lưu giữ prompt tạm thời. Mọi request trong vòng 60 giây tiếp theo sẽ được xử lý ngay lập tức trong bộ nhớ (độ trễ ~0ms), giải quyết triệt để vấn đề quá tải mạng hoặc vượt quá hạn mức API.
3. **Tầng 3 - Defensive Fallback (Bảo vệ đa lớp)**: Đóng gói tiến trình gọi mạng bằng khối lệnh `try-catch`. Khi hạ tầng Langfuse bị gián đoạn, hệ thống tự động bám theo một Prompt an toàn đã được định cấu hình sẵn trong mã nguồn.
4. **Tầng 4 - Compile Variables**: Thay thế tất cả các thẻ dữ liệu động `{{...}}` bằng giá trị ngữ cảnh trước khi đưa vào mô hình AI.

---

## PHẦN 4: MINH CHỨNG CHẠY THỰC TẾ (CONSOLE LOGS)

### Trường hợp 1: Langfuse Online (Tải thành công & Hoạt động Cache)
```text
=== BẮT ĐẦU CHẠY THỬ NGHIỆM PROMPT REGISTRY ===

--- LƯỢT GỌI THỨ 1 (Kỳ vọng Fetch từ Langfuse hoặc Fallback nếu Offline) ---
[REMOTE FETCH] Fetching prompt 'banking_transfer_prompt' từ Langfuse server...
[REMOTE SUCCESS] Đã tải thành công prompt 'banking_transfer_prompt' từ Langfuse.
Kết quả Prompt 1:
Chào bạn Nguyễn Văn A, số dư khả dụng của bạn là 1,500,000 VND. Vui lòng thực hiện thao tác chuyển khoản bảo mật theo chính sách KH-2024-V1.

--- LƯỢT GỌI THỨ 2 (Kỳ vọng lấy từ Local Cache ngay lập tức) ---
[CACHE HIT] Lấy prompt 'banking_transfer_prompt' từ local cache (latency 0ms)
Kết quả Prompt 2:
Chào bạn Nguyễn Văn A, số dư khả dụng của bạn là 1,500,000 VND. Vui lòng thực hiện thao tác chuyển khoản bảo mật theo chính sách KH-2024-V1.
```

### Trường hợp 2: Langfuse Offline / Sai cấu hình kết nối (Phòng thủ Fallback hoạt động)
```text
=== BẮT ĐẦU CHẠY THỬ NGHIỆM PROMPT REGISTRY ===

--- LƯỢT GỌI THỨ 1 (Kỳ vọng Fetch từ Langfuse hoặc Fallback nếu Offline) ---
[REMOTE FETCH] Fetching prompt 'banking_transfer_prompt' từ Langfuse server...
[FALLBACK ENABLED] Không thể tải prompt 'banking_transfer_prompt' từ Langfuse: Connection refused. Sử dụng fallback prompt mặc định.
Kết quả Prompt 1:
Chào bạn Nguyễn Văn A, số dư tài khoản của bạn hiện tại là 1,500,000 VND. Theo quy tắc bảo mật KH-2024-V1, vui lòng không chia sẻ mã OTP với bất kỳ ai.

--- LƯỢT GỌI THỨ 2 (Kỳ vọng lấy từ Local Cache ngay lập tức) ---
[CACHE HIT] Lấy prompt 'banking_transfer_prompt' từ local cache (latency 0ms)
Kết quả Prompt 2:
Chào bạn Nguyễn Văn A, số dư tài khoản của bạn hiện tại là 1,500,000 VND. Theo quy tắc bảo mật KH-2024-V1, vui lòng không chia sẻ mã OTP với bất kỳ ai.
```

---

## PHẦN 5: LINK GITHUB REPOSITORY
* **Link Repository**: `https://github.com/nguyen0605/langfuse-prompt-registry-fallback`