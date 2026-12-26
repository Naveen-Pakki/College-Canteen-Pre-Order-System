# Pragati University Canteen Order App — Production Deployment & Operations Guide

## 1. Environment Separation
- **Development (`dev` / Vite local)**:
  - Frontend: `FrontEnd/.env` (`VITE_API_BASE_URL=http://localhost:8080/api`), `vite.config.js` binds to `127.0.0.1:5173`.
  - Backend: `--spring.profiles.active=dev` (`application-dev.properties`), MySQL local schema auto-update (`ddl-auto=update`), DevTools active.
- **Production (`prod` / Static SPA + Spring Boot JAR)**:
  - Frontend: build with `VITE_API_BASE_URL=https://api.canteen.pragati.edu.in/api` (`FrontEnd/.env.production.example`).
  - Backend: launch packaged JAR with `--spring.profiles.active=prod` (`application-prod.properties`). All secrets (`DB_PASSWORD`, `JWT_SECRET`, `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`, `CORS_ALLOWED_ORIGINS`) have **no defaults** and must be injected via environment variables (fail-fast if omitted). `ddl-auto=validate` prevents unexpected runtime DDL changes, DevTools are disabled, and Actuator details require authorization.

---

## 2. Hosting Requirements

### Frontend (`FrontEnd/dist/`)
- Node.js 22+ / 26+ at build time only (`npm ci && npm run build`).
- Serve static output (`dist/`) over Nginx, Apache, Cloudflare Pages, or S3+CloudFront.
- **SPA Fallback Routing Required**: All unknown paths must serve `index.html` (`try_files $uri $uri/ /index.html;` in Nginx) so deep links (`/home`, `/menu`, `/orders`, `/admin/dashboard`) reload cleanly.
- Cache hashed `/assets/*` files long-term (`Cache-Control: public, max-age=31536000, immutable`), while serving `index.html` with `no-cache`.

### Backend (`Backend/target/pragati-canteen-*.jar`)
- Java 21+ JDK/JRE runtime (tested on Java 21/25).
- Allocate adequate heap (`-Xms512m -Xmx1024m`) and run behind Nginx/ALB reverse proxy terminating TLS.
- Persist `./uploads/foods` (`canteen.upload.dir`) on durable block/shared volume (or swap `FoodImageService` to S3/Cloudinary before scaling horizontally).

---

## 3. Production MySQL Configuration
- Engine: **MySQL 8.0** (`utf8mb4` charset, `Asia/Kolkata` timezone).
- Create a dedicated least-privilege application account rather than using `root`:
  ```sql
  CREATE DATABASE IF NOT EXISTS pragati_canteen CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
  CREATE USER 'pragati_canteen_app'@'%' IDENTIFIED BY '<STRONG_RANDOM_PASSWORD>';
  GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX ON pragati_canteen.* TO 'pragati_canteen_app'@'%';
  FLUSH PRIVILEGES;
  ```
  *(Once initial schema is validated/migrated, restrict DDL privileges in production since `spring.jpa.hibernate.ddl-auto=validate`.)*
- HikariCP pool configured in `application-prod.properties` (`maximum-pool-size=20`, `minimum-idle=5`, `initialization-fail-timeout=30000`).

---

## 4. HTTPS & Security Configuration
- Enforce **HTTPS (TLS 1.2 / 1.3)** for both frontend origin and backend API origin (`Strict-Transport-Security: max-age=31536000; includeSubDomains`).
- Set `CORS_ALLOWED_ORIGINS` strictly to production HTTPS frontend domains (e.g. `https://canteen.pragati.edu.in`).
- Generate a cryptographically random `JWT_SECRET` (at least 64 hex/ASCII chars / >= 256 bits).
- **Important Token Storage Note**: Frontend currently stores JWT in `localStorage` (when *Remember Me* is checked) or `sessionStorage` because backend `JwtAuthenticationFilter` reads `Authorization: Bearer <token>`. Keep XSS hygiene strict, maintain Content-Security-Policy (CSP) headers on the reverse proxy, and consider upgrading to `HttpOnly; Secure; SameSite=Strict` cookies if desired in a future hardening pass.

---

## 5. Required Environment Variables

See [Backend/.env.example](Backend/.env.example) and [FrontEnd/.env.production.example](FrontEnd/.env.production.example):

| Service | Variable | Requirement |
| :--- | :--- | :--- |
| Backend | `SPRING_PROFILES_ACTIVE=prod` | Activates production safety profile |
| Backend | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | SSL-enabled MySQL 8.0 credentials |
| Backend | `JWT_SECRET`, `JWT_EXPIRATION_MS` | >= 32-char HMAC-SHA256 signing secret |
| Backend | `CORS_ALLOWED_ORIGINS` | Exact HTTPS frontend origin(s) |
| Backend | `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET` | Razorpay keys (keep Test Mode until approved) |
| Frontend | `VITE_API_BASE_URL` | Baked at build time (`https://api.../api`) |

---

## 6. Razorpay Production Activation Gate
**DO NOT enable Live Payments without explicit administrative sign-off and Razorpay Test Mode verification:**
1. Verify end-to-end checkout first using **Razorpay Test Mode** keys (`rzp_test_...`).
2. Configure Razorpay Dashboard Webhook URL: `https://<backend-domain>/api/payments/webhook` subscribed to `payment.captured`, `payment.failed`, and `order.paid` using `RAZORPAY_WEBHOOK_SECRET`.
3. Only when ready for live cutover, swap `RAZORPAY_KEY_ID` (`rzp_live_...`), `RAZORPAY_KEY_SECRET`, and `RAZORPAY_WEBHOOK_SECRET` in backend secret storage (Frontend receives only public `keyId` dynamically via `/api/payments/create-order`).

---

## 7. Backups, Logging & Monitoring
- **Daily MySQL Backups**: Schedule automated `mysqldump --single-transaction --routines --triggers pragati_canteen` daily with encrypted off-host retention (30+ days) and periodic restore drills.
- **Health Checks**: Poll `GET /api/health` (returns `{"status":"UP","application":"Pragati University Canteen Order App"}`) or authenticated `/actuator/health` every 30s.
- **Logging**: Production log levels (`WARN` root, `INFO` `com.pragati.canteen`) suppress Hibernate SQL logging (`show-sql=false`) and never log secrets or signatures. Forward stdout/stderr logs to systemd journal / CloudWatch / ELK with log rotation.

---

## 8. Deployment & Rollback Steps
1. **Deploy Database Schema**: Run schema migration / pre-deployment verification before launching `prod` JAR (`ddl-auto=validate` checks table & column compatibility on startup).
2. **Deploy Backend**: Build clean JAR (`mvn clean package`), stop previous instance gracefully (`SIGTERM` so in-flight transactions complete), export `prod` env vars, start new JAR, verify `/api/health` is `UP`.
3. **Deploy Frontend**: Build `npm ci && npm run build` with production `VITE_API_BASE_URL`, upload `dist/` atomically to static web root/CDN.
4. **Rollback**:
   - **Backend/Frontend**: Re-point web root / symlink to previous `dist/` snapshot and restart previous versioned `.jar`.
   - **Database**: If schema changes occurred, restore pre-deploy `mysqldump` snapshot before reverting application binaries.
