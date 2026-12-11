# KrishiVaani AI — Local Docker Setup Guide (Examiners & Reviewers)

## Prerequisites
- Docker Engine & Docker Compose v2 (`docker compose version`)
- Groq API key (`GROQ_API_KEY`) and Google Gemini API key (`GEMINI_API_KEY`)

## 1. Configure Environment Variables
Copy the root environment template and populate your secrets:

```bash
cp .env.example .env
```

Edit `.env`:
```env
POSTGRES_DB=krishivaani
DB_USERNAME=postgres
DB_PASSWORD=your_secure_password
JWT_SECRET=<base64-encoded-256-bit-secret>
GROQ_API_KEY=<your-groq-api-key>
GEMINI_API_KEY=<your-gemini-api-key>
```

> Generate a Base64 256-bit `JWT_SECRET` in PowerShell or bash:
> `openssl rand -base64 32`

## 2. Build & Start All Services
```bash
docker compose up --build -d
```

This starts 3 containers defined in `docker-compose.yml`:
1. `krishivaani-postgres` (`pgvector/pgvector:pg16`) on port `5432` with healthcheck.
2. `krishivaani-backend` (Spring Boot 4.1.1 / Java 21) on port `8080`.
3. `krishivaani-frontend` (Nginx serving built React + Vite SPA) on port `5173`.

## 3. Verify Running System
1. **Health Check:** `curl http://localhost:8080/api/v1/health` -> expects `{"success":true,"data":{"status":"UP",...}}`.
2. **Open UI:** Visit `http://localhost:5173`, register a user, and ask an agricultural question (English, Hindi, or Kannada).
3. **Inspect Logs:**
   ```bash
   docker compose logs -f backend
   ```
4. **Stop & Clean Up:**
   ```bash
   docker compose down
   # Use `docker compose down -v` to also reset database volumes
   ```
