# DESIGN — Finora (Sistema de Design, Tokens e Arquitetura Visual)

> **Agente:** `ui-ux-designer` | **Versão:** 2.0.0 | **Status:** Aprovado para implementação MVP (pré-T-13)  
> **Fontes:** Protótipo Figma *Protótipo Aplicação Finora* (`fileKey: AcF7j2u5560hlFZE5RwIub`), referências estruturais acopladas em [`docs/references/`](./references/) (Wise Web, Wise iOS, Copilot Web e Copilot Mobile), `docs/SPEC.md`, `docs/TASKS.md`, `standards/03-ui-ux-design.md`, `standards/stacks/stack-frontend.md`.

---

## 1. Diretriz Visual, Identidade e Alinhamento com o MVP

O **Finora** combina a **identidade cromática própria em teal/verde-menta** (estritamente conforme **WCAG 2.2 AA**) com uma **arquitetura de telas limpa, respirável e de baixa carga cognitiva**, inspirada estruturalmente nas referências de produto acopladas em `docs/references/`:

- **Identidade preservada (inegociável):** Fundo suave `#F7FCFA` (app autenticado) e canvas branco limpo `#FFFFFF` (autenticação), superfícies brancas `#FFFFFF` com bordas sutis `#DDEEE8`, tipografia **Inter** em verde-floresta profundo `#203C38` e verde-esmeralda institucional `#087D68` / `#176B5A` para foco na ação primária.
- **O que absorvemos das referências (somente estrutura):** Layout com sidebar fixa à esquerda no desktop, navegação em pílulas suaves (`rounded-full`), hierarquia tipográfica aberta para o saldo (sem bloco colorido gigante), ações rápidas em botões pill compactos, formulários estreitos minimalistas em canvas branco e cards brancos de borda sutil com ícones circulares e badges de categoria.
- **O que NÃO absorvemos:** **NUNCA** adotar o verde-limão de baixo contraste do Wise nem o azul do Copilot como cor primária; **NUNCA** importar features fora de `docs/SPEC.md` (login social, verificação de e-mail, Open Finance, orçamento, metas ou multi-moeda).

### 1.1 Mapa de Referências Acopladas (`docs/references/`) — MVP vs. V2

| Referência Acoplada | Uso Estrutural no Finora | Escopo |
| :--- | :--- | :--- |
| [`wise-web-home.png`](./references/wise-web-home.png) | Sidebar fixa à esquerda no desktop com links em pílula suave, área de usuário discreta no topo direito, saldo em tipografia aberta no canvas + ações rápidas em pílulas compactas e grade limpa de cards. | **MVP (agora)** |
| [`wise-web-create-account.png`](./references/wise-web-create-account.png) | Canvas branco minimalista em `/login` e `/register`, marca no topo, formulário estreito centralizado, inputs arredondados com borda limpa e CTA principal em pílula de largura total. | **MVP (agora)** |
| [`copilot-mobile-home.png`](./references/copilot-mobile-home.png) | Navegação mobile em pílulas claras, cards brancos com borda sutil, itens de gastos/transações com ícone circular à esquerda, badge/pill de categoria e valor monetário alinhado à direita. | **MVP (agora + T-13)** |
| [`copilot-web-landing.png`](./references/copilot-web-landing.png) e [`copilot-mobile-welcome.png`](./references/copilot-mobile-welcome.png) | Landing page pública (`/welcome`) com proposta de valor de alto impacto e entrada para login/cadastro. | **V2 (futuro)** |
| [`wise-ios-onboarding.png`](./references/wise-ios-onboarding.png) | Carrossel de onboarding apresentando recursos do app antes do cadastro. | **V2 (futuro)** |
| [`wise-web-options.png`](./references/wise-web-options.png) | Seleção de perfil/modalidade em cards lado a lado durante onboarding guiado. | **V2 (futuro)** |
| [`wise-success-confirmation.png`](./references/wise-success-confirmation.png) | Telas fullscreen de confirmação de sucesso para marcos de conta/fluxo. | **V2 (futuro)** |

### 1.2 Recorte Estrito ao Escopo MVP (`docs/SPEC.md`)
Em `T-09` a `T-13`, o frontend implementa **exclusivamente as 4 telas/fluxos do MVP**:
1. **Autenticação (`/login` e `/register`)** — sem login social e sem verificação de e-mail.
2. **Painel Financeiro Mensal (`/`)** — saldo do mês, CTA `"Adicionar despesa"`, resumo de Receitas/Despesas e Gastos por categoria.
3. **Modal de Registrar/Editar Transação** — preservação de rascunho em `sessionStorage`, `Idempotency-Key` e cancelamento seguro.
4. **Histórico de Movimentações (`/transactions` — T-13)** — busca/filtros, listagem agrupada por data, edição e exclusão com confirmação.

### 1.3 Auditoria de Contraste Aplicada aos Tokens
Três cores originais do Figma apresentaram contraste abaixo de `4.5:1` sobre branco e foram calibradas **preservando exatamente o mesmo matiz** para conformidade estrita com **WCAG 2.2 AA**:

| Uso | Hex Original | Contraste Original | Token Fechado (AA) | Contraste Verificado |
| :--- | :--- | :--- | :--- | :--- |
| Texto secundário / rótulos | `#72837E` / `#8A9D99` | `3.99:1` / `2.85:1` (Falha AA) | `#4A635D` (`--color-text-secondary`) | **`6.49:1`** sobre `#FFFFFF` / **`6.28:1`** sobre `#F7FCFA` |
| Valor de despesa | `#F57579` | `2.73:1` (Falha AA) | `#B54747` (`--color-expense`) | **`5.31:1`** sobre `#FFFFFF` / **`4.78:1`** sobre `#FFF0EB` |
| Valor de receita | `#28B18B` | `< 3.5:1` (Falha AA) | `#087D68` (`--color-income`) | **`5.07:1`** sobre `#FFFFFF` / **`4.56:1`** sobre `#E5F7F0` |

> `#72837E` permanece válido como `--color-border-control` para bordas de inputs e controles interativos (`3.99:1` sobre `#FFFFFF` >= `3:1` exigido pela SC 1.4.11).

---

## 2. Tokens Fechados (CSS Variables + Tailwind v4 `@theme`)

> **Regra Inviolável (`standards/03-ui-ux-design.md` §3):** É **proibido** usar cores hexadecimais, tamanhos de fonte ou espaçamentos arbitrários (`bg-[#...]`, `text-[#...]`, `p-[13px]`) nos componentes React. Todo estilo deve referenciar exclusivamente os tokens abaixo.

```css
/* src/app/tokens.css — Fonte única de verdade (Tailwind v4) */
@import "tailwindcss";

@theme {
  /* === PALETA DE SUPERFÍCIES === */
  --color-bg: #f7fcfa;              /* Canvas principal da aplicação autenticada */
  --color-surface: #ffffff;         /* Sidebar, cards, modais, inputs e canvas de Auth */
  --color-surface-subtle: #e5f7f0;  /* Pílulas ativas/suaves, badges positivos, fundo ícone receita */
  --color-surface-danger: #fff0eb;  /* Fundo de ícone despesa, banners de erro */
  --color-surface-warning: #fff4e0; /* Banners de aviso / confirmação de descarte */

  /* === PALETA DE TEXTO === */
  --color-text-primary: #203c38;    /* Títulos, saldo principal, valores e corpo */
  --color-text-secondary: #4a635d;  /* Rótulos, datas, subtítulos (AA >= 6.2:1) */
  --color-text-on-primary: #ffffff; /* Texto sobre botões/pílulas primárias */
  --color-text-on-primary-muted: #e5f7f0; /* Rótulo secundário sobre superfícies primárias */

  /* === COR PRIMÁRIA (MARCA FINORA) === */
  --color-primary: #087d68;         /* Marca, link/ícone ativo, barra de progresso */
  --color-primary-strong: #176b5a;  /* Botão CTA primário default */
  --color-primary-hover: #115245;   /* Hover/Active do CTA primário */

  /* === ESTADOS SEMÂNTICOS (SEMPRE COM ÍCONE + TEXTO) === */
  --color-income: #087d68;          /* Receitas e sucesso */
  --color-expense: #b54747;         /* Despesas e erro de validação/rede */
  --color-expense-strong: #992e33;  /* Hover de botão destrutivo (Excluir) */
  --color-warning: #8a4b00;         /* Avisos e descarte de rascunho */

  /* === BORDAS E FOCO === */
  --color-border-subtle: #ddeee8;   /* Divisores, sidebar e bordas sutis de cards */
  --color-border-control: #72837e;  /* Borda de inputs/selects/botões secundários (>= 3:1 SC 1.4.11) */
  --color-focus-ring: #176b5a;      /* Outline :focus-visible (>= 3:1) */
  --color-backdrop: rgba(21, 63, 53, 0.56); /* Overlay de modais/diálogos */

  /* === TIPOGRAFIA (INTER) === */
  --font-sans: "Inter", system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;

  --text-display: 2.25rem;          /* 36px / line-height 1.15 — Saldo principal em destaque aberto */
  --text-display--line-height: 1.15;
  --text-h1: 1.5rem;                /* 24px / line-height 1.25 — Título de tela */
  --text-h1--line-height: 1.25;
  --text-h2: 1.125rem;              /* 18px / line-height 1.35 — Título de seção/modal */
  --text-h2--line-height: 1.35;
  --text-body: 1rem;                /* 16px / line-height 1.5 — Inputs e texto principal */
  --text-body--line-height: 1.5;
  --text-body-sm: 0.875rem;         /* 14px / line-height 1.45 — Labels, descrições, erros */
  --text-body-sm--line-height: 1.45;
  --text-caption: 0.75rem;          /* 12px / line-height 1.4 — Badges, metadados e nav mobile */
  --text-caption--line-height: 1.4;

  /* === ESCALA DE ESPAÇAMENTO (BASE 4px / 8px) === */
  --spacing-1: 0.25rem;  /* 4px */
  --spacing-2: 0.5rem;   /* 8px — Espaçamento mínimo entre alvos de toque */
  --spacing-3: 0.75rem;  /* 12px */
  --spacing-4: 1rem;     /* 16px — Padding interno padrão de inputs e itens compactos */
  --spacing-5: 1.25rem;  /* 20px — Padding de cards e margem lateral mobile */
  --spacing-6: 1.5rem;   /* 24px — Separação entre seções */
  --spacing-8: 2rem;     /* 32px — Respiro vertical desktop */

  /* === RAIOS DE BORDA === */
  --radius-sm: 0.5rem;   /* 8px — Pequenos chips auxiliares */
  --radius-md: 0.75rem;  /* 12px — Inputs e selects arredondados */
  --radius-lg: 0.875rem; /* 14px — Alertas e cards compactos */
  --radius-xl: 1.25rem;  /* 20px — Cards principais e modais */
  --radius-full: 9999px; /* Botões pill, links de navegação pill, badges e ícones circulares */
}
```

### 2.1 Regras Tipográficas Obrigatórias
- **Alinhamento numérico:** Todo valor monetário (`R$ 2.450,00`, `+ R$ 5.000,00`, `- R$ 80,00`) e percentual (`42,74%`) **deve** aplicar `tabular-nums` (`font-variant-numeric: tabular-nums`).
- **Tamanho mínimo de input mobile:** `16px` (`--text-body`) em todos os `<input>` e `<select>` para evitar zoom automático no iOS Safari e facilitar leitura.
- **Labels sempre visíveis:** Proibido substituir `<label>` por `placeholder`. O `<label>` fica sempre acima do campo, associado via `htmlFor`/`id`.

---

## 3. Matriz WCAG 2.2 Nível AA Verificável

### 3.1 Pares de Contraste Conferidos (SC 1.4.3 e SC 1.4.11)

| Par (Primeiro Plano / Fundo) | Tokens | Razão Calculada | Requisito WCAG 2.2 AA | Status |
| :--- | :--- | :--- | :--- | :--- |
| `#203C38` sobre `#FFFFFF` | `text-primary` / `surface` | **`11.90:1`** | `>= 4.5:1` (Texto normal / Saldo) | Aprovado |
| `#203C38` sobre `#F7FCFA` | `text-primary` / `bg` | **`11.48:1`** | `>= 4.5:1` (Texto normal / Saldo) | Aprovado |
| `#4A635D` sobre `#FFFFFF` | `text-secondary` / `surface` | **`6.49:1`** | `>= 4.5:1` (Texto normal) | Aprovado |
| `#4A635D` sobre `#F7FCFA` | `text-secondary` / `bg` | **`6.28:1`** | `>= 4.5:1` (Texto normal) | Aprovado |
| `#FFFFFF` sobre `#176B5A` | `text-on-primary` / `primary-strong` | **`6.39:1`** | `>= 4.5:1` (Botão CTA pill) | Aprovado |
| `#FFFFFF` sobre `#115245` | `text-on-primary` / `primary-hover` | **`9.06:1`** | `>= 4.5:1` (Botão Hover) | Aprovado |
| `#FFFFFF` sobre `#087D68` | `text-on-primary` / `primary` | **`5.07:1`** | `>= 4.5:1` (Pílula ativa forte) | Aprovado |
| `#087D68` sobre `#FFFFFF` | `income` / `surface` | **`5.07:1`** | `>= 4.5:1` (Valor Receita / Marca) | Aprovado |
| `#087D68` sobre `#E5F7F0` | `primary` / `surface-subtle` | **`4.56:1`** | `>= 4.5:1` (Nav pill ativa / Badge) | Aprovado |
| `#B54747` sobre `#FFFFFF` | `expense` / `surface` | **`5.31:1`** | `>= 4.5:1` (Valor Despesa / Erro) | Aprovado |
| `#B54747` sobre `#FFF0EB` | `expense` / `surface-danger` | **`4.78:1`** | `>= 4.5:1` (Banner Erro / Chip) | Aprovado |
| `#8A4B00` sobre `#FFF4E0` | `warning` / `surface-warning` | **`6.24:1`** | `>= 4.5:1` (Banner Aviso) | Aprovado |
| `#72837E` sobre `#FFFFFF` | `border-control` / `surface` | **`3.99:1`** | `>= 3.0:1` (Borda de input) | Aprovado |
| `#176B5A` sobre `#F7FCFA` | `focus-ring` / `bg` | **`6.16:1`** | `>= 3.0:1` (Anel de foco) | Aprovado |

### 3.2 Estados Semânticos sem Dependência Exclusiva de Cor (SC 1.4.1)

| Estado / Tipo | Cor (Token) | Símbolo / Ícone Obrigatório | Rótulo Textual / ARIA Obrigatório |
| :--- | :--- | :--- | :--- |
| **Receita (`INCOME`)** | `income` sobre `surface-subtle` | Sinal `+` no valor + ícone `ArrowDown` | Rótulo `"Receita"` e prefixo `+ R$ ...` |
| **Despesa (`EXPENSE`)** | `expense` sobre `surface-danger` | Sinal `-` no valor + ícone `ArrowUp` | Rótulo `"Despesa"` e prefixo `- R$ ...` |
| **Erro de campo** | `expense` + borda `2px` `expense` | Ícone `AlertCircle` (`aria-hidden="true"`) | Mensagem inline vinculada via `aria-describedby` + `aria-invalid="true"` |
| **Erro de rede / API** | `expense` sobre `surface-danger` | Ícone `AlertTriangle` | Mensagem acionável + botão `"Tentar novamente"` em `role="alert"` |
| **Sucesso** | `income` sobre `surface-subtle` | Ícone `CheckCircle2` | Banner com `role="status"` e `aria-live="polite"` (`"Despesa salva"`, `"Receita salva"`, `"Lançamento excluído"`) |
| **Aviso / Rascunho** | `warning` sobre `surface-warning` | Ícone `AlertTriangle` / `Info` | Texto explícito (`"Descartar o preenchimento?"`) |
| **Carregamento / Envio** | `primary-strong` com opacidade controlada | Spinner `aria-hidden="true"` | Texto explícito (`"Salvando..."`, `"Carregando..."`) + `aria-busy="true"` |

### 3.3 Ergonomia, Teclado, Foco e Redimensionamento
- **Alvos de toque (SC 2.5.8 + Material 3):** Todos os botões, links de navegação, pílulas de filtro, botões de editar/excluir e inputs devem ter **mínimo `48×48 dp`** (`min-h-12 min-w-12`) e espaçamento mínimo de **`8px` (`gap-2`)** entre alvos adjacentes.
- **Foco visível (SC 2.4.7 e SC 2.4.11):** Todo elemento interativo aplica `focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring` e `scroll-mt-20 scroll-mb-24`.
- **Ordem de tabulação e Focus Trap:** Em modais e diálogos (`role="dialog"` / `role="alertdialog"` com `aria-modal="true"`), foco entra ao abrir, permanece preso (*focus trap*) e retorna ao disparador ao fechar.
- **Redimensionamento até 200% (SC 1.4.4):** Unidades em `rem`, `flex-wrap`, `min-w-0` e `min-h-12` (sem alturas rígidas em texto/botões), garantindo zero corte ou rolagem horizontal em `320 CSS px`.

---

## 4. Arquitetura de Shell e Componentes Compartilhados (MVP)

### 4.1 `AppLayout` (`wise-web-home.png` + `copilot-mobile-home.png`)
- **Skip-link obrigatório:** `<a href="#main-content">Pular para o conteúdo principal</a>` visível no foco de teclado.
- **Desktop (`>= 768px` / `md:`):**
  - **Sidebar fixa à esquerda (`w-64`, `bg-surface`, `border-r border-border-subtle`):**
    - Marca **Finora** no topo (com selo visual minimalista em `bg-surface-subtle text-primary` + wordmark `Finora`).
    - `<nav aria-label="Navegação principal">` com links em formato **pill suave (`rounded-full`, `min-h-12`)**: `Início` (`/`) e `Movimentações` (`/transactions`).
    - Estado ativo: `bg-surface-subtle text-primary font-semibold`. Estado inativo: `text-text-secondary hover:bg-bg hover:text-text-primary`.
  - **Área principal à direita (`md:pl-64`, fundo `bg-bg`):**
    - `<header>` superior limpo e discreto com a saudação/usuário (`Olá, <Nome>` + avatar textual de iniciais `aria-hidden="true"`) e botão `Sair` discreto em pílula (`rounded-full min-h-12`) alinhados à direita.
    - `<main id="main-content">` centralizado (`max-w-4xl`) com respiro generoso (`px-8 py-8`).
- **Mobile (`< 768px`):**
  - `<header>` superior compacto (`bg-surface border-b border-border-subtle`) exibindo marca `Finora` à esquerda e área de usuário/`Sair` à direita.
  - `<nav aria-label="Navegação inferior">` fixa na base (`bg-surface border-t border-border-subtle`), grade de 2 colunas com links em formato **pill claro (`rounded-full min-h-12`)** para `Início` e `Movimentações`.

### 4.2 Anatomia de Componentes Compartilhados
- **`Button`:** Suporta formato padrão (`rounded-full` para CTAs e ações rápidas em pílula, mantendo `min-h-12 min-w-12` e todas as variantes `primary`, `secondary`, `danger`, `ghost`).
- **`Input` e `PasswordInput`:** Bordas limpas (`rounded-md` / `12px`), fundo `bg-surface`, `border-border-control`, `min-h-12`, texto `16px`, foco nítido e erro inline acessível.
- **`Alert`:** Superfícies semânticas suaves com ícone + texto + ação de recuperação quando aplicável.
- **`Dialog`:** Cantos suaves (`rounded-xl`), backdrop bloqueado por padrão para proteção de rascunho.

---

## 5. Especificação das 4 Telas e Fluxos do MVP (`T-09` a `T-13`)

### 5.1 Tela 1 — Autenticação: `/login` e `/register` (`wise-web-create-account.png`)
- **Canvas:** Fundo branco/neutro minimalista (`bg-surface`), zero ruído visual ou ilustrações pesadas.
- **Cabeçalho superior minimalista:** Barra limpa (`border-b border-border-subtle`) com a marca **Finora** no topo.
- **Conteúdo centralizado:** Container estreito (`max-w-md`, centralizado vertical e horizontalmente) sem card pesado em volta:
  - Título `<h1>` centralizado (`"Acesse sua conta"` no Login; `"Crie sua conta"` no Cadastro) e subtítulo objetivo (`"Organize suas finanças de um jeito simples e seguro."`).
  - Formulário limpo com espaçamento respirável (`space-y-5`), inputs arredondados (`rounded-md`, `border-border-control`, `min-h-12`) e `<label>` sempre visível acima de cada campo.
  - **CTA Principal:** Botão em formato **pill** de largura total (`rounded-full w-full min-h-12 bg-primary-strong text-text-on-primary`): `"Entrar"` / `"Criar conta"`.
  - **Ação Secundária:** Link textual limpo (`min-h-12`, `rounded-full`): `"Ainda não tem conta? Criar conta"` / `"Já tenho uma conta"`.
- **Escopo estrito:** **NÃO** incluir botões de login social (Google/Apple/Facebook) nem fluxo de verificação de e-mail.
- **Estados obrigatórios:** `loading` (`"Entrando..."` / `"Criando conta..."`, `aria-busy="true"`), erro inline por campo (`aria-invalid="true"` + `aria-describedby` preservando dados) e banner `role="alert"` em erros de API (`401`, `409`, `429`, rede com `"Tentar novamente"`).

---

### 5.2 Tela 2 — Painel Financeiro Mensal: `/` (`wise-web-home.png` + `copilot-mobile-home.png`)
- **Hierarquia Limpa (sem bloco verde gigante de saldo):**
  1. **Cabeçalho do Painel:** Título `<h1>` (`"Painel financeiro"`) + pill discreto de mês de referência (`"Abril de 2026"` em `rounded-full border border-border-subtle bg-surface px-3.5 py-1.5 text-body-sm font-medium text-text-secondary`).
  2. **Bloco Hero de Saldo (aberto sobre o canvas / superfície limpa):**
     - Rótulo `"Saldo do mês"` (`text-body-sm font-medium text-text-secondary`).
     - Valor principal em tipografia de destaque (`text-display font-bold tracking-tight tabular-nums text-text-primary`, com sinal `-` explícito quando negativo).
     - **Ação Rápida em Pill Compacto:** Botão **`"+ Adicionar despesa"`** em formato **pill** (`rounded-full min-h-12`, compacto no desktop `sm:w-auto` e confortável no mobile `w-full sm:w-auto`), acionando o modal com `EXPENSE` pré-selecionado (`RNF-05` — até 3 interações).
  3. **Grade Responsiva de Resumo (`grid-cols-1 gap-4 sm:grid-cols-2`):**
     - **Card Receitas:** Card branco (`rounded-xl border border-border-subtle bg-surface p-5`), ícone circular `ArrowDown` (`h-10 w-10 rounded-full bg-surface-subtle text-income`), rótulo `"Receitas"`, valor `+ R$ 3.200,00` (`text-h1 font-bold tabular-nums text-income`).
     - **Card Despesas:** Card branco (`rounded-xl border border-border-subtle bg-surface p-5`), ícone circular `ArrowUp` (`h-10 w-10 rounded-full bg-surface-danger text-expense`), rótulo `"Despesas"`, valor `- R$ 1.450,50` (`text-h1 font-bold tabular-nums text-expense`).
  4. **Seção `"Gastos por categoria"` (`CategorySummaryList`):**
     - Card/lista branca com borda sutil (`rounded-xl border border-border-subtle bg-surface`): cada item exibe ícone circular da categoria à esquerda (`bg-surface-danger text-expense`), nome da categoria em destaque, badge/pill suave de percentual (`rounded-full bg-surface-subtle px-2.5 py-0.5 text-caption font-semibold text-primary tabular-nums`, ex.: `(42,74%)`), valor em BRL (`tabular-nums`) alinhado à direita e barra de progresso limpa (`role="progressbar"`, `h-2 rounded-full bg-surface-subtle` com preenchimento `bg-primary`).
- **Estados obrigatórios:** `loading` (skeletons com `aria-busy="true"` e `aria-label="Carregando painel financeiro"`), `empty` (`"Você ainda não registrou movimentações neste mês."` + botão pill `"Adicionar despesa"`), `error` (`role="alert"` + `"Tentar novamente"`) e `success` (anúncio `role="status"` `"Despesa salva"` / `"Receita salva"`).

---

### 5.3 Tela 3 — Modal de Registrar / Editar Transação (`T-12`)
- **Container:** `<div role="dialog" aria-modal="true" aria-labelledby="...">` sobre `--color-backdrop`, `rounded-xl bg-surface p-5 max-w-md w-full`.
- **Proteção contra perda de dados (inalterada):** Clique no backdrop nunca fecha nem limpa o formulário; `Escape`/`Cancelar`/`Fechar` com formulário sujo abre `role="alertdialog"` (`"Descartar o preenchimento?"`); rascunho automático em `sessionStorage`.
- **Campos enxutos:** Tipo (`Despesa (-)` / `Receita (+)` em `role="radiogroup"`), `Valor (R$)`, `Categoria`, `Data` (sem datas futuras) e `Descrição (opcional)`.
- **Estados:** `"Salvando..."` (`< 100 ms`, `disabled`, `aria-busy="true"`, `Idempotency-Key`), validação inline preservando dados, recuperação em falha de rede (`"Tentar novamente"`, `"Revisar dados"`, `"Cancelar"`) e sucesso via `aria-live="polite"`.

---

### 5.4 Tela 4 — Diretriz para a Futura `T-13`: Histórico de Movimentações (`/transactions`)
*Referência estrutural: `copilot-mobile-home.png` + `wise-web-home.png`. Escopo de implementação reservado para a tarefa `T-13`.*

- **Cabeçalho:** Título `<h1>` `"Movimentações"` + botão pill compacto `"+ Adicionar despesa"` (`min-h-12 rounded-full`).
- **Barra de Busca e Filtros no Topo:**
  - Campo de busca textual acessível (`<label>` visível ou associado) + linha de **chips/pills de filtro (`rounded-full min-h-12`)** para tipo (`Todas`, `Receitas (+)`, `Despesas (-)`):
    - Pill ativa: `bg-primary text-text-on-primary`.
    - Pill inativa: `bg-surface border border-border-subtle text-text-secondary hover:bg-surface-subtle hover:text-primary`.
  - Filtros complementares em linha responsiva: `De` (`type="date"`), `Até` (`type="date"`) e `Categoria` (`<select>` com `"Todas as categorias"`), todos `min-h-12` com `<label>` visível e validação inline se `De > Até`.
- **Lista Agrupada por Data (estilo Copilot/Wise):**
  - Agrupamento visual por dia (`"Hoje"`, `"Ontem"` ou data formatada `dd/MM/yyyy` em subtítulo discreto `text-body-sm font-semibold text-text-secondary`), mantendo ordenação fixa `occurred_at DESC, created_at DESC`.
  - Cada grupo em card branco (`rounded-xl border border-border-subtle bg-surface divide-y divide-border-subtle`):
    - **Esquerda:** ícone circular da categoria (`bg-surface-danger text-expense` para despesa; `bg-surface-subtle text-income` para receita) + título (descrição ou nome da categoria) + **badge/pill de categoria** (`rounded-full bg-surface-subtle px-2.5 py-0.5 text-caption font-semibold text-primary`).
    - **Direita:** valor em BRL (`tabular-nums`) com sinal explícito (`- R$ 80,00` em `text-expense` ou `+ R$ 5.000,00` em `text-income`) + rótulo `sr-only` (`"Despesa"` / `"Receita"`).
    - **Ações acessíveis por item (`gap-2`, cada botão `min-h-12 min-w-12 rounded-full`):** `Editar` (`aria-label="Editar lançamento ..."`) e `Excluir` (`aria-label="Excluir lançamento ..."`).
- **Paginação e Exclusão Segura:** Controles pill `"Anterior"` / `"Próxima"` (`min-h-12`) + `"Página X de Y"`; exclusão sempre via `role="alertdialog"` (`"Excluir lançamento?"`) com `"Cancelar"` (foco inicial) e `"Excluir"` (`variant="danger"`).
- **Estados obrigatórios:** `loading` (skeletons `aria-busy="true"`), `empty` (`"Nenhuma movimentação encontrada para os filtros selecionados."` + `"Limpar filtros"` / `"Adicionar despesa"`) e `error` (`role="alert"` + `"Tentar novamente"`).

---

## 6. Visão Futura — Roadmap Visual V2 (NÃO Implementar no MVP)

> **Atenção:** Os itens abaixo são documentação de direção visual para ciclos pós-MVP (**V2**). **Não devem ser criados no código, rotas ou testes durante o MVP.**

1. **Landing Page Pública (`/welcome`):**
   - *Referência:* [`copilot-web-landing.png`](./references/copilot-web-landing.png) e [`copilot-mobile-welcome.png`](./references/copilot-mobile-welcome.png).
   - *Direção Finora:* Hero de alto impacto em tipografia bold sobre canvas escuro verde-floresta profundo (`#102420`) ou claro minimalista, com pills ilustrativos de categorias financeiras do Finora, CTA pill `"Começar agora"` e link `"Entrar"`.
2. **Carrossel de Onboarding Mobile:**
   - *Referência:* [`wise-ios-onboarding.png`](./references/wise-ios-onboarding.png).
   - *Direção Finora:* Barra de progresso segmentada no topo, ilustração limpa de benefícios (registro rápido, visão mensal clara, privacidade), headline curta e CTA pill `"Começar"`.
3. **Seleção de Perfil em Cards Lado a Lado:**
   - *Referência:* [`wise-web-options.png`](./references/wise-web-options.png).
   - *Direção Finora:* Stepper superior discreto e 2 cards clicáveis lado a lado (`Controle pessoal` / `Família ou compartilhado`) com foco visível e confirmação em pílula.
4. **Telas Fullscreen de Confirmação de Sucesso:**
   - *Referência:* [`wise-success-confirmation.png`](./references/wise-success-confirmation.png).
   - *Direção Finora:* Superfície imersiva em verde-floresta institucional (`#115245`) com ícone de sucesso de alto contraste, mensagem curta e CTA pill `"Continuar"` para marcos de conta (ex.: conclusão de onboarding).

---

## 7. Checklist Anti-AI Slop (Verificação Obrigatória no `code-reviewer`)

- [ ] **Zero gradientes decorativos / roxos / neon / glassmorphism:** Apenas superfícies sólidas dos tokens (`#F7FCFA`, `#FFFFFF`, `#087D68`, `#176B5A`, `#E5F7F0`, `#FFF0EB`).
- [ ] **Zero verde-limão Wise ou azul Copilot:** Identidade 100% teal/verde-menta do Finora com contraste `>= 4.5:1`.
- [ ] **Zero valores hardcoded fora de `tokens.css`:** Nenhuma classe arbitrária de cor (`bg-[#...]`, `text-[#...]`) ou espaçamento arbitrário (`p-[13px]`).
- [ ] **Zero gráficos densos ou KPIs decorativos no Painel:** Saldo em tipografia limpa + 2 cards resumo (Receitas/Despesas) + lista textual de categorias com barra simples.
- [ ] **Zero copy genérica ou em inglês:** Apenas microcopy direta em português definida neste documento e em `docs/SPEC.md` §8.7.
- [ ] **Zero `<label>` substituído por `placeholder`:** Todo campo possui `<label>` visível vinculado por `htmlFor`/`id`.
- [ ] **Zero rotas/botões fora de `docs/SPEC.md`:** Nenhum botão de login social, verificação de e-mail, Open Finance, orçamento ou telas V2 no código do MVP.
- [ ] **Zero estado baseado apenas em cor:** Todo valor financeiro e alerta combina cor + ícone/símbolo (`+`/`-`) + rótulo textual.
- [ ] **Auditoria automatizada limpa:** `vitest-axe` retorna **0 violações** nos testes de Login/Cadastro, AppLayout, Painel, Modal de Transação e Histórico.
