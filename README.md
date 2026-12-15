# Student Management System API

[![Tests](https://github.com/LJunLL/sms-api/actions/workflows/tests.yml/badge.svg)](https://github.com/LJunLL/sms-api/actions/workflows/tests.yml)

A RESTful API built with Java and Spring Boot for managing students, courses, subjects, teachers and enrollments in an educational institution.

**Live demo:** [ljunll-sms.netlify.app](https://ljunll-sms.netlify.app) · **API docs:** [Swagger UI](https://ljunll-sms-api.onrender.com/swagger-ui.html) · **Frontend repo:** [sms-frontend](https://github.com/LJunLL/sms-frontend)

> The API runs on a free hosting plan that sleeps after 15 minutes of inactivity. The first request after that can take up to a minute while the server wakes up.

## Demo Accounts

| Username | Password | Role | Access |
|----------|----------|------|--------|
| demo-admin | demo1234 | ADMIN | Full access: create, edit and delete records |
| demo | demo1234 | USER | Read only |

Demo data is shared between all visitors and is recreated automatically if the student table is empty when the server starts.

## Architecture

```
Angular frontend  ──►  Spring Boot API  ──►  PostgreSQL
   (Netlify)          (Render, Docker)        (Neon)
```

Both the API and the frontend are redeployed automatically on every push to `main`.

## Highlights

- **Stateless JWT authentication** with Spring Security and role-based authorization (`USER` / `ADMIN`) using `@PreAuthorize`.
- **Business rules enforced in the service layer**, returning meaningful HTTP status codes (see [Business Rules](#business-rules)).
- **Consistent error responses** through a global exception handler: every error returns `status`, `error` and `message`.
- **Environment-based configuration** with Spring profiles: H2 in development, PostgreSQL in production, and no secrets in the repository.
- **Data seeders** that create roles and the admin user on startup, plus optional demo data for production.
- **Containerized** with a multi-stage Dockerfile.

## Tech Stack

- Java 21
- Spring Boot 3.4
- Spring Security + JWT
- Spring Data JPA + Hibernate
- PostgreSQL (production) / H2 (development)
- MapStruct
- Lombok
- Springdoc OpenAPI (Swagger UI)
- Docker

## AI-assisted student import (local only)

Demo video in the [frontend README](https://github.com/LJunLL/sms-frontend#screenshots).

Instead of creating students one by one, an admin can upload a messy CSV
(different column orders, dates written in words, extra rows) and import
all students at once.

### How it works

1. The file is checked (extension, encoding, size, max rows).
2. Gemini (via Spring AI) **only extracts** the data into a fixed structure.
   It never decides what is valid, and the file content is treated as data,
   never as instructions.
3. My code validates every row (DNI, email, dates) and detects duplicates
   both in the database and inside the file itself.
4. The admin sees a **preview** with each row marked as VALID, INVALID or
   DUPLICATE. Nothing is saved until they **confirm**.

### Why it's disabled in the live demo

The feature calls a paid external API, which doesn't fit a public demo.
In production, it is turned off (`app.ai.enabled=false`) and the endpoint
returns `503 Service Unavailable`.

### Running it locally

Set the `GEMINI_API_KEY` environment variable and run with the `dev` profile:

​```properties
app.ai.enabled=true
spring.ai.google.genai.api-key=${GEMINI_API_KEY}
spring.ai.google.genai.chat.options.model=gemini-3.5-flash-lite
spring.ai.google.genai.chat.options.temperature=0
​```

Temperature is set to 0 so the extraction is as deterministic as possible.
A sample file is included in `samples/import-students.csv`.

## Technical Decisions

### DTOs with MapStruct
The API receives and returns DTOs, never JPA entities. This way I don't expose sensitive data, and the API and the database can change independently: for example, the `hours` column is exposed as `weeklyHours`. MapStruct generates the mapping code at compile time, so I don't have to write it by hand.

**Cost:** MapStruct maps fields by name. If the names don't match, it still compiles and the field ends up `null`, with only an "unmapped target property" warning. I ran into this bug with `hours` / `weeklyHours`.

### Stateless JWT authentication
After login, the backend returns a token signed with `JWT_SECRET`, and the server doesn't store any session. The API runs on a free Render plan that sleeps and restarts, so in-memory sessions would log everyone out on every restart. Also, the frontend and backend are on different domains, and a token in the `Authorization` header works across domains without extra cookie configuration.

**Cost:** a token can't be revoked. If it's stolen, it works until it expires. Mitigation: a short expiration time (1 hour in production), which is safer but makes users log in more often.

### Business rules in the service layer
Business rules live in the service layer, following the Single Responsibility Principle: controllers only receive requests and delegate. The frontend can be bypassed with tools like Postman or curl, so the rules must be enforced in the backend. It also lets me test them in isolation with unit tests.

**Cost:** some validations are duplicated in the frontend (for example, the minimum weekly hours), to give users instant feedback.

### `@Transactional(readOnly = true)` at class level
Services are annotated with `@Transactional(readOnly = true)` at class level, and methods that create, update or delete override it with `@Transactional`. A transaction guarantees consistency: either all changes are saved or none (rollback). `readOnly = true` tells Hibernate that no changes will be made, so it skips dirty checking, and it prevents accidental writes in read methods.

**Cost:** if I forget `@Transactional` on a write method, it inherits `readOnly = true` and the changes may be silently lost or fail.

### What I would do differently
- **Refresh tokens:** short-lived access tokens without forcing users to log in again.
- **`unmappedTargetPolicy = ReportingPolicy.ERROR`** in MapStruct, so an unmapped field breaks the build instead of becoming `null` at runtime.
- **Database migrations with Flyway** instead of `ddl-auto=update` in production.
- **Deploy only when tests pass**, connecting the CI workflow with the deployment.
- **Integration tests** (`@WebMvcTest`, `@DataJpaTest`) in addition to unit tests.

## Getting Started

### Prerequisites

- Java 21
- Maven 3.8+

### Run in development mode

The default profile uses an H2 in-memory database loaded with sample data.

```bash
git clone https://github.com/LJunLL/sms-api.git
cd sms-api
mvn spring-boot:run
```

Development users:

| Username | Password | Role |
|----------|----------|------|
| admin | admin123 | ADMIN |
| user | password123 | USER |

Swagger UI is available at http://localhost:8080/swagger-ui.html. To test protected endpoints, log in via `/api/v1/auth/login`, copy the token and paste it into the **Authorize** button.

### Run with Docker

```bash
docker build -t sms-api .
docker run -p 8080:8080 sms-api
```

Without environment variables, the container starts with the development profile.

### Production configuration

Set the following environment variables:

```
SPRING_PROFILES_ACTIVE=prod
DB_URL=jdbc:postgresql://<host>/<database>?sslmode=require
DB_USERNAME=your_db_username
DB_PASSWORD=your_db_password
JWT_SECRET=your_secret_key
ADMIN_USERNAME=your_admin_username
ADMIN_PASSWORD=your_strong_admin_password
ADMIN_EMAIL=your_admin_email
CORS_ALLOWED_ORIGINS=https://your-frontend-url
```

Optional:

```
JWT_EXPIRATION=3600000   # token lifetime in milliseconds (default: 1 hour)
DEMO_ENABLED=true        # create demo users and sample data (default: false)
DEMO_PASSWORD=demo1234   # password for the demo users
```

On startup, an ADMIN user is created from `ADMIN_USERNAME`, `ADMIN_PASSWORD` and `ADMIN_EMAIL` if it doesn't exist. Public registration (`/api/v1/auth/register`) always creates users with the USER role.

## API Endpoints

### Auth
| Method | Endpoint | Description | Auth |
|--------|----------|-------------|------|
| POST | /api/v1/auth/register | Register new user | Public |
| POST | /api/v1/auth/login | Login and get JWT token, username and roles | Public |

### Students
| Method | Endpoint | Description | Auth |
|--------|----------|-------------|------|
| GET | /api/v1/students | Get all students | USER, ADMIN |
| GET | /api/v1/students/{id} | Get student by id | USER, ADMIN |
| POST | /api/v1/students | Create student | ADMIN |
| PUT | /api/v1/students/{id} | Update student | ADMIN |
| DELETE | /api/v1/students/{id} | Delete student | ADMIN |

### Courses
| Method | Endpoint | Description | Auth |
|--------|----------|-------------|------|
| GET | /api/v1/courses | Get all courses | USER, ADMIN |
| GET | /api/v1/courses/{id} | Get course by id | USER, ADMIN |
| POST | /api/v1/courses | Create course | ADMIN |
| PUT | /api/v1/courses/{id} | Update course | ADMIN |
| DELETE | /api/v1/courses/{id} | Delete course | ADMIN |

### Teachers
| Method | Endpoint | Description | Auth |
|--------|----------|-------------|------|
| GET | /api/v1/teachers | Get all teachers | USER, ADMIN |
| GET | /api/v1/teachers/{id} | Get teacher by id | USER, ADMIN |
| POST | /api/v1/teachers | Create teacher | ADMIN |
| PUT | /api/v1/teachers/{id} | Update teacher | ADMIN |
| DELETE | /api/v1/teachers/{id} | Delete teacher | ADMIN |

### Subjects
| Method | Endpoint | Description | Auth |
|--------|----------|-------------|------|
| GET | /api/v1/subjects | Get all subjects | USER, ADMIN |
| GET | /api/v1/subjects/{id} | Get subject by id | USER, ADMIN |
| GET | /api/v1/subjects/course/{courseId} | Get subjects by course | USER, ADMIN |
| GET | /api/v1/subjects/teacher/{teacherId} | Get subjects by teacher | USER, ADMIN |
| POST | /api/v1/subjects | Create subject | ADMIN |
| PUT | /api/v1/subjects/{id} | Update subject | ADMIN |
| DELETE | /api/v1/subjects/{id} | Delete subject | ADMIN |

### Enrollments
| Method | Endpoint | Description | Auth |
|--------|----------|-------------|------|
| GET | /api/v1/enrollments | Get all enrollments | USER, ADMIN |
| GET | /api/v1/enrollments/{id} | Get enrollment by id | USER, ADMIN |
| GET | /api/v1/enrollments/students/{id} | Get enrollments by student | USER, ADMIN |
| GET | /api/v1/enrollments/subjects/{id} | Get enrollments by subject | USER, ADMIN |
| POST | /api/v1/enrollments | Enroll student in subject | ADMIN |
| PUT | /api/v1/enrollments/{id}/grade | Update enrollment grade | ADMIN |
| DELETE | /api/v1/enrollments/{id} | Delete enrollment | ADMIN |

## Authentication

This API uses JWT Bearer token authentication. Include the token in the Authorization header:

```
Authorization: Bearer <your_token>
```

## Error Responses

All errors share the same format:

```json
{
  "status": 409,
  "error": "Conflict",
  "message": "Cannot delete a student with enrollments"
}
```

| Status | When |
|--------|------|
| 400 | Validation errors in the request body |
| 401 | Missing or invalid token, or wrong credentials |
| 403 | Authenticated but without the required role |
| 404 | Resource not found |
| 409 | Duplicate data or an operation not allowed by a business rule |

## Business Rules

- A student cannot be enrolled twice in the same subject
- Updating a grade automatically changes enrollment status to APPROVED (≥5) or SUSPENDED (<5)
- Enrollments with an assigned grade cannot be deleted
- A student with enrollments cannot be deleted
- A teacher assigned to subjects cannot be deleted
- A course with subjects cannot be deleted
- A subject with enrollments cannot be deleted
- An enrollment date cannot be before the student's enrollment date

## Testing

Unit tests cover the business rules in the service layer, using JUnit 5 and Mockito. Repositories and mappers are mocked, so the tests run without a database or a Spring context.
```bash
mvn test
```

Covered rules:
- Enrollments: duplicate enrollment, enrollment date before the student's enrollment date, grade range validation, automatic status from the grade (including the 5.0 boundary) and deletion of graded enrollments
- Deletion of students, teachers, courses and subjects with related records


## Project History

The first version of the backend was developed locally and pushed to GitHub in a single commit. Since then, changes have been committed incrementally.


## License

This project is licensed under the MIT License. See the [LICENSE](LICENSE) file for details.