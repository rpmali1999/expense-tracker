# Expense Tracker

Java (Spring Boot 3) REST API + React (Vite) frontend.

Features: register/login (JWT), expense CRUD with filters, categories, CSV import, a dashboard with charts (category donut, daily and yearly bars, month-over-month change), and per-category monthly budgets with warning (80%+) and exceeded alerts.

## Requirements
- JDK 17 or newer, Maven 3.9+
- Node 18+ and npm

## Run it

Backend (http://localhost:8080):

    cd backend
    mvn spring-boot:run

Frontend (http://localhost:5173):

    cd frontend
    npm install
    npm run dev

Open http://localhost:5173, register an account, and start adding expenses. New accounts get default categories (Food, Transport, Housing, Utilities, Entertainment, Health, Shopping, Other).

Data is stored in `backend/data/expenses.mv.db` (H2 file database), created on first run.

## Importing expenses from CSV

Open the **Import** tab, download the template if you want an example, then upload your file.

- Required columns: `date` and `amount`. Optional: `category`, `description`. Column order doesn't matter, and common header names such as `Txn Date`, `Narration`, `Debit` and `Type` are recognised.
- Dates: `2026-12-31`, `2026/12/31`, or day-first `31/12/2026`, `31-12-2026`, `31.12.2026`. A date like `05/12/2026` is read as 5 December.
- Amounts: currency symbols and commas are fine (`₹1,234.50`). Amounts must be positive; negative debit values from bank files need their sign removed first.
- Unknown categories are created automatically; a blank category becomes "Other".
- Rows that already exist (same date, amount, category and description) are skipped, so importing the same file twice is safe. Rows with problems are listed with their row number and the rest are still imported.
- Limits: 5 MB and 10,000 rows per file. Comma, semicolon and tab separated files all work.

## Trying it with your family on your home Wi-Fi

Each family member registers their own account (their data is private to them).

1. Start the backend as usual (`mvn spring-boot:run`).
2. In `frontend`, run `npm run dev:lan` instead of `npm run dev`. The app is then reachable from other devices on the same network at `http://<your-computer-ip>:5173` (the dev server forwards API calls to the backend, so only port 5173 needs to be reachable).
3. Set `JWT_SECRET` first, and keep this to your home network. This is a test setup: don't expose it to the internet as it is (no HTTPS, dev server).
4. Your computer needs to stay on, and its firewall must allow port 5173.

## Configuration (backend/src/main/resources/application.properties)
- `JWT_SECRET` environment variable: set a random string of 32+ characters before using this for real. The built-in default is for local development only.
- Database: swap the `spring.datasource.*` settings and add the matching JDBC driver to move to PostgreSQL or MySQL.
- Currency display: change `CURRENCY` at the top of `frontend/src/api.js` (default INR).

## API overview
All endpoints except `/api/auth/*` need `Authorization: Bearer <token>`.

| Method | Path | Purpose |
|---|---|---|
| POST | /api/auth/register, /api/auth/login | Get a token |
| GET/POST | /api/categories | List / create |
| PUT/DELETE | /api/categories/{id} | Rename / delete (blocked if it has expenses) |
| GET | /api/expenses?categoryId=&from=&to= | List with optional filters (dates as yyyy-MM-dd) |
| POST | /api/expenses | Create `{amount, description, date, categoryId}` |
| PUT/DELETE | /api/expenses/{id} | Update / delete |
| POST | /api/import/expenses | Upload a CSV (multipart field `file`); returns imported / skipped / failed counts |
| GET/POST | /api/budgets | List / set a budget `{categoryId, monthlyLimit}` (updates if one exists) |
| GET | /api/budgets/status?month=yyyy-MM | Spent vs limit with OK / WARNING / EXCEEDED |
| DELETE | /api/budgets/{id} | Remove a budget |
| GET | /api/summary/monthly?month=yyyy-MM | Total, previous month total, count, per-category and per-day totals, budget statuses |
| GET | /api/summary/yearly?year=2026 | Totals for each month of the year |

Quick test with curl:

    TOKEN=$(curl -s -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' \
      -d '{"username":"me","password":"password123"}' | sed 's/.*"token":"\([^"]*\)".*/\1/')
    curl -s localhost:8080/api/categories -H "Authorization: Bearer $TOKEN"

## Project layout

    backend/   Spring Boot app (model, repository, service, controller, security)
    frontend/  React app (Dashboard, Expenses, Budgets, Categories, Login)
