# REVIEW — Tarefa `T-01` (Bootstrap Spring + Health + Logs)

- **Revisor:** `code-reviewer` (somente leitura no código; escrita apenas neste arquivo)
- **Referências:** `docs/SPEC.md` (RNF-09, RNF-10), `docs/TASKS.md` (T-01), `standards/01, 04, 05`, `standards/stacks/stack-backend.md`
- **Escopo auditado:** `backend/pom.xml`, `FinoraApplication`, `infrastructure/security/SecurityConfig`, `infrastructure/web/{CorrelationIdFilter, GlobalExceptionHandler, ProblemDetailFactory, FieldErrorDetail}`, `application.yml`, `logback-spring.xml`, `application-test.yml`, `FinoraApplicationBootstrapTest`, `docker-compose.yml`, `.env.example`
- **Evidência executada:** `mvn -o test` → `FinoraApplicationBootstrapTest`: **8 testes, 0 falhas, 0 erros**. A inspeção de `dependency:tree` não foi possível offline (plugin não disponível em cache); a ausência de JPA foi verificada por `pom.xml` e pelo teste em runtime (ver abaixo).

---

## Veredito: ✅ `APROVADO` (com ressalvas Médias a tratar antes/durante T-02 e T-03)

Nenhum achado `Crítico`. Os itens `Médio` não bloqueiam T-01, mas **M-01 deve ser resolvido no início de T-02** para não quebrar o Testcontainers.

---

## Checklist de foco

| Ponto solicitado | Resultado | Evidência |
| :--- | :--- | :--- |
| Ausência de Spring Data JPA/Hibernate | ✅ OK | `pom.xml` declara só `starter-jdbc`, flyway, postgresql, testcontainers; nenhum desses puxa `jakarta.persistence`/Hibernate. O teste `contextLoadsWithoutJpaOrHibernateOnClasspath` valida em runtime (classpath de teste, incluindo transitivas) e passou. |
| Sanitização/limite do `X-Correlation-Id` | ✅ OK | Allow-list `^[a-zA-Z0-9._-]{1,64}$` com `matcher().matches()` (CR/LF, espaços, aspas e Unicode rejeitados); valor inválido ou ausente → UUID gerado. MDC limpo em `finally`. Apenas o valor sanitizado é ecoado no header, no `ProblemDetail` e nos logs. |
| `SecurityConfig` | ✅ OK | `STATELESS`, CSRF/form/basic desativados, `permitAll` somente em `/actuator/health` e `/actuator/health/**`, `anyRequest().authenticated()`. 401/403 via `ProblemDetail` com texto genérico, sem `exception.getMessage()`. Rota inexistente sem token retorna 401 (sem enumeração de rotas). `management.endpoints.web.exposure.include: health` e `show-details/components: never`. |
| `docker-compose.yml` / `.env.example` | ⚠️ OK com ressalva | Sem segredos de produção; `.env.example` usa placeholder `change_me_local_only`; `.env` ignorado pelo `.gitignore`. Ressalvas em M-03 e S-02. |
| Isolamento do `application-test.yml` | ⚠️ Ressalva | Ver M-01. |

Pontos extras verificados: `server.error.*` sem stack/mensagem/exceção; `LogstashEncoder` inclui apenas a chave MDC `correlationId` (sem vazamento de MDC arbitrário); `credentials.json`, `token.json`, `.gtasks-sync.json` estão no `.gitignore` e não rastreados (`git ls-files` vazio).

---

## 🔴 Crítico

Nenhum.

## 🟠 Médio

### M-01 — [RESOLVIDO] `application-test.yml` desliga DataSource/Flyway para todo o perfil `test` e pode quebrar o Testcontainers da T-02
- **Local:** `backend/src/test/resources/application-test.yml`
- **Problema:** o perfil `test` exclui `DataSourceAutoConfiguration`, `JdbcClient/JdbcTemplate`, transaction manager e `FlywayAutoConfiguration`. Qualquer teste da T-02 que use `@ActiveProfiles("test")` (convenção natural) ou herde essa config terá DataSource/Flyway inexistentes, e `@ServiceConnection`/`@DynamicPropertySource` não terão efeito. A exclusão não é "isolada": está num arquivo compartilhado de `src/test/resources`.
- **Recomendação:** mover essa configuração para o teste que precisa dela (`@SpringBootTest(properties = "spring.autoconfigure.exclude=...")` em `FinoraApplicationBootstrapTest`) ou renomear o perfil para algo explícito (`web-only`), e deixar `test` livre para a T-02. Documentar no teste de integração da T-02 que ele não deve ativar o perfil de web-only.
- **Nota:** `application.yml` já exclui `UserDetailsServiceAutoConfiguration` e o `application-test.yml` redeclara a lista (lista de propriedades é substituída, não mesclada), portanto a duplicação é correta, mas frágil.

### M-02 — [RESOLVIDO] Handler `@ExceptionHandler(Exception.class)` com `HIGHEST_PRECEDENCE` mascara erros HTTP/segurança como 500
- **Local:** `GlobalExceptionHandler.java` (handler `handleUnexpected`)
- **Problema:** exceções que deveriam gerar 4xx e não estão mapeadas caem no catch-all e viram **500**: `HttpMediaTypeNotSupportedException` (deveria ser 415), `HttpMediaTypeNotAcceptableException` (406), `MissingServletRequestPartException`, etc. Pior para a T-03: `AccessDeniedException`/`AuthenticationException` lançadas em camada de método (`@PreAuthorize`) ou fora do filter chain seriam convertidas em 500 em vez de 403/401, quebrando o contrato anti-IDOR/auth.
- **Recomendação:** mapear 415/406 explicitamente (ou estender `ResponseEntityExceptionHandler`) e re-lançar `AccessDeniedException`/`AuthenticationException` (ou tratá-las como 403/401) antes do catch-all. Adicionar teste para `Content-Type` inválido → 415.

### M-03 — [RESOLVIDO] Credenciais de banco "fail-open" com fallback fixo em `application.yml` e `docker-compose.yml`, inconsistentes com `.env.example`
- **Local:** `application.yml` (`password: ${SPRING_DATASOURCE_PASSWORD:finora_local_dev}`), `docker-compose.yml` (`${POSTGRES_PASSWORD:-finora_local_dev}`), `.env.example` (`change_me_local_only`)
- **Problema:** se a variável não for definida em produção, a aplicação sobe silenciosamente com senha conhecida/versionada. A TASKS exige "sem senhas hardcoded de produção". Os valores default divergem do `.env.example` (confuso: quem copiar `.env.example` obtém senha diferente do default).
- **Recomendação:** remover o default de senha em `application.yml` (variável obrigatória; usar perfil `dev` para fallback local) e, no compose, usar `${POSTGRES_PASSWORD:?defina POSTGRES_PASSWORD no .env}`. Alinhar o valor do `.env.example` ao fluxo documentado. Documentar no README/`.env.example` que o valor é apenas para desenvolvimento.

## 🟡 Sugestão

- **S-01 — Testes de borda do `X-Correlation-Id`:** hoje só testa valor válido, ausente e `"bad value with spaces/../../"`. Adicionar casos: 64 vs 65 caracteres, `%0d%0a`/CRLF, aspas/JSON, string vazia e múltiplos headers.
- **S-02 — [RESOLVIDO] Postgres exposto em todas as interfaces:** `ports: "${POSTGRES_PORT:-5432}:5432"`. Preferir `127.0.0.1:${POSTGRES_PORT:-5432}:5432` para evitar exposição em rede local. Considerar fixar a imagem por digest/patch (`postgres:16.x-alpine`).
- **S-03 — Sem teste de 403:** o `accessDeniedHandler` está implementado mas não coberto. Adicionar teste (ex.: `@WithMockUser` em rota com `hasRole`) quando houver rota protegida (T-03).
- **S-04 — `ConstraintViolationException`:** `propertyPath` pode expor nomes de método/argumento (`validate.arg0`) em `errors[].field`. Normalizar para o nome do parâmetro/campo público.
- **S-05 — Logs de exceção não tratada:** `LOGGER.error(..., ex)` grava a stack completa em JSON. Correto para o servidor, mas exceções de driver SQL podem conter valores de parâmetros/PII. Avaliar sanitizar/limitar na T-02 (quando houver acesso a dados) e garantir mascaramento de `email`/`Authorization` conforme SPEC (STRIDE — Information Disclosure).
- **S-06 — Correlação duplicada:** `ProblemDetailFactory.resolveCorrelationId` gera UUID de fallback próprio; centralizar a geração/validação em um único componente para evitar divergência de regras.
- **S-07 — Dependências:** `logstash-logback-encoder` e Spring Boot 3.4.3 fixos; incluir verificação periódica de CVEs (ex.: `dependency-check`/Dependabot) no pipeline (T-posterior de CI).
- **S-08 — Cobertura do `/actuator/health` em produção:** o teste valida ausência de `components/details`, mas o perfil `test` exclui DataSource; quando o DB estiver ativo (T-02), validar que o health com DB continua sem detalhes.

---

## Conformidade com `docs/TASKS.md` (T-01) e DoD

| Item de escopo/DoD | Status |
| :--- | :--- |
| Maven Java 21 + Spring Boot 3 enxuto, sem JPA/Hibernate | ✅ |
| `docker-compose.yml` PostgreSQL 16 com variáveis configuráveis | ✅ (ver M-03/S-02) |
| `application.yml` (datasource, Flyway, health sem detalhes, logs JSON sem PII) | ✅ |
| `CorrelationIdFilter` (lê/gera, MDC, eco no header) | ✅ |
| `GlobalExceptionHandler` só `ProblemDetail`, sem stack/SQL | ✅ (ver M-02) |
| `mvn test` passa; health → `200 {"status":"UP"}`; eco de correlation id; `application/problem+json` em rota inexistente/inválida | ✅ (8/8 testes) |
| Sem scope creep (`Won't Have`) | ✅ |

## Ações exigidas antes de seguir

1. **T-02 (início):** resolver **M-01** (isolar exclusões do perfil `test`).
2. **T-03 (antes de métodos protegidos):** resolver **M-02**.
3. **Antes de qualquer deploy:** resolver **M-03**.

---

## Reavaliação dos ajustes (2026-12-24)

Reavaliados apenas M-01, M-02, M-03 e o bind `127.0.0.1` (S-02). Evidência: leitura dos arquivos alterados e `mvn -o test` → **10 testes, 0 falhas, 0 erros** (`FinoraApplicationBootstrapTest`).

| Item | Status | Evidência |
| :--- | :--- | :--- |
| **M-01** | ✅ RESOLVIDO | `application-test.yml` removido; exclusões de DataSource/JDBC/Flyway movidas para o perfil dedicado `bootstrap-test` (`application-bootstrap-test.yml`), usado só por `FinoraApplicationBootstrapTest` (`@ActiveProfiles("bootstrap-test")`). O perfil `test` fica livre para o Testcontainers da T-02. A exclusão de `UserDetailsServiceAutoConfiguration` permanece em `application.yml`. |
| **M-02** | ✅ RESOLVIDO | `GlobalExceptionHandler` agora estende `ResponseEntityExceptionHandler`; `AccessDeniedException`/`AuthenticationException` são relançadas (handler dedicado) antes do catch-all; `ErrorResponse` (ex.: 415/406) mantém o status HTTP correto em `ProblemDetail` sem vazar detalhes. Novos testes: `unsupportedMediaTypeReturns415ProblemDetail` e `accessDeniedReturns403ProblemDetail`. |
| **M-03** | ✅ RESOLVIDO | `application.yml`: `password: ${SPRING_DATASOURCE_PASSWORD}` sem fallback. `docker-compose.yml`: `POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:?POSTGRES_PASSWORD is required}` (falha explícita). `.env.example` com placeholder único `change_me_local_only`, coerente entre as variáveis. |
| **S-02 (bind)** | ✅ RESOLVIDO | `ports: "127.0.0.1:${POSTGRES_PORT:-5432}:5432"`. (A sugestão de fixar a imagem por patch/digest permanece opcional.) |

**Observação residual (Sugestão, não bloqueante):** o `mvn test` agora exige que o contexto não dependa de `SPRING_DATASOURCE_PASSWORD`; isso só funciona por causa do perfil `bootstrap-test` (DataSource excluído). Na T-02, o Testcontainers deve fornecer a senha via `@ServiceConnection`/`@DynamicPropertySource`.

**Veredito final mantido: ✅ `APROVADO`.**
