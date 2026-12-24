# QA-REPORT — Finora

> **Agente:** `qa-engineer` | **Playbooks:** `CLAUDE.md`, `AGENTS.md`, `standards/06-qa-and-testing.md`  
> **Escopo de escrita:** exclusivo em `backend/src/test/` e `docs/QA-REPORT.md`.

---

## T-01 — Bootstrap do Backend, Docker Compose, Observabilidade e Healthcheck

- **Data:** 2026-12-24
- **Requisitos:** `RNF-09`, `RNF-10` (Modo: `Teste Pós-Implementação`)
- **Status QA:** **APROVADO (100% dos testes passando)**

### 1. Execução da Suíte de Testes

- **Comando executado:** `mvn -f backend/pom.xml test`
- **Ambiente:** Java 21.0.2, Spring Boot 3.4.3, JUnit 5 (Maven Surefire 3.5.2)
- **Resultado Baseline (pré-complementação QA):** `Tests run: 10, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, 13.449 s)
- **Resultado Final (pós-complementação QA):** `Tests run: 13, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, 16.681 s)

### 2. Matriz de Validação do DoD (`T-01`)

| Critério do DoD / Requisito | Cobertura em `FinoraApplicationBootstrapTest` | Evidência / Resultado | Status |
| :--- | :--- | :--- | :--- |
| Contexto Spring sobe sem JPA/Hibernate no classpath (`RNF-10`) | `contextLoadsWithoutJpaOrHibernateOnClasspath` | Verifica `ClassUtils.isPresent("jakarta.persistence.EntityManagerFactory") == false` e `ClassUtils.isPresent("org.hibernate.SessionFactory") == false`; `backend/pom.xml` usa `spring-boot-starter-jdbc` + Flyway + PostgreSQL, sem `spring-boot-starter-data-jpa`. | **PASS** |
| `GET /actuator/health` retorna `200 {"status":"UP"}` sem detalhes internos (`RNF-09`) | `actuatorHealthReturnsUpWithoutInternalDetails` | Valida HTTP `200`, `$.status == "UP"` e ausência de `$.components` e `$.details` (alinhado a `application.yml`: `show-details: never`, `show-components: never`). | **PASS** |
| Eco e sanitização de `X-Correlation-Id` (`RNF-09`) | `correlationIdHeaderIsEchoedWhenValid`, `correlationIdHeaderIsGeneratedWhenMissingOrUnsafe`, `correlationIdHeaderRespectsBoundaryLengthAndTrimsWhitespace` | Valida eco de ID válido (`req-corr-12345`), geração de UUID v4 quando ausente, em branco (`"   "`) ou inseguro (`bad value with spaces/../../`), trim de espaços externos (`"  req-trim-01  "` -> `"req-trim-01"`), fronteira máxima aceita (64 chars) e rejeição acima do limite (65 chars -> novo UUID). | **PASS** |
| `400 Bad Request` em `application/problem+json` sem stack trace (`RNF-09`) | `validationErrorReturns400ProblemDetailWithFieldErrors`, `malformedJsonReturns400ProblemDetailWithoutLeakingParserDetails` | Valida `application/problem+json`, `status: 400`, `code: VALIDATION_ERROR` com `errors[0].field`/`message` e `code: BAD_REQUEST` para JSON malformado, `correlationId`, ausência de `$.trace` e ausência de `JsonParseException`/`HttpMessageNotReadableException` no corpo. | **PASS** |
| `401 Unauthorized` em `application/problem+json` sem stack trace (`RNF-09`) | `unauthenticatedRouteReturnsProblemDetailWithCorrelationId` | Valida HTTP `401`, `application/problem+json`, eco do header `X-Correlation-Id`, `status: 401`, `code: UNAUTHORIZED`, `correlationId` no payload e ausência de `$.trace`. | **PASS** |
| `403 Forbidden` em `application/problem+json` sem stack trace (`RNF-09`) | `accessDeniedReturns403ProblemDetail` | Valida HTTP `403`, `application/problem+json`, `status: 403`, `code: FORBIDDEN`, `correlationId` e ausência de `$.trace`. | **PASS** |
| `404 Not Found` em `application/problem+json` sem stack trace (`RNF-09`) | `unknownRouteReturns404ProblemDetailWithoutStackTrace` | Valida HTTP `404`, `application/problem+json`, eco do header `X-Correlation-Id`, `type`, `status: 404`, `code: RESOURCE_NOT_FOUND`, `instance`, `correlationId` e ausência de `$.trace`. | **PASS** |
| `405 Method Not Allowed` em `application/problem+json` sem stack trace (`RNF-09`) | `methodNotAllowedReturns405ProblemDetailWithoutStackTrace` | Valida HTTP `405`, `application/problem+json`, eco do header `X-Correlation-Id`, `type`, `status: 405`, `code: METHOD_NOT_ALLOWED`, `correlationId` e ausência de `$.trace`. | **PASS** |
| `415 Unsupported Media Type` em `application/problem+json` sem stack trace (`RNF-09`) | `unsupportedMediaTypeReturns415ProblemDetail` | Valida HTTP `415`, `application/problem+json`, `status: 415`, `code: UNSUPPORTED_MEDIA_TYPE`, `correlationId` e ausência de `$.trace`. | **PASS** |
| `500 Internal Server Error` em `application/problem+json` sem stack trace ou vazamento (`RNF-09`) | `unexpectedExceptionReturns500ProblemDetailWithoutLeakingDetails` | Valida HTTP `500`, `application/problem+json`, `status: 500`, `code: INTERNAL_SERVER_ERROR`, `correlationId`, ausência de `$.trace`, e garante que o corpo não contém `"sensitive-internal-detail"` nem `"IllegalStateException"`. | **PASS** |
| Logs estruturados em JSON com `correlationId` e sem PII (`RNF-09`) | Inspeção de `logback-spring.xml` + saída real do `mvn test` | `LogstashEncoder` emite JSON estruturado com `timestamp`, `level`, `logger`, `message`, `service: "finora-backend"` e `correlationId` via MDC (confirmado na execução real: `"correlationId":"server-err-001"`). | **PASS** |
| `docker-compose.yml` com PostgreSQL 16 sem senha hardcoded (`T-01`) | Inspeção estática de `docker-compose.yml` | Imagem `postgres:16-alpine`, `POSTGRES_PASSWORD:?POSTGRES_PASSWORD is required` (sem senha padrão), porta vinculada a `127.0.0.1` e `healthcheck` com `pg_isready`. *(Nota: subida de container `docker compose up -d` não foi executada nesta rodada; banco real PostgreSQL 16 será exercitado via Testcontainers na `T-02`.)* | **PASS (estático)** |

### 3. Melhorias Aplicadas pelo `qa-engineer` (Exclusivamente em `backend/src/test/`)

1. **`backend/src/test/java/com/finora/FinoraApplicationBootstrapTest.java`:**
   - Adicionado `correlationIdHeaderRespectsBoundaryLengthAndTrimsWhitespace` (valores de fronteira: 64 chars válido, 65 chars rejeitado, trim de espaços e string em branco).
   - Adicionado `malformedJsonReturns400ProblemDetailWithoutLeakingParserDetails` (entrada malformada `400 BAD_REQUEST` sem vazamento de exceções de parser).
   - Adicionado `methodNotAllowedReturns405ProblemDetailWithoutStackTrace` (`405 METHOD_NOT_ALLOWED` em RFC 7807 sem stack trace).
2. **`backend/src/test/resources/application-bootstrap-test.yml`:**
   - Incluído `org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration` na lista `spring.autoconfigure.exclude` do perfil de teste (antes sobrescrita sem essa entrada do `application.yml`), eliminando o `WARN` de senha gerada em memória durante o boot da suíte.

### 4. Riscos e Observações Não Bloqueantes

- **Aviso de self-attach do Mockito na JVM 21:** `Mockito is currently self-attaching to enable the inline-mock-maker`. Não bloqueia a `T-01` (já há `-XX:+EnableDynamicAgentLoading` no `maven-surefire-plugin`), mas vale registrar para eventual fixação explícita de `-javaagent` em futuras atualizações do JDK.
- **Execução de PostgreSQL real:** `T-01` valida o contexto com perfil `bootstrap-test` sem datasource ativo (conforme esperado antes das migrations `V1`/`V2`). A validação contra PostgreSQL 16 real ocorrerá na `T-02` via Testcontainers.

### 5. Checklist de Saída do `qa-engineer`

- [x] Escrita restrita exclusivamente a `backend/src/test/` e `docs/QA-REPORT.md`.
- [x] Terminal utilizado exclusivamente para executar a suíte de testes e listar arquivos de verificação.
- [x] Todos os itens verificáveis do DoD da `T-01` (`RNF-09`, `RNF-10`) mapeados para testes automatizados.
- [x] Casos de fronteira, entradas malformadas e cenários de erro (`400`, `401`, `403`, `404`, `405`, `415`, `500`) cobertos.
- [x] Suíte executada integralmente via `mvn -f backend/pom.xml test` com **100% de aprovação** (`13/13`, 0 falhas, 0 erros, 0 ignorados).
- [x] `docs/QA-REPORT.md` registrado com comando executado, total de testes, matriz de cobertura e observações.

---

## T-02 — Migrations Flyway (`V1` e `V2`) e Teste de Integração com Testcontainers

- **Data:** 2026-12-24
- **Requisitos:** `RF-04`, `RNF-06`, `RNF-07`, `RNF-08`, `RNF-10`, `CA-06` (Modo: `Teste Pós-Implementação`)
- **Ressalvas de `docs/REVIEW.md` cobertas:** `M-02` (asserção explícita do nome da constraint PostgreSQL via `PSQLException`), `M-03` (verificação da definição completa dos índices em `pg_indexes.indexdef`) e lacunas de borda `S-06`.

### 1. Execução da Suíte de Testes

- **Comando executado:** `mvn -f backend/pom.xml test`
- **Ambiente:** Java 21.0.2, Spring Boot 3.4.3, Maven Surefire 3.5.2, Testcontainers (`postgres:16-alpine`, PostgreSQL 16.16)
- **Saída real:**
  ```text
  [INFO] Running com.finora.FinoraApplicationBootstrapTest
  [INFO] Tests run: 13, Failures: 0, Errors: 0, Skipped: 0
  [INFO] Running com.finora.infrastructure.persistence.FlywayMigrationIT
  [INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 44.05 s -- in com.finora.infrastructure.persistence.FlywayMigrationIT
  [INFO]
  [INFO] Results:
  [INFO]
  [INFO] Tests run: 25, Failures: 0, Errors: 0, Skipped: 0
  [INFO] BUILD SUCCESS
  [INFO] Total time:  01:00 min
  ```

### 2. Matriz de Validação do DoD (`T-02`) e Ressalvas de Review

| Critério do DoD / Ressalva | Cobertura em `FlywayMigrationIT` | Evidência / Resultado | Status |
| :--- | :--- | :--- | :--- |
| Flyway aplica `V1` e `V2` limpos em PostgreSQL 16 real via Testcontainers (`CA-06`, `RNF-10`) | `flywayAppliesV1AndV2AndCreatesAllDomainTables` | `flyway_schema_history` registra versões `["1", "2"]` com `success = TRUE` em PostgreSQL 16.16; cria as 5 tabelas de domínio (`users`, `refresh_tokens`, `categories`, `transactions`, `idempotency_keys`). | **PASS** |
| Precisão monetária `NUMERIC(19,4)` e soft delete `deleted_at TIMESTAMPTZ` (`RNF-06`, `RNF-08`) | `transactionsColumnsMatchNumericPrecisionAndSoftDeleteMetadata`, `transactionsTablePreservesNumericPrecisionSoftDeleteAndCategoryRestrict` | Valida `numeric(19,4)` no schema e persistência exata (`12345.6789`, `scale = 4`), `deleted_at` nulo -> preenchido em soft delete e `fk_transactions_category` (`ON DELETE RESTRICT`). | **PASS** |
| **Ressalva `M-03`:** Validação completa dos 8 índices compostos e parciais em `pg_indexes.indexdef` (`RNF-08`) | `expectedCompositeAndPartialIndexesMatchDefinition` | Consulta `pg_indexes.indexdef` e valida unicidade (`CREATE UNIQUE INDEX`), tabela alvo, colunas/ordem `DESC` e predicados parciais (`WHERE (user_id IS NULL)`, `WHERE (user_id IS NOT NULL)`, `WHERE (revoked_at IS NULL)`, `WHERE (deleted_at IS NULL)`) para todos os 8 índices. | **PASS** |
| `V2` popula exatamente 8 categorias de sistema determinísticas e idempotentes (`RF-04`) | `v2SeedsAllEightSystemCategoriesWithExpectedMetadata`, `v2SeedIsIdempotentWhenReexecuted` | Valida os 8 UUIDs fixos, nomes UTF-8, slugs, tipos (`EXPENSE`/`INCOME`/`BOTH`), `icon_key`, `is_system = TRUE` e reexecução direta do SQL de `V2` retornando `0` linhas inseridas e mantendo contagem `= 8`. | **PASS** |
| **Ressalva `M-02`:** Rejeição de violações `CHECK`/`UNIQUE`/`FK` validando o nome exato da constraint PostgreSQL (`RNF-06`, `RNF-07`, `CA-06`) | `usersTableEnforcesUniqueEmailConstraint`, `categoriesTableEnforcesCheckAndPartialUniqueSlugConstraints`, `transactionsTableEnforcesAmountTypeAndCurrencyCheckConstraints`, `transactionsTablePreservesNumericPrecisionSoftDeleteAndCategoryRestrict`, `idempotencyKeysTableEnforcesUniqueUserKeyStatusCheckAndJsonbResponse`, `refreshTokensTableEnforcesUniqueHashAndSetNullOnReplacement` | Helper `assertConstraintViolation` valida `DataIntegrityViolationException` + `PSQLException.getServerErrorMessage().getConstraint()` exato para: `uq_users_email`, `chk_categories_type`, `chk_categories_system_owner` (ambos ramos), `uq_categories_system_slug`, `uq_categories_user_slug`, `chk_transactions_amount_positive` (`0`, `-0.0001`, `-5.00`), `chk_transactions_type`, `chk_transactions_currency`, `fk_transactions_category`, `uq_idempotency_user_key`, `chk_idempotency_status` e `uq_refresh_tokens_token_hash`. | **PASS** |
| Fronteira positiva mínima em `transactions.amount` (`RNF-06`) | `transactionsTableEnforcesAmountTypeAndCurrencyCheckConstraints` | Valida persistência de `0.0001` (menor valor positivo suportado por `NUMERIC(19,4)`) enquanto `0` e `-0.0001` são rejeitados por `chk_transactions_amount_positive`. | **PASS** |
| Escopo composto de `idempotency_keys` e persistência de `JSONB` (`RNF-07`, `S-06`) | `idempotencyKeysTableEnforcesUniqueUserKeyStatusCheckAndJsonbResponse` | Valida que dois usuários distintos podem usar o mesmo `idempotency_key` UUID, rejeita duplicidade no mesmo usuário (`uq_idempotency_user_key`) e valida persistência de `response_status` e `response_body` (`JSONB`). | **PASS** |
| Políticas `ON DELETE CASCADE` e `ON DELETE SET NULL` (`S-06`) | `refreshTokensTableEnforcesUniqueHashAndSetNullOnReplacement`, `deletingUserCascadesOwnedRecordsAndPreservesSystemCategories` | Valida `SET NULL` em `replaced_by_token_id` e `CASCADE` em `categories` (custom), `refresh_tokens`, `transactions` e `idempotency_keys` preservando as 8 categorias de sistema. | **PASS** |

### 3. Melhorias Aplicadas pelo `qa-engineer` (Exclusivamente em `backend/src/test/`)

1. **`backend/src/test/java/com/finora/infrastructure/persistence/FlywayMigrationIT.java`:**
   - **M-02:** Adicionado helper `assertConstraintViolation(ThrowingCallable, String)` que valida o nome exato da constraint via `PSQLException.getServerErrorMessage().getConstraint()` em todas as asserções de violação `CHECK`, `UNIQUE` e `FK` (eliminando risco de falso positivo por `DataIntegrityViolationException` genérica).
   - **M-03:** Substituído `expectedCompositeAndPartialIndexesExist` por `expectedCompositeAndPartialIndexesMatchDefinition`, inspecionando `pg_indexes.indexdef` para validar unicidade, colunas/ordenação `DESC` e predicados `WHERE` dos 8 índices.
   - **Casos de borda (`S-06`):** Adicionado `v2SeedIsIdempotentWhenReexecuted`, fronteira `0.0001` vs `-0.0001` em `amount`, compartilhamento da mesma `idempotency_key` por usuários distintos com persistência `JSONB`, e verificação de `ON DELETE CASCADE` para `categories.user_id` preservando as 8 categorias de sistema.

### 4. Riscos e Observações Não Bloqueantes

- **Ressalva `M-01` de `docs/REVIEW.md`:** `backend/src/test/resources/docker-java.properties` mantém `api.version=1.44` (compatibilidade com Docker Engine local). Acompanhamento previsto na `T-14` (CI) para eventual atualização de `testcontainers.version` em `backend/pom.xml` (fora do escopo de escrita do `qa-engineer`).
- **Regressão `T-01`:** Todos os 13 testes de `FinoraApplicationBootstrapTest` permaneceram verdes junto aos 12 testes de `FlywayMigrationIT` (`25/25`).

### 5. Checklist de Saída do `qa-engineer` (`T-02`)

- [x] Escrita restrita exclusivamente a `backend/src/test/` e `docs/QA-REPORT.md` (zero alterações em código de produção).
- [x] Todos os critérios do DoD da `T-02` e as ressalvas `M-02` e `M-03` de `docs/REVIEW.md` cobertos por testes automatizados.
- [x] Suíte completa executada via `mvn -f backend/pom.xml test` com **25 testes, 0 falhas, 0 erros e 0 ignorados**.
- [x] Histórico anterior de `docs/QA-REPORT.md` preservado.

Status: APROVADO
