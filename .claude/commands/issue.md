---
description: Implementa una o varias issues de GitHub de pickcar-API siguiendo el flujo SDD del proyecto
argument-hint: <número(s) de issue> [notas extra]
---

# Tarea: implementar issue(s) de PickCar API

**Issues:** $ARGUMENTS

## 1. Contexto del proyecto

- Repositorio: `UdL-EPS-SoftArch/pickcar-API` (backend de PickCar, "Pick it, Drive it."). El frontend vive en `UdL-EPS-SoftArch/pickcar-front` y consume esta API desde `http://localhost:3000` (`allowed-origins`).
- Stack: Java 21, Spring Boot 4.1.0, Spring Data REST (HAL+JSON), Spring Security (HTTP Basic), JPA/Hibernate, Lombok, Jackson 3 (`tools.jackson.databind.ObjectMapper`).
- Tests: Cucumber 7 + JUnit 5 + MockMvc (`src/test/resources/features/*.feature`, `src/test/java/cat/udl/eps/softarch/demo/steps/*StepDefs.java`), con perfil `test`.
- Paquete base: `cat.udl.eps.softarch.demo` →
  - `domain/` entidades (extienden `UriEntity<Long>`, Lombok `@Data` + `@EqualsAndHashCode(callSuper = true)`).
  - `repository/` interfaces `@RepositoryRestResource` (con `@Query` + SpEL para control por filas).
  - `handler/` `@RepositoryEventHandler` (`@HandleBeforeCreate`, `@HandleBeforeSave`, `@HandleBeforeDelete`, `@HandleBeforeLinkSave`…).
  - `service/` lógica de negocio que no es CRUD (p. ej. `VehicleSearchService`, `AvailabilityService`, `AdminVerificationService`, `AuditService`).
  - `config/` seguridad (`WebSecurityConfig`), datos de prueba (`DBInitialization`, solo perfiles `dev`/`test`), validación (`RestValidationConfig`).
  - `audit/` anotación `@Audited` + `AuditAspect`; `util/` validadores (`PasswordValidator`, `SearchParametersValidator`).
- Modelo de dominio de referencia: `EntitiesModel.puml`.
- Antes de escribir código lee **`AGENTS.md`**, **`CONVENTIONS.md`** y **`AI_DEVELOPMENT_GUIDE.md`**, y los playbooks de `skills/` que apliquen.
- Nunca leas, edites ni sugieras cambios en `opencode.json`.

## 2. Leer las issues

1. Para cada número de issue indicado arriba, obtén de GitHub (con el MCP de GitHub o, si no está disponible, `gh issue view <n> --repo UdL-EPS-SoftArch/pickcar-API --comments`):
   título, descripción, criterios de aceptación, labels, milestone, comentarios, sub-issues e issues/PRs enlazados.
2. Revisa el código existente relacionado (entidades, repositorios, handlers, servicios, features y StepDefs) y las PRs/ramas previas de issues relacionadas (`git log --oneline`, `git branch -r`) para no duplicar trabajo.
3. Si la issue afecta a reglas de acceso, revisa `WebSecurityConfig` (matchers por método/ruta) y los roles existentes (`ROLE_ADMIN`, `ROLE_USER`, etc.) antes de diseñar las queries SpEL.
4. Si algo es ambiguo o contradice el código actual, pregúntame antes de implementar. No inventes requisitos.

## 3. Rama

- Parte de `develop` actualizado (`git fetch && git checkout develop && git pull`).
- Crea la rama `<n>-<descripcion-corta-en-kebab-case>` (convención de ramas del repo; una rama por issue salvo que te diga lo contrario).

## 4. Flujo SDD (en este orden)

1. **Spec** — `skills/sdd-feature-designer/SKILL.md`: escenarios Gherkin concisos en `src/test/resources/features/<Feature>.feature` (p. ej. `ManageBooking.feature`) que cubran los criterios de aceptación, incluidos casos de error (400/401/403/404/409) y de autorización.
2. **Red** — `skills/sdd-cucumber-steps/SKILL.md`: step definitions en `steps/<Feature>StepDefs.java`.
   - Reutiliza `StepDefs` (inyecta `StepDefs stepDefs` y usa `stepDefs.mockMvc`, `stepDefs.result`, `stepDefs.mapper`).
   - No repitas `@SpringBootTest`, `@CucumberContextConfiguration` ni configuración de contexto.
   - Reutiliza steps existentes (`The response code is <n>`, `The error message is "..."`, login en `AuthenticationStepDefs`, registro en `RegisterStepDefs`…). No dupliques expresiones de steps: Cucumber falla con steps ambiguos.
   - Ejecuta los tests y confirma que los escenarios nuevos fallan por la razón correcta.
3. **Green / Entidad + Repositorio** — `skills/spring-datarest-entity/SKILL.md`:
   - Entidad en `domain/` extendiendo `UriEntity<Long>`, con validaciones Jakarta (`@NotNull`, `@NotBlank`, …) y relaciones JPA correctas (`@JsonIdentityReference(alwaysAsId = true)` / `@JsonProperty(access = READ_ONLY)` cuando aplique, siguiendo `Record`, `Vehicle`, `Booking`).
   - Repositorio en `repository/` con `@RepositoryRestResource` y control por filas en `@Query` con SpEL, p. ej. `r.ownedBy.id = ?#{authentication.name} OR ?#{hasRole('ADMIN')} = true`.
4. **Green / Handler** — `skills/spring-datarest-handler/SKILL.md`: `@RepositoryEventHandler` en `handler/` para asignar propietario (`SecurityContextHolder`), comprobar permisos de propiedad y reglas de negocio en create/save/delete/link.
5. **Green / Servicios y seguridad (solo si la issue lo requiere)**:
   - Lógica que no sea CRUD en `service/`. Solo crea un `@RestController`/`@BasePathAwareController` si la issue lo exige explícitamente y no se puede resolver con Spring Data REST.
   - Actualiza `WebSecurityConfig` si hay nuevas rutas o reglas por método.
   - Usa `@Audited` si la acción debe quedar en el `AuditLog`.
   - Añade datos de prueba en `DBInitialization` solo si los escenarios lo necesitan (perfil `test`).
6. **Verify** — `skills/sdd-bdd-verifier/SKILL.md`:
   - `mvn clean test -Dtest=CucumberTest` y después `mvn -B package` (lo mismo que ejecuta la CI en `.github/workflows/ci-cd.yml`; incluye los tests unitarios).
   - Si falla, no vuelques el log entero: revisa `target/surefire-reports/cat.udl.eps.softarch.demo.CucumberTest.txt` y extrae escenario, step, esperado vs. obtenido y línea.
   - Aplica correcciones mínimas y repite hasta que todo pase. No des los tests por buenos sin ejecutarlos.

## 5. Reglas

- Cambios mínimos y centrados en la issue; no refactorices código no relacionado ni rompas features existentes.
- Sigue el estilo y patrones de los ficheros existentes (`Record`, `User`, `Vehicle`, `Booking` y sus repos/handlers/StepDefs) como referencia.
- Las respuestas de la API deben seguir siendo HAL compatibles con el frontend (nombres de recursos en plural camelCase, p. ej. `/bookingExtras`).
- **No hagas commits, push ni abras la PR** hasta que yo te lo ordene explícitamente. Deja los cambios sin commitear en la rama.
- Cuando te pida hacer commit, usa Conventional Commits con referencia a la issue, siguiendo el estilo del repo: `feat(#<n>): ...`, `test(#<n>): ...`, `fix(#<n>): ...`, `chore(#<n>): ...`.
- No añadas líneas `Co-Authored-By` de Claude en los commits.

## 6. Al terminar

Dame un resumen con:
- Qué criterios de aceptación cubre cada escenario.
- Ficheros creados/modificados.
- Endpoints/recursos nuevos o cambiados y quién puede acceder (rol/propietario) a cada operación.
- Resultado real de `mvn clean test -Dtest=CucumberTest` y `mvn -B package` (nº de escenarios/tests y la salida relevante si algo falla).
- Impacto en el frontend (`pickcar-front`), si lo hay.
- Puntos pendientes o dudas.
- Propuesta de mensaje(s) de commit y de título y descripción de la PR hacia `develop` (incluyendo `Closes #<n>`).
