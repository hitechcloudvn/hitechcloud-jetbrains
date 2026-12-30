<p align="center"><img src="images/banner-vi.png" alt="HiTechCloud cho IDE JetBrains"></p>

# Showcase: HiTechCloud cho IDE JetBrains

[English](SHOWCASE.md) · **Tiếng Việt** · [Về README](../../README.vi.md)

Xem dịch vụ, tên miền, DNS, hoá đơn, ticket mà không cần rời IDE.

Tải về: [PowerPoint](hitechcloud-jetbrains-vi.pptx) · [PDF](hitechcloud-jetbrains-vi.pdf)

## Bớt tab trình duyệt

| Trước đây | Với dự án này |
| --- | --- |
| Mở trang quản trị để xem ngày hết hạn | Một tab trong IDE liệt kê dịch vụ và tên miền |
| Thử API bằng một công cụ riêng | Gọi API mở phản hồi JSON ngay trong trình soạn thảo |
| Tự viết mcp.json cho Junie | Một mục menu thêm máy chủ và giữ các máy chủ khác |

## Plugin làm được gì

<img src="images/features-vi.png" alt="Cửa sổ công cụ; Sửa DNS; Gọi API; MCP cho công cụ AI; Kho mật khẩu; Hai ngôn ngữ">

## Từ tệp ZIP đến tài khoản

<img src="images/flow-vi.png" alt="Tải về → Cài đặt → Đăng nhập → Xem">

## Mã nguồn được chia thế nào

| Thành phần | Nhiệm vụ |
| --- | --- |
| api/ | Client User API có thử lại, gia hạn phiên và 2FA |
| mcp/ | Tạo cấu hình MCP cho AI Assistant và Junie |
| ui/, actions/ | Cửa sổ công cụ, hộp thoại và mục menu |
| settings/, service/ | Chọn môi trường, thông tin đăng nhập và dịch vụ dùng chung |

## Cài trong bốn bước

1. Tải tệp ZIP, không giải nén
2. Cài từ Settings, Plugins, biểu tượng bánh răng
3. Tạo token chỉ có quyền cần dùng
4. Mở cửa sổ HiTechCloud và đăng nhập

```bash
# install: Settings > Plugins > Install Plugin from Disk
#   hitechcloud-jetbrains-<version>.zip

# build from source, JDK 21
./gradlew check
./gradlew buildPlugin
./gradlew verifyPlugin
./gradlew runIde
```

## Điều cần biết

- **Chưa có trên Marketplace.** Hiện GitHub Releases là nơi phát hành chính thức
- **Từ bản 2024.3.** Bước kiểm tương thích chạy với 2024.3, 2025.3 và 2026.3
- **Tên miền chỉ xem.** Nameserver xem và sao chép được, không sửa được

## Xem trước bài giới thiệu

[<img src="images/deck-vi.png" alt="Xem trước bài giới thiệu">](hitechcloud-jetbrains-vi.pdf)
