# Avisera conventions

- Spec: `docs/architecture/specification.md`. Decisions in `docs/decisions/` override it.
- Modular monolith in `apps/backend` (Kotlin, Spring Boot 4, Java 21, Jackson 3). One package per domain under `com.avisera`.
- Business code uses `AIModelProvider`, never a vendor API.
- Schema changes are new Flyway migrations; never edit an applied one.
- The backend validates every model-proposed action. Secrets stay in `.env`.
- `apps/frontend` is Next.js 16; read `apps/frontend/AGENTS.md` before editing it.
- Create folders for a feature when it is built, not before.
