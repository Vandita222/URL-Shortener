# URL Shortener

A URL shortener with a Spring Boot REST API (Java 21) and a React (Vite) front end.
Links are stored in memory in a thread-safe map, so data is lost when the server stops.

For a deeper walk-through and interview preparation, read [PROJECT_EXPLAINED.md](PROJECT_EXPLAINED.md).

## Features

- Create a short link from a long URL, with an optional custom alias.
- Visit the short link and get redirected (HTTP 302) to the original URL.
- Click counter per link.
- Server-side validation and clear HTTP status codes (201, 302, 400, 404, 409).
- Thread-safe storage using `ConcurrentHashMap` and `AtomicLong`.
- Runs on Apache Tomcat (the embedded Tomcat that ships with Spring Boot).

## Architecture

```
 Browser (React, :5173)                      Spring Boot + embedded Tomcat (:8080)
 ┌──────────────────┐   POST /api/urls    ┌──────────────────────────────────────────┐
 │ UrlForm          │ ──────────────────► │ UrlController      (REST, validation)    │
 │ UrlList          │ ◄────────────────── │ RedirectController (GET /{code} -> 302)  │
 │ api.js (fetch)   │   JSON              │          │                               │
 └──────────────────┘                     │          ▼                               │
        │  Vite proxy forwards /api       │ UrlService  (rules, code generation)     │
        └────────────────────────────────►│          │                               │
                                          │          ▼                               │
 Anyone's browser ── GET /{code} ───────► │ UrlStore    (ConcurrentHashMap)          │
                  ◄── 302 Location ────── │ GlobalExceptionHandler (errors -> JSON)  │
                                          └──────────────────────────────────────────┘
```

### Flow: create a short URL

1. The user submits the form. React calls `POST /api/urls` with `{ "url": "...", "customAlias": "..." }`.
2. `UrlController` validates the body (`@Valid`): url not blank, at most 2048 characters, alias matches `[A-Za-z0-9_-]{3,30}`.
3. `UrlService` checks the URL has an `http` or `https` scheme and a host.
4. A code is chosen. With a custom alias, the alias is used. Otherwise a counter value is converted to Base62 (for example `4c93`).
5. `UrlStore.saveIfAbsent` stores it atomically. If a custom alias is already taken, the API answers `409 Conflict`.
6. The API answers `201 Created` with the short URL.

### Flow: open a short URL

1. A browser requests `GET /4c93`.
2. `RedirectController` asks `UrlService` for the target and increments the click counter.
3. The server answers `302 Found` with `Location: <original URL>`, and the browser follows it.
4. An unknown code gives `404 Not Found`.

## API

| Method | Path | Success | Errors |
|---|---|---|---|
| POST | `/api/urls` | `201` + link JSON | `400` invalid input, `409` alias taken |
| GET | `/api/urls` | `200` + list (newest first) | |
| GET | `/api/urls/{code}` | `200` + link JSON | `404` |
| GET | `/{code}` | `302` redirect | `404` |

Example:

```bash
curl -X POST http://localhost:8080/api/urls \
  -H "Content-Type: application/json" \
  -d '{"url":"https://example.com/some/long/path","customAlias":"demo"}'
```

```json
{
  "shortCode": "demo",
  "shortUrl": "http://localhost:8080/demo",
  "originalUrl": "https://example.com/some/long/path",
  "createdAt": "2026-01-01T10:00:00Z",
  "clickCount": 0
}
```

Error bodies look like this:

```json
{ "status": 409, "error": "Conflict", "message": "Alias 'demo' is already taken", "timestamp": "..." }
```

## Project layout

```
URL-Shortener/
├── backend/                  Spring Boot app (Maven)
│   └── src/main/java/com/vandita/urlshortener/
│       ├── controller/       UrlController, RedirectController
│       ├── service/          UrlService
│       ├── repository/       UrlStore (in-memory)
│       ├── model/            UrlMapping
│       ├── dto/              CreateUrlRequest, UrlResponse, ErrorResponse
│       ├── exception/        custom exceptions + GlobalExceptionHandler
│       ├── config/           WebConfig (CORS)
│       └── util/             Base62
└── frontend/                 React + Vite
    └── src/                  App.jsx, api.js, components/
```

## Run locally

Requirements: JDK 21 and Node.js 18 or newer. Maven is not needed because the project includes the Maven wrapper.

### 1. Start the backend (port 8080)

```bash
cd backend
./mvnw spring-boot:run          # Windows: mvnw.cmd spring-boot:run
```

On Windows, if you see "JAVA_HOME is not defined correctly", set it first:

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot"   # use your JDK path
```

### 2. Start the frontend (port 5173)

```bash
cd frontend
npm install
npm run dev
```

Open http://localhost:5173.

### Run the tests

```bash
cd backend
./mvnw test
```

### Build a single jar

```bash
cd backend
./mvnw package
java -jar target/url-shortener-1.0.0.jar
```

## Configuration

`backend/src/main/resources/application.properties`

| Property | Default | Meaning |
|---|---|---|
| `server.port` | `8080` | HTTP port |
| `app.base-url` | `http://localhost:8080` | Prefix used when building short links |
| `app.cors.allowed-origins` | `http://localhost:5173` | Browser origins allowed to call `/api/**` |

## Limitations

- Storage is in memory. Restarting the server removes all links.
- One server instance only. Counters and the map are not shared between instances.
- No user accounts, link expiry, or rate limiting.
