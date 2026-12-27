# URL Shortener: Project Explained (Interview Guide)

Use this file to learn the project well enough to explain every decision. Each section ends with the questions an interviewer is likely to ask.

## 1. Resume line, in plain words

> Developed a URL shortener backend using Java and Spring Boot with RESTful endpoints for URL creation and redirection.
> Implemented server-side validation, HTTP status handling, and thread-safe in-memory storage, deployed on Apache Tomcat.

| Resume phrase | Where it lives in the code |
|---|---|
| RESTful endpoints for creation and redirection | `UrlController` (`POST /api/urls`), `RedirectController` (`GET /{code}`) |
| Server-side validation | `CreateUrlRequest` annotations, `UrlService.validateAndNormalize` |
| HTTP status handling | `GlobalExceptionHandler`, `ResponseEntity` in the controllers |
| Thread-safe in-memory storage | `UrlStore` (`ConcurrentHashMap`), `UrlMapping` (`AtomicLong`), `UrlService` (`AtomicLong` counter) |
| Apache Tomcat | Spring Boot embeds Tomcat. `spring-boot-starter-web` brings it in. |

**30-second pitch.** "It is a service that turns a long URL into a short code. A POST creates the link and returns 201. A GET on the short code returns a 302 redirect to the original URL and counts the click. I validate input on the server, return proper status codes (400, 404, 409), and keep data in a ConcurrentHashMap so concurrent requests are safe. I wrote a React front end to use it and unit and MockMvc tests, including a multi-threaded test."

## 2. The big picture

```
React (Vite :5173) ──/api──► Spring Boot (embedded Tomcat :8080)
                               Controller → Service → Store (ConcurrentHashMap)
Any browser ── GET /{code} ──► RedirectController → 302 + Location header
```

Layers and their single responsibility:

| Layer | Class | Responsibility |
|---|---|---|
| Controller | `UrlController`, `RedirectController` | Translate HTTP to Java calls and back. No business rules. |
| Service | `UrlService` | Business rules: URL checks, code generation, click counting. |
| Repository | `UrlStore` | Storage only. Hides the `ConcurrentHashMap`. |
| Model | `UrlMapping` | The data: code, original URL, created time, click count. |
| DTO | `CreateUrlRequest`, `UrlResponse`, `ErrorResponse` | Shapes of JSON in and out. Keeps the model private. |
| Exception | custom exceptions, `GlobalExceptionHandler` | Convert errors to JSON with the right status. |

Why layers: each part can be tested alone (I test `UrlService` without Spring), and swapping the in-memory store for a database touches only `UrlStore`.

**Likely questions**
- *Why a service layer when the app is small?* The rules (validation, code generation) must not depend on HTTP. It also keeps controllers thin and lets me unit test without a web server.
- *Why DTOs instead of returning `UrlMapping`?* The API shape should not change when the internal class changes. `UrlMapping` also holds an `AtomicLong`, which is not a JSON-friendly type. `UrlResponse` adds `shortUrl` and a plain `long` count.

## 3. Request flows step by step

### 3.1 Create: `POST /api/urls`

1. Tomcat receives the request and Spring's `DispatcherServlet` routes it to `UrlController.create`.
2. Jackson converts the JSON body into a `CreateUrlRequest` record. Invalid JSON raises `HttpMessageNotReadableException`, which I map to 400.
3. `@Valid` runs Bean Validation. Failure raises `MethodArgumentNotValidException`, mapped to 400 with the field messages.
4. `UrlService.create` checks the URL with `java.net.URI`: scheme must be `http` or `https`, and there must be a host. This blocks values like `javascript:alert(1)`, `ftp://...`, and `file:///etc/passwd`.
5. If an alias is given, the service tries `store.saveIfAbsent`. A `false` return means the alias exists, so it throws `AliasAlreadyExistsException` (409).
6. Otherwise it takes the next counter value, encodes it in Base62, and tries `saveIfAbsent`. If a custom alias already took that code, the loop takes the next number.
7. The controller returns `201 Created` with a `Location` header and a `UrlResponse` body.

### 3.2 Redirect: `GET /{code}`

1. The mapping `/{code:[A-Za-z0-9_-]{1,30}}` matches only plausible codes, so it does not swallow `/api/...` or `/favicon.ico`.
2. `UrlService.resolveAndCount` finds the mapping (or throws `UrlNotFoundException`, 404) and increments the `AtomicLong`.
3. The controller returns `302 Found` with `Location: <original URL>`.

### 3.3 Why 302 and not 301

301 means "moved permanently", and browsers cache it. After the first visit the browser would skip my server, so clicks would not be counted and I could not change or delete the link. 302 is not cached. The trade-off is slightly more load on the server, and some SEO value is not passed on. A pure SEO-focused shortener might choose 301.

### 3.4 Status codes used

| Code | When |
|---|---|
| 201 Created | New short link created |
| 200 OK | Reading a link or the list |
| 302 Found | Redirect |
| 400 Bad Request | Blank or malformed URL, bad alias, bad JSON |
| 404 Not Found | Unknown short code |
| 409 Conflict | Custom alias already taken |

**Likely questions**
- *What is the difference between 400 and 422?* 400 is a general malformed request. 422 says the syntax is fine but the content is semantically wrong. I use 400 for both to stay simple. Both are defensible.
- *Why 409 for a duplicate alias?* The request is valid but conflicts with the current state of the resource.
- *How does `@RestControllerAdvice` work?* It is a global interceptor for exceptions thrown from controllers. Each `@ExceptionHandler` method maps an exception type to a response, so controllers stay free of try/catch.

## 4. Short code generation

I use a counter that starts at 1,000,000 and increments atomically. Each value is converted to Base62 (`0-9a-zA-Z`).

- 1,000,001 becomes `4c93`. Starting at one million gives codes of at least 4 characters.
- 62^4 is about 14.7 million codes with 4 characters. 62^6 is about 56.8 billion with 6 characters.
- Base62 is URL-safe, with no `+`, `/`, or `=` as in Base64.

How `Base62.encode` works: it repeatedly takes `value % 62` as the next character (least significant first), divides by 62, and reverses the result. The same idea as converting to binary, with 62 symbols.

Alternatives and trade-offs:

| Approach | Pros | Cons |
|---|---|---|
| Counter + Base62 (mine) | Unique with no collision check, short, fast | Codes are guessable and sequential |
| Random string | Not guessable | Needs a collision check and retry |
| Hash of the URL (MD5/SHA, take 7 chars) | Same URL gives the same code | Collisions are possible, so you need a check anyway |
| Distributed ID (Snowflake, DB sequence) | Works across many servers | More infrastructure |

**Likely questions**
- *Are the codes secure?* No. Anyone can guess the next code. Short links are not secrets. If they had to be private, I would use random codes or add authentication.
- *What if you run two servers?* The in-memory counter and map would be separate per server. Codes would collide and links would be missing on one server. The fix is a shared store (Redis or a database) and a shared ID source (a DB sequence, or each server taking a range of IDs).
- *How do you handle a custom alias that equals a future generated code?* `saveIfAbsent` is atomic. If generation hits a taken code, it retries with the next number. A test covers this.

## 5. Thread safety (the most likely deep-dive)

Tomcat handles each request on a thread from a pool (200 by default). Many requests run at the same time, so shared state must be safe.

Shared state in this app:

| State | Tool | Why it is safe |
|---|---|---|
| The link map | `ConcurrentHashMap` | Internally safe for concurrent reads and writes. Reads do not lock. Writes lock only the affected bucket. |
| ID counter | `AtomicLong.incrementAndGet()` | One atomic hardware operation (compare-and-swap). No two threads get the same value. |
| Click count | `AtomicLong` inside `UrlMapping` | Same reason. A plain `long` with `count++` can lose updates. |
| `UrlMapping` fields | `final` | Immutable after construction, so safe to share between threads. |

Why `count++` on a plain `long` is unsafe: it is three steps (read, add, write). Two threads can both read 5 and both write 6, losing one click.

Why `putIfAbsent` matters: this is the wrong way to claim an alias:

```java
if (!map.containsKey(alias)) {   // thread A and B both pass this check
    map.put(alias, mapping);     // the second one silently overwrites the first
}
```

`putIfAbsent` does the check and the write as one atomic step, so exactly one thread wins.

`UrlServiceTest.concurrentCreatesProduceUniqueCodesAndExactClickCounts` proves this: 16 threads create 500 links each and the test asserts all 8,000 codes are unique. Then 16 threads hit one code 500 times each and the test asserts the count is exactly 8,000.

Related terms to know:
- **Race condition**: the result depends on the timing of threads.
- **Atomic operation**: it completes fully or not at all, with no visible middle state.
- **`synchronized` vs concurrent collections**: `synchronized` locks the whole block. A `ConcurrentHashMap` locks far less, so it scales better. `Collections.synchronizedMap` locks the whole map on every call.
- **`volatile`**: guarantees visibility of a write across threads but not atomicity of compound actions like `count++`.
- **Singleton beans**: Spring creates one `UrlService` and one `UrlStore`. All request threads share them, which is why they must be thread-safe and must not hold per-request state in fields.

**Likely questions**
- *Is `ConcurrentHashMap` enough on its own?* Single operations are atomic. A sequence of operations (check, then put) is not, which is why I use `putIfAbsent`.
- *Does `ConcurrentHashMap` allow null?* No. Neither keys nor values. That avoids ambiguity: `get` returning null always means "absent".
- *`findAllNewestFirst` while others write?* The map's iterators are weakly consistent. They do not throw `ConcurrentModificationException`, and may or may not show the newest writes. That is fine for a listing.
- *Why not `synchronized` everywhere?* It would work but serialize all requests. Atomics and concurrent collections allow parallelism.

## 6. Validation

Two layers on purpose.

1. **Bean Validation on the DTO** (`jakarta.validation`): `@NotBlank`, `@Size(max = 2048)`, `@Pattern` for the alias. Declarative and applied before the controller body runs.
2. **Business validation in the service**: parse with `java.net.URI`, require scheme `http`/`https`, require a host. Rules that need code live here.

Why on the server when the front end also checks: any client can call the API directly (curl, scripts), so the browser cannot be trusted.

Why only `http` and `https`: allowing `javascript:` or `data:` links would make the redirect a vector for attacks. Allowing `file:` could expose local resources.

Known gaps to mention honestly: there is no check that the target host exists or is safe, no protection against redirect loops back to the shortener, and no rate limiting. Production systems often check URLs against a safe-browsing list and block private IP ranges to avoid abuse.

**Likely questions**
- *What is the difference between `@NotNull`, `@NotEmpty`, `@NotBlank`?* `@NotNull` rejects null. `@NotEmpty` also rejects empty strings or collections. `@NotBlank` also rejects strings that are only whitespace.
- *Why use a record for the DTO?* It is immutable, short, and Jackson supports it. Less boilerplate than a class with getters and setters.

## 7. Spring Boot concepts used

| Concept | Where | One-line explanation |
|---|---|---|
| `@SpringBootApplication` | `UrlShortenerApplication` | Enables auto-configuration, component scanning, and configuration in one annotation |
| Embedded Tomcat | `spring-boot-starter-web` | The server runs inside the jar. No separate install. |
| `@RestController` | controllers | `@Controller` + `@ResponseBody`: return values become JSON |
| `@RequestMapping`, `@GetMapping`, `@PostMapping` | controllers | URL and method routing |
| `@PathVariable`, `@RequestBody` | controllers | Bind the URL segment and the JSON body to parameters |
| `@Service`, `@Repository` | service, store | Mark Spring-managed beans (`@Repository` also marks the persistence role) |
| Constructor injection | all classes | Dependencies are passed via the constructor. Fields can be `final` and tests can create objects without Spring. |
| `@Value` | `UrlController`, `WebConfig` | Reads values from `application.properties` |
| `@RestControllerAdvice` | `GlobalExceptionHandler` | Global exception to response mapping |
| `WebMvcConfigurer` | `WebConfig` | Customize Spring MVC (here, CORS) |
| `@SpringBootTest` + `MockMvc` | `UrlControllerTest` | Start the real context and call controllers without a network |

**Request path through Spring MVC:** Tomcat thread → `DispatcherServlet` → handler mapping finds the controller method → argument resolvers build parameters (JSON converted by Jackson) → method runs → return value converted to JSON → response. Exceptions go to `@ExceptionHandler` methods.

**Likely questions**
- *What is dependency injection?* Objects receive their dependencies instead of creating them. Spring builds the objects (beans), wires them, and manages their lifecycle. It makes code testable and loosely coupled.
- *Why constructor injection over `@Autowired` on fields?* Dependencies are explicit and `final`, the object cannot exist half-built, and unit tests can pass a plain object in.
- *What does auto-configuration do?* It looks at the jars on the classpath and sets up sensible defaults, for example Tomcat and Jackson because the web starter is present. You override them in `application.properties`.
- *What is a bean's default scope?* Singleton, one instance per application context.

## 8. Tomcat and deployment

**What I did.** Spring Boot packages Tomcat inside the executable jar. `java -jar url-shortener-1.0.0.jar` starts Tomcat on port 8080 and runs the app. Tomcat is the servlet container that receives HTTP and calls Spring's `DispatcherServlet`.

**Two ways to run on Tomcat**

| Option | How | When |
|---|---|---|
| Embedded (this project) | `java -jar app.jar` | Simple, one artifact, common with containers |
| External Tomcat | Build a `.war` and copy it into Tomcat's `webapps/` | Company already runs shared Tomcat servers |

To produce a WAR for an external Tomcat you would: set `<packaging>war</packaging>` in `pom.xml`, extend `SpringBootServletInitializer` in the main class, and mark the Tomcat starter as `provided`. I did not do this here, and the project runs on embedded Tomcat. If an interviewer asks, say exactly that and explain the WAR steps above.

Useful settings: `server.port`, `server.tomcat.threads.max` (request thread pool size, default 200).

**Likely questions**
- *What is a servlet container?* Software that implements the Servlet API: it accepts HTTP connections, manages a thread pool, and maps requests to servlets. Tomcat is one. Jetty and Undertow are others.
- *Jar vs war?* A jar is self-contained with an embedded server. A war is a web archive deployed into an external server.

## 9. CORS and the front end

**CORS.** Browsers block a page from `http://localhost:5173` from calling `http://localhost:8080` unless the server allows it, because the origins differ (different port). `WebConfig` allows the origin from `app.cors.allowed-origins` for `/api/**`.

In development I also use the Vite proxy (`/api` goes to `:8080`), so the browser talks to one origin and CORS is not triggered. I kept both so the API also works if the front end is hosted elsewhere.

The short link itself (`http://localhost:8080/4c93`) is opened by the browser as a normal navigation, not an AJAX call, so CORS does not apply to it.

**React structure**

| File | Role |
|---|---|
| `App.jsx` | Holds the list of links in state, loads them on start (`useEffect`), refreshes after create |
| `components/UrlForm.jsx` | Controlled inputs, submit handler, shows server error messages |
| `components/UrlList.jsx` | Renders links, copy button, "Refresh clicks" |
| `api.js` | `fetch` wrapper that turns a JSON error body into a thrown `Error` |

Concepts: `useState`, `useEffect`, `useCallback`, controlled components, lifting state up (`App` owns the list, the form calls `onCreate`), list keys (`key={u.shortCode}`).

**Likely questions**
- *What is CORS and what is a preflight?* The browser sends an `OPTIONS` request first for non-simple requests (for example JSON `POST`). The server must answer with `Access-Control-Allow-*` headers.
- *Why is CORS not a server security feature?* It only instructs browsers. curl ignores it.
- *Controlled vs uncontrolled input?* Controlled inputs take their value from React state and update it on change.

## 10. Testing

| Test | What it proves |
|---|---|
| `UrlServiceTest` | Create and resolve, duplicate alias rejected, bad URLs rejected, unknown code, alias/generated collision, concurrency (8,000 unique codes, exact click count) |
| `UrlControllerTest` | Real HTTP semantics via `MockMvc`: 201 with short URL, 302 with correct `Location` header and click counting, 404, 400 for several bad inputs, 409 |

Run: `cd backend && ./mvnw test`. Result: 11 tests pass.

**Likely questions**
- *Unit vs integration test?* `UrlServiceTest` creates objects directly and is fast. `UrlControllerTest` boots Spring and tests the web layer plus validation plus exception handling together.
- *How would you test it under load?* A tool such as JMeter or k6 against the running jar, watching throughput and p99 latency.

## 11. Limitations and how I would improve it

Be upfront about these. Interviewers value knowing the limits.

| Limitation | Improvement |
|---|---|
| Data lost on restart | Store in a database (JPA + MySQL/PostgreSQL) with a unique index on `short_code` |
| Single instance only | Shared database and a shared ID source |
| Redirect reads hit one map | Add a cache (Redis) in front of the database. Reads far outnumber writes in a shortener. |
| Click count is a single number | A `ClickEvent` table or stream with time, referrer, and user agent. Write asynchronously so redirects stay fast. |
| Guessable codes | Random or scrambled IDs |
| No abuse protection | Rate limiting, URL safety checks, authentication |
| No expiry | `expiresAt` field and a scheduled cleanup (`@Scheduled`) or TTL in Redis |
| Same URL gets a new code each time | Look up by URL first (needs a reverse index) |
| Memory grows without limit | Eviction policy or a database |

**Scaling talk (common system design follow-up).** Reads dominate (maybe 100 redirects per creation). Put a CDN or cache in front. Use a database with an index on the code. Generate IDs in ranges per server to avoid a central bottleneck. Add replicas for reads.

## 12. Quick-fire questions

- **Why Java 21?** It is the current long-term support release, and records are used for the DTOs.
- **Why Maven wrapper?** Anyone can build with the same Maven version without installing it.
- **What is `ResponseEntity`?** An object that carries the status code, headers, and body, so I control all three.
- **What is a `record`?** A compact immutable data class. The compiler generates the constructor, getters (`url()`), `equals`, `hashCode`, and `toString`.
- **What does `final` on a field give you?** The reference cannot change after construction, and Java guarantees it is safely visible to other threads.
- **Where would you add a database?** Replace `UrlStore` with a Spring Data JPA `JpaRepository<UrlMapping, String>`, make `UrlMapping` an `@Entity`, and make the click increment a SQL `UPDATE ... SET clicks = clicks + 1`.
- **How would you make clicks accurate across servers?** An atomic increment in the shared store (SQL `UPDATE`, or Redis `INCR`).
- **What happens when two users submit the same alias at the same moment?** `putIfAbsent` is atomic. One succeeds with 201 and the other gets 409.
- **How do you handle a very long URL?** `@Size(max = 2048)` returns 400 with a message.
- **Why not store the full short URL?** I store only the code. The base URL is configuration and can change (domain change) without touching data.

## 13. Cheat sheet to memorize

1. Three layers: controller, service, store. DTOs on the edges.
2. `POST` returns 201, redirect returns 302 (not cached, so clicks are counted).
3. Codes: atomic counter from 1,000,000, encoded in Base62.
4. Thread safety: `ConcurrentHashMap`, `putIfAbsent`, `AtomicLong`, immutable fields.
5. Validation: annotations on the DTO plus URI parsing in the service. Only http/https.
6. Errors: custom exceptions, one `@RestControllerAdvice`, JSON error body.
7. Tomcat is embedded in the Spring Boot jar. A WAR is possible for an external Tomcat.
8. Limits: memory only, single node. Next step is a database and Redis.
