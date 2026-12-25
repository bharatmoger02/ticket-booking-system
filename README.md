# Ticketbook

![Tests](https://github.com/bharatmoger02/ticket-booking-system/actions/workflows/tests.yml/badge.svg)
A cinema ticket booking app. Customers pick seats, pay and get a QR ticket. Staff check tickets at the entrance. Admins manage cities, venues, movies and shows.

The main goal is correctness when many people book at once: a seat can never be sold twice.

## Features

- Browse movies and show times by city
- Seat map, with seats held for 10 minutes while you pay
- QR ticket after payment, and cancellation up to 2 hours before the show
- Ticket check-in for staff, where each ticket works only once
- Admin API for the catalog and show schedule

Payments are simulated. No real payment company is connected, so refunds are requested but never confirmed.

## Built with

- **Backend:** Java 21, Spring Boot 4, PostgreSQL, Flyway
- **Frontend:** React, Vite

## How it stays correct

- **No double booking:** all chosen seats are claimed in one conditional SQL update. If any seat is already taken, the whole hold is undone.
- **Expired holds:** a background job frees the seats, and is safe to run on several servers.
- **Repeated payment messages:** the same payment notification can arrive many times, but only counts once.
- **Overlapping shows:** a database constraint stops two shows from sharing a screen at the same time.

The full reasoning is in [docs/design.md](docs/design.md).

## Run it locally

You need Java 21, Node.js 22.12 or newer, and PostgreSQL 18.

**1. Create the database**

```sql
CREATE DATABASE "ticket-booking";
```

**2. Create `backend/.env`**

```properties
DB_PASSWORD=your-postgres-password
JWT_SECRET=any-random-text-of-at-least-32-characters
ADMIN_EMAIL=admin@example.com
ADMIN_PASSWORD=choose-a-password
```

**3. Create `backend/src/main/resources/application-local.properties`**

```properties
spring.config.import=optional:file:.env[.properties]

spring.datasource.url=jdbc:postgresql://localhost:5432/ticket-booking
spring.datasource.username=postgres
spring.datasource.password=${DB_PASSWORD}

app.jwt.secret=${JWT_SECRET}
app.admin.email=${ADMIN_EMAIL}
app.admin.password=${ADMIN_PASSWORD}
app.payment.webhook-secret=another-random-text-of-at-least-32-characters
```

Git ignores both files, so your passwords stay on your computer.

**4. Start the backend**

```powershell
cd backend
.\mvnw spring-boot:run "-Dspring-boot.run.profiles=local"
```

The tables and the admin account are created on the first start.

**5. Start the frontend** in a second terminal

```powershell
cd frontend
npm install
npm run dev
```

Open http://localhost:5173. The API docs are at http://localhost:8080/swagger-ui.html.

A new database is empty. Log in as the admin in the API docs, then add a city, venue, screen, seat layout, movie and show, in that order.

## Tests

```powershell
cd backend
.\mvnw test
```

The tests use a real PostgreSQL, started in Docker by default. To use a local one instead, create an empty database that is only for tests, then create `backend/src/test/resources/application-test-local.properties`:

```properties
app.test.docker=false
spring.datasource.url=jdbc:postgresql://localhost:5432/ticketbook_test
spring.datasource.username=ticketbook_test
spring.datasource.password=ticketbook_test
```
