# Travel Management Microservices Platform

Nền tảng quản lý & đặt tour du lịch theo kiến trúc **Microservices** (Java 21 + Spring Boot 3.3.4 + Next.js 16 + PostgreSQL/pgvector + Redis + Apache Kafka KRaft + MinIO), đã được chuẩn hóa ở mức Production-ready.

## Kiến Trúc Hệ Thống

| Thành phần | Cổng | Vai trò chính |
|---|---|---|
| **travel-frontend** | `3000` | Giao diện Next.js 16 (App Router, `standalone` Alpine non-root, proxy xác thực JWT `jose`) |
| **api-gateway** | `8080` | Spring Cloud Gateway: xác thực RS256 JWKS, ký header nội bộ HMAC-SHA256, Redis `RequestRateLimiter`, Resilience4j `CircuitBreaker`, `connect-timeout: 2s` / `response-timeout: 15s` |
| **auth-service** | `8081` | Đăng ký/đăng nhập, tự ký RS256 JWT + JWKS, Refresh Token rotation (Redis), OTP quên mật khẩu (Redis), upload Avatar thật qua **MinIO** (kiểm tra MIME + magic bytes $\le 5\text{MB}$) |
| **tour-service** | `8082` | Danh mục Tour, Điểm đến (`tourCount` thật), Lịch khởi hành, phân công Hướng dẫn viên (`ROLE_GUIDE`), giữ/nhả chỗ idempotent (`seat_reservations`), Outbox Kafka |
| **booking-service** | `8083` | Đặt tour Saga (Outbox `FOR UPDATE SKIP LOCKED`, Retry/Backoff/DLT), tự động hủy đơn quá hạn giữ chỗ, điểm danh hành khách (`POST /api/v1/bookings/check-in`) |
| **payment-service** | `8084` | Cổng thanh toán **VNPay** (đối soát số tiền từ `booking-service`, HMAC-SHA512, IPN idempotent, Return URL read-only, hoàn tiền qua Outbox) |
| **ai-service** | `8085` | Tư vấn & gợi ý lịch trình RAG với **Gemini + pgvector HNSW**, đồng bộ Kafka tự động, Semantic Cache theo bộ lọc, SQL Fallback khi thiếu API key |
| **Hạ tầng Docker** | `5433/6379/29092/9000` | PostgreSQL 16 + `pgvector`, Redis 7, Kafka KRaft + Kafka UI (`8088`), MinIO (`9000` API / `9001` Console) |

## Yêu Cầu Môi Trường
- **Docker Desktop** (khuyên dùng) hoặc Java 21 + Maven 3.9.9 + Node.js 20.
- File `.env` ở thư mục gốc (xem `.env.example`, **không commit `.env` lên Git**).

## Chạy Toàn Bộ Hệ Thống Bằng Docker Compose (Khuyên Dùng)

```bash
# 1. Tạo file .env từ mẫu và điền GEMINI_API_KEY / VNPAY_* (nếu có)
cp .env.example .env

# 2. Build và khởi chạy toàn bộ 11 container (hạ tầng + 6 microservices + Next.js standalone)
docker compose up --build -d

# 3. Kiểm tra trạng thái HEALTHCHECK
docker compose ps
```

Truy cập:
- **Frontend:** `http://localhost:3000`
- **API Gateway:** `http://localhost:8080/actuator/health`
- **MinIO Console:** `http://localhost:9001` (`minioadmin` / `minioadmin`)
- **Kafka UI:** `http://localhost:8088`

## Tài Khoản Demo Mặc Định (Seed Data — Mật khẩu: `12345678`)
- **Admin:** `admin@example.com`
- **Hướng dẫn viên:** `guide@example.com`
- **Khách du lịch:** `tourist@example.com`, `tourist2@example.com`

## Kiểm Thử Tự Động

```bash
# 1. Build + toàn bộ Unit Tests & Security @WebMvcTest (15 modules)
mvn clean test --fail-at-end

# 2. Integration Tests với Testcontainers (PostgreSQL + Kafka thật)
mvn verify -Pintegration -pl booking-service

# 3. Kiểm tra biên dịch TypeScript & Production Build Frontend
cd travel-frontend && npm run build
```
