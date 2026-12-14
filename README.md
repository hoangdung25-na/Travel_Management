# Travel Management Platform

**Travel Management Platform** là nền tảng quản lý và đặt tour du lịch đa dịch vụ được xây dựng theo kiến trúc **Microservices (Maven Multi-Module Monorepo)** kết hợp **Event-Driven Architecture (Apache Kafka + Transactional Outbox)** và trợ lý **AI Tư vấn Lịch trình Du lịch (Spring AI, Google Gemini & PostgreSQL `pgvector`)**.

Hệ thống cung cấp giải pháp toàn diện từ xác thực bảo mật Zero-Trust (RS256 JWKS + HMAC nội bộ), tìm kiếm & đặt tour tự động giữ chỗ, thanh toán & hoàn tiền VNPay, cổng Hướng dẫn viên điểm danh đoàn, cho tới tư vấn du lịch RAG thông minh.

---

## 🛠️ Công Nghệ Sử Dụng

### 1. Frontend
* **Framework:** [Next.js 16](https://nextjs.org/) (App Router, React 19, Turbopack, `standalone` Docker build)
* **Ngôn ngữ:** TypeScript
* **Styling:** TailwindCSS v4, Lucide React Icons
* **Xử lý Form & Validation:** React Hook Form, Zod
* **Bảo mật & HTTP:** `jose` (xác thực RS256 JWKS tại `src/proxy.ts`), Axios (auto-refresh token), JS-Cookie, Date-fns

### 2. Backend
* **Ngôn ngữ & Runtime:** Java 21 (Virtual Threads enabled)
* **Framework:** Spring Boot 3.3.4, Spring Cloud 2023.0.3
* **Quản lý Dự án:** Maven Multi-Module Monorepo (15 modules)
* **Mapper & Tooling:** MapStruct 1.5.5, Lombok, Flyway Migrations
* **API Gateway:** Spring Cloud Gateway (Port `8080`) với xác thực RS256 JWKS, ký header nội bộ HMAC-SHA256, Redis `RequestRateLimiter` phân tầng (chống spoof `X-Forwarded-For`), Resilience4j `CircuitBreaker` & `TimeLimiter` riêng theo từng service
* **Event Broker:** Apache Kafka 7.6.1 (KRaft Mode) & Kafka UI (Port `8088`) với Parallel Batch Outbox (`FOR UPDATE SKIP LOCKED`), Retry/Backoff & Dead Letter Topic (DLT)
* **Authentication & Security:** Spring Security, RS256 JWT + JWKS (chia sẻ khóa bền vững qua Redis/ENV), Refresh Token Rotation có grace window 5s & thu hồi toàn bộ phiên theo user

### 3. Cơ Sở Dữ Liệu & Lưu Trữ
* **Relational & Vector Database:** PostgreSQL 16 + extension `pgvector` (HNSW) & `pg_trgm` GIN indexes theo mô hình **Database-per-Service**:
  * `db_travel_auth`: Quản lý tài khoản, phân quyền, hồ sơ & sổ tay hành khách
  * `db_travel_tour`: Quản lý tour, điểm đến, lịch khởi hành & giữ chỗ idempotent (`seat_reservations`)
  * `db_travel_booking`: Quản lý đơn đặt tour, hành khách, điểm danh & Saga Outbox
  * `db_travel_payment`: Quản lý giao dịch thanh toán & hoàn tiền VNPay
  * `db_travel_ai`: Lưu trữ vector embedding tour, chính sách công ty & lịch sử tư vấn AI
* **Caching & State Store:** Redis 7 (AOF persistence + `maxmemory`) phục vụ Cache-Aside (`tour-service`), Semantic Cache versioned O(1) (`ai-service`), Refresh Token, OTP, Rate Limiter và Kafka Idempotency
* **Object Storage:** MinIO (Port `9000` API / `9001` Console) lưu trữ Avatar & tài sản ảnh (kiểm tra MIME + magic bytes $\le 5\text{MB}$)

### 4. Công Nghệ Bổ Sung
* **Docker & Docker Compose:** Đóng gói container toàn bộ hạ tầng (PostgreSQL `pgvector`, Redis, Kafka, Kafka UI, MinIO, MailHog) và 7 ứng dụng (6 microservices + Next.js frontend) với `mem_limit` và `-XX:MaxRAMPercentage=75.0`.
* **AI Integration:** Spring AI tích hợp Google Gemini API + `pgvector` HNSW Hybrid RAG + SQL Fallback khi thiếu API key.

---

## 🏗️ Kiến Trúc Dịch Vụ

| Thành phần | Cổng | Vai trò chính |
| :--- | :---: | :--- |
| **travel-frontend** | `3000` | Next.js 16 App Router, `proxy.ts` xác thực JWT RS256 + refresh deduplication |
| **api-gateway** | `8080` | Cổng vào duy nhất: RS256 JWKS, HMAC-SHA256 nội bộ, Rate Limiter phân tầng, Circuit Breaker |
| **auth-service** | `8081` | Đăng ký/đăng nhập, Google Sign-In, RS256 JWT + JWKS, Refresh Rotation, OTP bất đồng bộ, MinIO Avatar |
| **tour-service** | `8082` | Danh mục Tour & Điểm đến (Redis Cache-Aside), Lịch khởi hành, phân công HDV, giữ/nhả chỗ idempotent |
| **booking-service** | `8083` | Đặt tour Saga, Parallel Outbox, tự động hủy đơn quá hạn theo batch, điểm danh hành khách |
| **payment-service** | `8084` | Thanh toán VNPay (đối soát số tiền từ `booking-service`, HMAC-SHA512, IPN idempotent, hoàn tiền 2 pha `REFUND_PENDING` → `REFUNDED`) |
| **ai-service** | `8085` | Tư vấn & gợi ý lịch trình RAG (Gemini + `pgvector`), đồng bộ Kafka, Semantic Cache O(1), distributed startup lock |

---

## 🚀 Tính Năng Chính

### 👤 Khách Du Lịch (Tourist)
* **Xác thực & Tài khoản:** Đăng ký, đăng nhập (Email/Password hoặc Google), quên mật khẩu OTP, cập nhật hồ sơ, tải ảnh đại diện MinIO và quản lý sổ tay hành khách.
* **Khám phá Tour:** Tìm kiếm, lọc đa tiêu chí, xem chi tiết lịch trình từng ngày, khách sạn, điểm đón/trả trên bản đồ và số chỗ còn trống theo lịch khởi hành.
* **Đặt Tour & Quản lý Đơn:** Đặt giữ chỗ với cơ chế đếm ngược tự động, xem lịch sử đơn đặt tour (`/account/bookings`), xem chi tiết vé & yêu cầu hủy tour.
* **Thanh Toán:** Thanh toán trực tuyến qua VNPay với xác thực chữ ký HMAC-SHA512 và cập nhật trạng thái bất đồng bộ qua IPN/Kafka.
* **Trợ Lý AI Tư Vấn:** Chat và nhận gợi ý tour/lịch trình cá nhân hóa từ AI Assistant (`/ai-assistant`).

### 🧭 Hướng Dẫn Viên (Guide)
* **Cổng Lịch Dẫn Đoàn (`/guide`):** Xem các lịch khởi hành được phân công, tra cứu danh sách hành khách (manifest) và thực hiện điểm danh hành khách trực tiếp.

### 👑 Quản Trị Viên (Admin)
* **Cổng Quản Trị (`/admin`):** Quản lý danh mục Tour (4 tab cấu hình: thông tin, điểm đến/bản đồ, lịch trình, lịch khởi hành & phân công HDV), quản lý Điểm đến, theo dõi toàn bộ Đơn đặt tour và quản lý/khóa tài khoản Người dùng (tự động thu hồi toàn bộ phiên đăng nhập khi khóa).

---

## 🔑 Tài Khoản Thử Nghiệm

Hệ thống tự động khởi tạo dữ liệu mẫu khi `auth-service` khởi chạy lần đầu:

| Vai trò | Tài khoản (Email) | Mật khẩu | Quyền |
| :--- | :--- | :--- | :--- |
| **Quản trị viên** | `admin@example.com` | `12345678` | `ROLE_ADMIN` |
| **Hướng dẫn viên** | `guide@example.com` | `12345678` | `ROLE_GUIDE` |
| **Khách du lịch** | `tourist@example.com` | `12345678` | `ROLE_TOURIST` |

---

## 🏃 Hướng Dẫn Chạy Chương Trình

### 📋 Yêu Cầu Hệ Thống
* **Docker Desktop** (đang chạy)
* Nếu chạy code local: **Java SDK 21+**, **Maven 3.9+**, **Node.js 20+** & **npm**

### Bước 1: Cấu hình biến môi trường
Tạo file `.env` tại thư mục gốc từ `.env.example` (**không commit `.env` lên Git**):

```bash
cp .env.example .env
```

Bổ sung các biến cần thiết (nếu dùng AI / VNPay / MinIO):
```env
POSTGRES_USER=postgres
POSTGRES_PASSWORD=postgrespassword
POSTGRES_DB=db_travel
POSTGRES_PORT=5432
REDIS_PORT=6379
KAFKA_PORT_INTERNAL=9092
KAFKA_PORT_EXTERNAL=29092
KAFKA_UI_PORT=8088
MINIO_ACCESS_KEY=minioadmin
MINIO_SECRET_KEY=minioadmin
GEMINI_API_KEY=<khóa_gemini_api>
VNPAY_TMN_CODE=<mã_terminal_sandbox>
VNPAY_HASH_SECRET=<khóa_hmac_sha512>
```

> 5 database riêng biệt (`db_travel_auth`, `db_travel_tour`, `db_travel_booking`, `db_travel_payment`, `db_travel_ai`) và extension `pgvector` được tự động khởi tạo qua `./scripts/init-databases.sh`, còn bảng & index được quản lý tự động bằng **Flyway**.

### Bước 2: Khởi động hệ thống

#### Cách 1: Chạy trọn gói bằng Docker Compose (Khuyên dùng)
```bash
docker compose up --build -d
docker compose ps
```

#### Cách 2: Chạy nhanh trên Windows bằng Script (Hạ tầng Docker + Service Local)
```powershell
# Biên dịch lại JAR (khi có thay đổi code Java)
mvn clean package -DskipTests

# Khởi chạy toàn bộ hệ thống
.\start-all.ps1
```
*(Hoặc chạy `start-all.bat`)*

#### Cách 3: Chạy Frontend riêng khi phát triển UI
```bash
cd travel-frontend
npm install
npm run dev
```

### Bước 3: Chạy bộ kiểm thử tự động
```bash
# Chạy toàn bộ Unit Test & Security Test của 6 microservices
mvn clean test

# Kiểm tra TypeScript & Production Build của Frontend
cd travel-frontend && npm run build
```

---

## 🌐 Địa Chỉ Truy Cập Dịch Vụ

| Dịch vụ | URL / Địa chỉ |
| :--- | :--- |
| **Website Frontend (Next.js)** | `http://localhost:3000` |
| **API Gateway** | `http://localhost:8080` |
| **API Gateway Health** | `http://localhost:8080/actuator/health` |
| **Kafka UI Dashboard** | `http://localhost:8088` |
| **MinIO Console** | `http://localhost:9001` |
| **Auth / Tour / Booking / Payment / AI** | `http://localhost:8081` → `8085` |

---

## 📂 Cấu Trúc Thư Mục Dự Án

```text
Travel_Management/
├── api-gateway/          # Spring Cloud Gateway: RS256 JWKS, HMAC, RateLimiter, CircuitBreaker (Port 8080)
├── auth-service/         # Quản lý Người dùng, RS256 JWT/JWKS, Refresh Rotation, OTP, MinIO Avatar (Port 8081)
├── tour-service/         # Quản lý Tour, Điểm đến, Lịch khởi hành, Redis Cache, Giữ chỗ (Port 8082)
├── booking-service/      # Đặt tour Saga, Parallel Outbox, Auto-Expiry, Điểm danh HDV (Port 8083)
├── payment-service/      # Thanh toán & Hoàn tiền 2 pha VNPay, IPN/Return (Port 8084)
├── ai-service/           # Trợ lý AI RAG (Spring AI + Gemini + pgvector + Semantic Cache) (Port 8085)
├── common-lib/           # Thư viện dùng chung (core, spring, security, keycloak, kafka, storage, logging)
├── travel-frontend/      # Ứng dụng Web Next.js 16 (App Router, React 19, TailwindCSS v4, proxy.ts)
├── scripts/              # Script khởi tạo 5 PostgreSQL databases (`init-databases.sh`)
├── design/               # Tài liệu phân tích & thiết kế hệ thống / CSDL
├── docker-compose.yml    # Hạ tầng & ứng dụng Docker Compose (Postgres pgvector, Redis AOF, Kafka, MinIO)
├── pom.xml               # Root Maven Parent POM quản lý dependency tập trung
├── start-all.ps1         # Script PowerShell khởi chạy tự động toàn bộ hệ thống trên Windows
├── start-all.bat         # Windows Batch wrapper gọi start-all.ps1
├── how_to_run_app.txt    # Hướng dẫn nhanh các lệnh chạy & kiểm thử
├── .env.example          # Mẫu cấu hình biến môi trường
└── README.md             # Tài liệu tổng quan dự án
```
