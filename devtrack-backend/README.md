# DevTrack — Backend API

Real-time Team Project Management  
**Stack:** Spring Boot 3.2 · Spring Security · JWT · OAuth 2.0 · WebSocket/STOMP · Redis · MySQL · Docker

---

## Tech Highlights (Resume Talking Points)

| Feature | Implementation |
|---|---|
| Authentication | Stateless JWT (access 24h + refresh 7d) |
| Social Login | Google OAuth 2.0 via Spring Security OAuth2 Client |
| Password Storage | BCrypt with strength 12 |
| Authorization | RBAC — Admin / Developer / Viewer via `@PreAuthorize` |
| Real-time | WebSocket + STOMP protocol; async broadcast via `SimpMessagingTemplate` |
| Caching | Redis with `@Cacheable` / `@CacheEvict`; per-cache TTLs |
| Rate Limiting | Bucket4j — 20 task creations/user/hour; 429 + Retry-After header |
| Database | MySQL 8 + Spring Data JPA / Hibernate; normalized schema with FK constraints |
| API Design | RESTful; versioned under `/api/`; clean JSON error responses |
| Containerization | Multi-stage Dockerfile; docker-compose with health checks |

---

## Project Structure

```
src/main/java/com/devtrack/
├── DevTrackApplication.java       ← @SpringBootApplication, @EnableCaching
├── config/
│   ├── SecurityConfig.java        ← SecurityFilterChain, CORS, RBAC rules
│   ├── WebSocketConfig.java       ← STOMP broker, /ws endpoint, SockJS
│   ├── RedisConfig.java           ← Cache manager, per-cache TTLs, error handler
│   ├── RateLimitFilter.java       ← Bucket4j token bucket, 429 responses
│   └── GlobalExceptionHandler.java← Clean JSON errors, no stack trace leaks
├── security/
│   ├── JwtAuthFilter.java         ← OncePerRequestFilter, Bearer token extraction
│   ├── CustomOAuth2UserService.java← Google user info → User entity
│   ├── OAuth2UserPrincipal.java   ← OAuth2User wrapper
│   └── OAuth2AuthenticationSuccessHandler.java ← Issues JWT post-OAuth
├── model/
│   ├── User.java                  ← UserDetails impl, JPA entity
│   ├── Project.java               ← @ManyToMany members, @OneToMany tasks
│   ├── Task.java                  ← Kanban card, status/priority enums
│   └── Role.java                  ← ADMIN | DEVELOPER | VIEWER
├── repository/
│   ├── UserRepository.java        ← findByEmail, findByProviderAndProviderId
│   ├── TaskRepository.java        ← findByProjectId, countByStatus (analytics)
│   └── ProjectRepository.java     ← findAllByMemberId (JPQL)
├── service/
│   ├── AuthService.java           ← register, login, refresh token
│   ├── TaskService.java           ← CRUD + Redis cache + WebSocket broadcast
│   ├── UserService.java           ← UserDetailsService impl
│   └── JwtService.java            ← generate, validate, extract claims
├── controller/
│   ├── AuthController.java        ← /api/auth/**
│   ├── TaskController.java        ← /api/tasks/**, @MessageMapping WS handler
│   └── Controllers.java           ← ProjectController + UserController
└── dto/
    └── Dtos.java                  ← Request/Response records
```

---

## Running Locally

### Option 1 — Docker (recommended, one command)

```bash
# Add your Google OAuth credentials (or skip for JWT-only)
export GOOGLE_CLIENT_ID=your-id
export GOOGLE_CLIENT_SECRET=your-secret

docker-compose up -d
```

API available at: `http://localhost:8080`

### Option 2 — Local Maven

**Prerequisites:** Java 17+, MySQL 8, Redis 7

```bash
# Start MySQL and Redis, then:
mvn spring-boot:run
```

---

## API Reference

### Auth
```
POST /api/auth/register    { name, email, password }  → { accessToken, refreshToken, user }
POST /api/auth/login       { email, password }         → { accessToken, refreshToken, user }
POST /api/auth/refresh     { refreshToken }            → { accessToken, refreshToken, user }
GET  /oauth2/authorization/google                      → redirect to Google login
```

### Tasks (JWT required)
```
GET    /api/tasks/project/{projectId}    → list all tasks (Redis cached)
GET    /api/tasks/{id}                   → get one task
POST   /api/tasks                        → create task (DEVELOPER+, rate-limited)
PUT    /api/tasks/{id}                   → update task (DEVELOPER+)
PATCH  /api/tasks/{id}/move             → move Kanban column (DEVELOPER+)
DELETE /api/tasks/{id}                   → delete task (ADMIN only)
```

### Projects
```
GET    /api/projects        → list my projects
GET    /api/projects/{id}   → get project with task counts
POST   /api/projects        → create project (DEVELOPER+)
DELETE /api/projects/{id}   → delete project (ADMIN only)
```

### Team / Users
```
GET /api/users/me           → current user profile
GET /api/users              → all users (cached 30min)
PUT /api/users/{id}/role    → update role (ADMIN only)
```

### WebSocket (STOMP)
```
Connect:    ws://localhost:8080/ws  (SockJS fallback available)
Subscribe:  /topic/project/{id}/tasks      → receive TaskEvents
Publish:    /app/task/move                 → send move command
```

---

## Environment Variables

| Variable | Default | Description |
|---|---|---|
| `DB_USERNAME` | `root` | MySQL username |
| `DB_PASSWORD` | `root` | MySQL password |
| `REDIS_HOST` | `localhost` | Redis host |
| `JWT_SECRET` | (long string) | JWT signing secret (min 32 chars) |
| `GOOGLE_CLIENT_ID` | — | Google OAuth client ID |
| `GOOGLE_CLIENT_SECRET` | — | Google OAuth client secret |
| `CORS_ORIGINS` | `http://localhost:3000` | Allowed frontend origins |

---

## Database Schema (5 tables)

```
users           → id, name, email, password, role, provider, provider_id, avatar_url
projects        → id, name, description, status, owner_id
project_members → project_id, user_id  (join table)
tasks           → id, title, description, status, priority, tag, due_date, project_id, created_by, assignee_id
```

---

*Built by Sudeshh Y — [GitHub](https://github.com/sudeshhy)*
