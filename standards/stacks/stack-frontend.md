# Stack Module — Frontend (React + TypeScript + Vite + Tailwind CSS)

> **Agente:** `developer` *(sob demanda)* & `qa-engineer` | **Stack:** React 19/18 + TypeScript (`strict: true`) + Vite + Tailwind CSS.  
> **Teste do Sim/Não:** Toda regra abaixo deve ser verificável via `tsc --noEmit`, linter, testes ou inspeção de diff.

---

## 1. Estrutura de Pastas por Feature e Desacoplamento

1. **Organize por feature/domínio em `src/features/<feature>/`:**
   ```text
   src/
   ├── app/                  # Router, providers globais, layout base
   ├── shared/               # Componentes UI puros, tokens, formatadores, httpClient
   └── features/<feature>/
       ├── api/              # Chamadas HTTP e mapeamento DTO → modelo de UI
       ├── model/            # Tipos TS, schemas Zod, regras puras de apresentação
       ├── hooks/            # Hooks de estado assíncrono e orquestração
       └── components/       # Componentes visuais (zero fetch direto)
   ```
2. **Isole infraestrutura de componentes visuais:** **Rejeite** chamadas diretas a `fetch`/`axios` ou manipulação de `localStorage` dentro de componentes JSX (`components/`). Toda comunicação externa passa por `features/<feature>/api/` usando o `httpClient` central.

---

## 2. Tipagem Estrita, Schemas (Zod) e Precisão Monetária

3. **TypeScript estrito obrigatório:** Exija `"strict": true`, `"noUncheckedIndexedAccess": true` e `"noImplicitAny": true` no `tsconfig.json`. **Rejeite** `any`, `@ts-ignore` ou type assertions (`as Foo`) sem guarda de tipo/schema.
4. **Validação na fronteira com Zod:** Valide **100% dos formulários** e **respostas críticas da API** com schemas Zod (`safeParse`). Derive os tipos TS via `z.infer<typeof schema>` para evitar duplicação.
5. **Precisão monetária sem perda em JS:**
   - **Proíba** aritmética em ponto flutuante (`0.1 + 0.2`) sobre valores monetários no cliente.
   - Transporte dinheiro como **string decimal** (ex.: `"1250.50"`, vinda de `BigDecimal` do backend) ou **inteiro em centavos** (`125050`), e formate exclusivamente via `Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" })`.

---

## 3. Estados Assíncronos, Formulários e Idempotência

6. **Trate obrigatoriamente os 4 estados em toda tela/lista:** `loading` (skeleton/spinner acessível com `aria-busy="true"`), `empty` (mensagem + CTA), `error` (mensagem legível + botão `Tentar novamente`) e `success`.
7. **Bloqueie duplo submit e envie `Idempotency-Key`:**
   - Desabilite o botão durante mutações (`isSubmitting`), exibindo rótulo de progresso (`Salvando...`).
   - Para mutações financeiras (`POST`), gere um UUID v4 (`crypto.randomUUID()`) por intenção do usuário e envie no header `Idempotency-Key`, reutilizando a mesma chave em retries da mesma tentativa.
8. **Preservação de dados e erros inline:** Em falha de validação ou erro HTTP (`4xx`/`5xx`), mantenha todos os valores digitados no formulário, exiba erro inline associado via `aria-invalid="true"` + `aria-describedby` e bloqueie fechamento acidental de modal com rascunho não salvo.
9. **Respeite os tokens de `docs/DESIGN.md`:** Use classes utilitárias mapeadas aos tokens do Tailwind. **Rejeite** valores arbitrários (`text-[#...]`, `p-[13px]`) fora do tema configurado.

---

## 4. Segurança no Frontend (OWASP)

10. **Zero segredos em variáveis públicas (`VITE_*`):** Nunca exponha API keys privadas, segredos JWT ou credenciais em variáveis `VITE_*` (todo valor `VITE_*` entra no bundle público do navegador).
11. **Prevenção contra XSS:** **Rejeite** `dangerouslySetInnerHTML`, `innerHTML`, `eval` ou URLs `javascript:` em `href`. Caso HTML sanitizado seja estritamente inevitável, exija sanitização com DOMPurify + revisão `Crítico`.
12. **Armazenamento seguro de sessão/tokens:** Prefira **cookies `HttpOnly; Secure; SameSite=Strict`** (ou `Lax`) emitidos pelo backend para refresh tokens; mantenha access tokens curtos apenas em memória (evite `localStorage` para tokens de sessão). Limpe estado sensível no logout.

---

## 5. Testes Automatizados (TDD Proporcional + Testing Library)

13. **Alinhe ao TDD Proporcional (`standards/06-qa-and-testing.md`):**
    - **TDD Estrito:** schemas Zod de validação crítica, parsers/formatadores monetários e hooks de cálculo/submissão idempotente.
    - **Testes Pós-Implementação:** componentes visuais, telas estáticas e formulários CRUD simples via `qa-engineer`.
14. **Use queries acessíveis na Testing Library:** Priorize `getByRole`, `getByLabelText` e `getByText`. **Rejeite** seletores frágeis por classe CSS ou `getByTestId` quando houver role/label semântico.
15. **Verifique acessibilidade automatizada:** Execute asserções `axe` (`vitest-axe` / `jest-axe`) nos componentes críticos de formulário e modal para validar contraste/ARIA sem regressão.

---

## 6. Checklist de Saída do Frontend

- [ ] `tsc --noEmit`, lint e `vite build` passam com zero erros e zero `any`.
- [ ] Nenhum `fetch` direto em componentes visuais; contratos validados com Zod.
- [ ] Dinheiro manipulado em centavos ou string decimal + `Intl.NumberFormat` (zero float).
- [ ] Estados `loading`, `empty`, `error` (com retry), bloqueio de duplo clique e `Idempotency-Key` implementados.
- [ ] Zero segredos em `VITE_*`, zero `dangerouslySetInnerHTML` e testes com queries acessíveis passando.

---

## Referências

- React Official Docs (`https://react.dev`) & Vite Official Docs (`https://vite.dev/guide/env-and-mode`)
- TypeScript Handbook (`https://www.typescriptlang.org/tsconfig`) & Tailwind CSS Docs (`https://tailwindcss.com/docs`)
- Testing Library Guiding Principles (`https://testing-library.com/docs/guiding-principles/`)
- OWASP Cross Site Scripting Prevention & HTML5 Security Cheat Sheets (`https://cheatsheetseries.owasp.org`)
- `07_Stacks_Sob_Demanda/frontend/Magic+Front+-+v2.pdf`
