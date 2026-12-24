# DESIGN — Finora (Sistema de Design, Tokens e Especificação UI/UX do MVP)

> **Agente:** `ui-ux-designer` | **Versão:** 1.0.0 | **Status:** Aguardando aprovação  
> **Fontes:** Protótipo Figma *Protótipo Aplicação Finora* (`fileKey: AcF7j2u5560hlFZE5RwIub`, frames `2:8770`, `2:8954`, `2:8539`, `21:2`, `21:15`, `71:112`), `docs/SPEC.md`, `docs/TASKS.md`, `standards/03-ui-ux-design.md`, `standards/stacks/stack-frontend.md`.

---

## 1. Diretriz Visual e Alinhamento com o Escopo do MVP

O protótipo do **Finora** no Figma adota uma estética **mobile-first (`390px`), limpa e de baixa carga cognitiva**, baseada em fundo verde-menta muito suave (`#F7FCFA`), cartões brancos planos (`#FFFFFF`), tipografia **Inter** em verde-floresta profundo (`#203C38`) e verde-esmeralda institucional (`#087D68` / `#176B5A`) para foco na ação primária.

### 1.1 Recorte Figma -> MVP (`docs/SPEC.md`)
O protótipo completo no Figma contém telas de ciclos futuros que pertencem explicitamente a **`Won't Have`** no MVP (`Orçamento mensal`, `Metas`, `Planejamento`, `Receitas e despesas fixas`, `Conectar contas / Open Finance / Nubank` e `Perfil e configurações`).  
Em `T-09` a `T-13`, o `developer` deve implementar **exclusivamente as 4 telas/fluxos do MVP** mantendo a identidade visual exata do protótipo:
- **Navegação principal mobile-first:** barra inferior fixa com 2 destinos ativos (`Início` e `Movimentações`) + botão acessível `Sair` no cabeçalho superior (zero abas mortas ou placeholders de features futuras).
- **Desktop (`>= 768px`):** container centralizado (`max-w-3xl` / `768px`) com navegação superior equivalente, mantendo os mesmos tokens, hierarquia e alvos de toque.

### 1.2 Auditoria de Contraste Aplicada aos Tokens do Figma
Durante a extração direta via Figma MCP, três cores do protótipo apresentaram contraste abaixo de `4.5:1` sobre branco e foram ajustadas **preservando exatamente o mesmo matiz** para conformidade estrita com **WCAG 2.2 AA**:

| Uso no Protótipo Figma | Hex Original (Figma) | Contraste Original | Token Fechado (AA) | Contraste Verificado |
| :--- | :--- | :--- | :--- | :--- |
| Texto secundário / rótulos | `#72837E` / `#8A9D99` | `3.99:1` / `2.85:1` (Falha AA texto) | `#4A635D` (`--color-text-secondary`) | **`6.49:1`** sobre `#FFFFFF` / **`6.28:1`** sobre `#F7FCFA` |
| Valor de despesa | `#F57579` | `2.73:1` (Falha AA texto) | `#B54747` *(já usado na tela `71:112` do Figma)* | **`5.31:1`** sobre `#FFFFFF` / **`4.78:1`** sobre `#FFF0EB` |
| Valor de receita | `#28B18B` | `< 3.5:1` (Falha AA texto) | `#087D68` *(cor primária do próprio Figma)* | **`5.07:1`** sobre `#FFFFFF` / **`4.56:1`** sobre `#E5F7F0` |

> `#72837E` (do Figma) permanece válido e utilizado como `--color-border-control` para bordas de inputs e controles interativos (`3.99:1` sobre `#FFFFFF` >= `3:1` exigido pela SC 1.4.11).

---

## 2. Tokens Fechados (CSS Variables + Tailwind v4 `@theme`)

> **Regra Inviolável (`standards/03-ui-ux-design.md` §3):** É **proibido** usar cores hexadecimais, tamanhos de fonte ou espaçamentos arbitrários (`bg-[#...]`, `text-[#...]`, `p-[13px]`) nos componentes React. Todo estilo deve referenciar exclusivamente os tokens abaixo.

```css
/* src/app/tokens.css — Fonte única de verdade (Tailwind v4) */
@import "tailwindcss";

@theme {
  /* === PALETA DE SUPERFÍCIES === */
  --color-bg: #f7fcfa;              /* Canvas da aplicação (Figma Dashboard/Histórico) */
  --color-surface: #ffffff;         /* Cards, modais, inputs */
  --color-surface-subtle: #e5f7f0;  /* Pílulas inativas, chips positivos, fundo de ícone receita */
  --color-surface-danger: #fff0eb;  /* Fundo de ícone despesa, banners de erro */
  --color-surface-warning: #fff4e0; /* Banners de aviso / confirmação de descarte */

  /* === PALETA DE TEXTO === */
  --color-text-primary: #203c38;    /* Títulos, valores e corpo principal (Figma) */
  --color-text-secondary: #4a635d;  /* Rótulos, datas, subtítulos (ajustado AA) */
  --color-text-on-primary: #ffffff; /* Texto sobre botões/card primário */
  --color-text-on-primary-muted: #e5f7f0; /* Rótulo secundário sobre card de saldo */

  /* === COR PRIMÁRIA (MARCA FINORA) === */
  --color-primary: #087d68;         /* Card de saldo, pílula ativa, link/ícone ativo (Figma) */
  --color-primary-strong: #176b5a;  /* Botão CTA primário default (Figma Auth/Forms) */
  --color-primary-hover: #115245;   /* Hover/Active do CTA primário */

  /* === ESTADOS SEMÂNTICOS (SEMPRE COM ÍCONE + TEXTO) === */
  --color-income: #087d68;          /* Receitas e sucesso (Figma) */
  --color-expense: #b54747;         /* Despesas e erro de validação/rede (Figma 71:112) */
  --color-expense-strong: #992e33;  /* Hover de botão destrutivo (Excluir) */
  --color-warning: #8a4b00;         /* Avisos e descarte de rascunho */

  /* === BORDAS E FOCO === */
  --color-border-subtle: #ddeee8;   /* Divisores e bordas decorativas de cards (Figma) */
  --color-border-control: #72837e;  /* Borda de inputs/selects/checkbox (>= 3:1 SC 1.4.11) */
  --color-focus-ring: #176b5a;      /* Outline :focus-visible (>= 3:1) */
  --color-backdrop: rgba(21, 63, 53, 0.56); /* Overlay de modais/diálogos */

  /* === TIPOGRAFIA (INTER) === */
  --font-sans: "Inter", system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;

  --text-display: 1.75rem;          /* 28px / line-height 1.2 — Saldo principal */
  --text-h1: 1.5rem;                /* 24px / line-height 1.25 — Título de tela */
  --text-h2: 1.125rem;              /* 18px / line-height 1.35 — Título de seção/modal */
  --text-body: 1rem;                /* 16px / line-height 1.5 — Inputs e texto principal */
  --text-body-sm: 0.875rem;         /* 14px / line-height 1.45 — Labels, descrições, erros */
  --text-caption: 0.75rem;          /* 12px / line-height 1.4 — Metadados e nav inferior */

  /* === ESCALA DE ESPAÇAMENTO (BASE 4px / 8px) === */
  --spacing-1: 0.25rem;  /* 4px */
  --spacing-2: 0.5rem;   /* 8px — Espaçamento mínimo entre alvos de toque */
  --spacing-3: 0.75rem;  /* 12px */
  --spacing-4: 1rem;     /* 16px — Padding interno padrão de cards/inputs */
  --spacing-5: 1.25rem;  /* 20px — Margem lateral mobile */
  --spacing-6: 1.5rem;   /* 24px — Separação entre seções */
  --spacing-8: 2rem;     /* 32px */

  /* === RAIOS DE BORDA (EXTRAÍDOS DO FIGMA) === */
  --radius-sm: 0.5rem;   /* 8px — Badges, chips pequenos */
  --radius-md: 0.75rem;  /* 12px — Inputs e botões secundários (Figma 21:2) */
  --radius-lg: 0.875rem; /* 14px — Botões primários e cards de lista (Figma 71:112) */
  --radius-xl: 1.25rem;  /* 20px — Card de saldo e modais (Figma Dashboard) */
  --radius-full: 9999px; /* Pílulas de filtro e ícones circulares */
}
```

### 2.1 Regras Tipográficas Obrigatórias
- **Alinhamento numérico:** Todo valor monetário (`R$ 2.450,00`, `+ R$ 5.000,00`, `- R$ 80,00`) e percentual (`42,74%`) **deve** aplicar `tabular-nums` (`font-variant-numeric: tabular-nums`).
- **Tamanho mínimo de input mobile:** `16px` (`--text-body`) em todos os `<input>` e `<select>` para evitar zoom automático no iOS Safari e facilitar leitura.
- **Labels sempre visíveis:** Proibido substituir `<label>` por `placeholder`. O `<label>` fica sempre acima (ou no topo interno com associação `htmlFor`/`id`) do campo.

---

## 3. Matriz WCAG 2.2 Nível AA Verificável

### 3.1 Pares de Contraste Conferidos (SC 1.4.3 e SC 1.4.11)

| Par (Primeiro Plano / Fundo) | Tokens | Razão Calculada | Requisito WCAG 2.2 AA | Status |
| :--- | :--- | :--- | :--- | :--- |
| `#203C38` sobre `#FFFFFF` | `text-primary` / `surface` | **`11.90:1`** | `>= 4.5:1` (Texto normal) | Aprovado |
| `#203C38` sobre `#F7FCFA` | `text-primary` / `bg` | **`11.48:1`** | `>= 4.5:1` (Texto normal) | Aprovado |
| `#4A635D` sobre `#FFFFFF` | `text-secondary` / `surface` | **`6.49:1`** | `>= 4.5:1` (Texto normal) | Aprovado |
| `#4A635D` sobre `#F7FCFA` | `text-secondary` / `bg` | **`6.28:1`** | `>= 4.5:1` (Texto normal) | Aprovado |
| `#FFFFFF` sobre `#176B5A` | `text-on-primary` / `primary-strong` | **`6.39:1`** | `>= 4.5:1` (Botão CTA) | Aprovado |
| `#FFFFFF` sobre `#115245` | `text-on-primary` / `primary-hover` | **`9.06:1`** | `>= 4.5:1` (Botão Hover) | Aprovado |
| `#FFFFFF` sobre `#087D68` | `text-on-primary` / `primary` | **`5.07:1`** | `>= 4.5:1` (Card Saldo / Pílula) | Aprovado |
| `#E5F7F0` sobre `#087D68` | `text-on-primary-muted` / `primary` | **`4.56:1`** | `>= 4.5:1` (Rótulo no Card Saldo) | Aprovado |
| `#087D68` sobre `#FFFFFF` | `income` / `surface` | **`5.07:1`** | `>= 4.5:1` (Valor Receita) | Aprovado |
| `#087D68` sobre `#E5F7F0` | `income` / `surface-subtle` | **`4.56:1`** | `>= 4.5:1` (Badge/Pílula Receita) | Aprovado |
| `#B54747` sobre `#FFFFFF` | `expense` / `surface` | **`5.31:1`** | `>= 4.5:1` (Valor Despesa / Erro) | Aprovado |
| `#B54747` sobre `#FFF0EB` | `expense` / `surface-danger` | **`4.78:1`** | `>= 4.5:1` (Banner Erro / Chip) | Aprovado |
| `#8A4B00` sobre `#FFF4E0` | `warning` / `surface-warning` | **`6.24:1`** | `>= 4.5:1` (Banner Aviso) | Aprovado |
| `#72837E` sobre `#FFFFFF` | `border-control` / `surface` | **`3.99:1`** | `>= 3.0:1` (Borda de input) | Aprovado |
| `#176B5A` sobre `#F7FCFA` | `focus-ring` / `bg` | **`6.16:1`** | `>= 3.0:1` (Anel de foco) | Aprovado |

### 3.2 Estados Semânticos sem Dependência Exclusiva de Cor (SC 1.4.1)

| Estado / Tipo | Cor (Token) | Símbolo / Ícone Obrigatório | Rótulo Textual / ARIA Obrigatório |
| :--- | :--- | :--- | :--- |
| **Receita (`INCOME`)** | `income` sobre `surface-subtle` | Sinal `+` no valor + ícone seta para baixo/entrada (`ArrowDown`) | Rótulo `"Receita"` (visível no card/filtro e prefixo `+ R$ ...`) |
| **Despesa (`EXPENSE`)** | `expense` sobre `surface-danger` | Sinal `-` no valor + ícone seta para cima/saída (`ArrowUp`) | Rótulo `"Despesa"` (visível no card/filtro e prefixo `- R$ ...`) |
| **Erro de campo** | `expense` + borda `2px` `expense` | Ícone `AlertCircle` (`aria-hidden="true"`) | Mensagem inline específica vinculada via `aria-describedby` + `aria-invalid="true"` |
| **Erro de rede / API** | `expense` sobre `surface-danger` | Ícone `AlertTriangle` | Mensagem acionável + botão `"Tentar novamente"` em `role="alert"` |
| **Sucesso** | `income` sobre `surface-subtle` | Ícone `CheckCircle` | Toast/banner com `role="status"` e `aria-live="polite"` (`"Despesa salva"`, `"Receita salva"`, `"Lançamento excluído"`) |
| **Aviso / Rascunho** | `warning` sobre `surface-warning` | Ícone `Info` / `AlertTriangle` | Texto explícito (`"Descartar o preenchimento?"`) |
| **Carregamento / Envio** | `primary-strong` com opacidade controlada | Spinner `aria-hidden="true"` | Texto explícito (`"Salvando..."`, `"Carregando..."`) + `aria-busy="true"` |

### 3.3 Ergonomia, Teclado, Foco e Redimensionamento
- **Alvos de toque (SC 2.5.8 + Material 3):** Todos os botões primários, secundários, links de navegação, pílulas de filtro, botões de editar/excluir e controles de formulário devem ter **mínimo `48×48 dp`** (`min-h-12 min-w-12` no Tailwind) e espaçamento mínimo de **`8px` (`gap-2`)** entre alvos adjacentes.
- **Foco visível (SC 2.4.7 e SC 2.4.11):** Todo elemento interativo deve aplicar `focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[var(--color-focus-ring)]`. Elementos focáveis abaixo de cabeçalhos ou barras fixas devem usar `scroll-mt-20 scroll-mb-24` para o foco nunca ficar encoberto.
- **Ordem de tabulação e Focus Trap:** Ordem lógica de cima para baixo, esquerda para direita. Em modais e diálogos (`role="dialog" aria-modal="true"`), o foco é movido para o título ou primeiro campo ao abrir, fica preso (*focus trap*) enquanto aberto e retorna ao elemento disparador ao fechar.
- **Redimensionamento até 200% (SC 1.4.4):** Layouts usam `rem`, `flex-wrap` e containers fluidos (`min-w-0`), sem alturas fixas em textos/botões (`min-h-12` em vez de `h-12`), garantindo zero corte ou rolagem horizontal em `320 CSS px` com zoom de texto em 200%.

---

## 4. Especificação das 4 Telas e Fluxos do MVP (`T-09` a `T-13`)

### 4.1 Tela 1 — Autenticação: Login e Cadastro (`T-10`)
*Referência Figma: `21:2` (13 Entrar na conta) e `2:8539` (Criação de conta).*

- **Estrutura:** Container centralizado (`max-w-md`), fundo `--color-bg`, logo textual/marca **Finora**, título `<h1>` claro (`"Acesse sua conta"` no Login; `"Crie sua conta"` no Cadastro) e subtítulo curto (`"Organize suas finanças de um jeito simples e seguro."`).
- **Campos (cards brancos `rounded-md`, borda `border-[var(--color-border-control)]`, `min-h-12`):**
  - **Login:** `E-mail` (`type="email"`, `autoComplete="email"`) e `Senha` (`type="password"`, `autoComplete="current-password"`, botão `Mostrar/Ocultar senha` `>= 48x48 dp` com `aria-label`).
  - **Cadastro:** `Nome completo` (`autoComplete="name"`), `E-mail` (`autoComplete="email"`), `Senha` (`autoComplete="new-password"`, texto auxiliar visível: `"Mínimo de 8 caracteres, com letra e número."`).
- **Ação Primária (única — Lei de Hick-Hyman):** Botão largura total `min-h-12 rounded-lg bg-[var(--color-primary-strong)] text-white`: `"Entrar"` (ou `"Criar conta"`).
- **Ação Secundária:** Link textual com área `min-h-12`: `"Ainda não tem conta? Criar conta"` / `"Já tenho uma conta"`.
- **Estados Obrigatórios:**
  - `loading`: Botão desabilitado (`disabled`, `aria-busy="true"`) com texto `"Entrando..."` / `"Criando conta..."`.
  - `error` (validação inline): Erro por campo vinculado via `aria-invalid="true"` + `aria-describedby`, preservando 100% dos campos digitados.
  - `error` (API `401` / `409` / rede): Banner `role="alert"` acima do botão (`"E-mail ou senha inválidos."` no login; `"Este e-mail já está cadastrado."` no `409`; erro de conexão com botão `"Tentar novamente"`), preservando o e-mail digitado.

---

### 4.2 Tela 2 — Painel Financeiro Mensal (`T-11`)
*Referência Figma: `2:8770` (Dashboard — recortado estritamente ao escopo MVP).*

- **Hierarquia Acima da Dobra (máx. 2 blocos KPI no mobile, zero gráficos densos):**
  1. **Cabeçalho:** Saudação simples (`"Olá, <Nome>"`), mês de referência visível (`"Abril de 2026"`) e botão `"Sair"` (`min-h-12`, ícone `LogOut` + texto `"Sair"`).
  2. **Card de Saldo Principal (`rounded-xl bg-[var(--color-primary)] text-white p-5`):**
     - Rótulo `"Saldo do mês"` (`--color-text-on-primary-muted`).
     - Valor principal em `--text-display font-bold tabular-nums` (ex.: `R$ 1.749,50`, exibindo sinal `-` explícito se negativo).
     - **CTA Primário único em destaque logo abaixo do saldo (ou fixo acessível):** botão largura total `min-h-12 rounded-lg bg-[var(--color-primary-strong)] text-white`: **`"+ Adicionar despesa"`** (aciona o modal com `EXPENSE` pré-selecionado, atendendo `RNF-05` — registro em até 3 interações).
  3. **Dupla de Cards Resumo (`grid-cols-2 gap-3`):**
     - **Receitas:** fundo `--color-surface`, ícone `ArrowDown` em badge `--color-surface-subtle`, rótulo `"Receitas"`, valor `+ R$ 3.200,00` (`--color-income`, `tabular-nums`).
     - **Despesas:** fundo `--color-surface`, ícone `ArrowUp` em badge `--color-surface-danger`, rótulo `"Despesas"`, valor `- R$ 1.450,50` (`--color-expense`, `tabular-nums`).
  4. **Seção `"Gastos por categoria"`:**
     - Lista textual limpa (sem gráfico pizza/denso): cada linha exibe ícone da categoria + nome + valor + percentual textual (ex.: `"Alimentação — R$ 620,00 (42,74%)"`), acompanhada de barra de progresso simples (`role="progressbar"`, `aria-valuenow`, `aria-label`) apenas como reforço visual.
- **Estados Obrigatórios:**
  - `loading`: Skeletons acessíveis em container com `aria-busy="true"` e `aria-label="Carregando painel financeiro"`.
  - `empty` (sem movimentações no mês): Card claro com mensagem `"Você ainda não registrou movimentações neste mês."` + botão `"Adicionar despesa"`.
  - `error`: Banner `role="alert"` (`"Não foi possível carregar o painel."`) + botão `min-h-12` `"Tentar novamente"`.
  - `success`: Valores atualizados imediatamente após salvar, editar ou excluir qualquer transação.

---

### 4.3 Tela 3 — Modal de Registrar / Editar Despesa ou Receita (`T-12`)
*Referência Figma: `21:15` (14 Cadastrar previsão) + `71:112` (22 Falha de sincronização) + Fluxo Atividade 8 (`RF-06`, `RF-07`, `CA-07`, `CA-08`).*

- **Container:** `<div role="dialog" aria-modal="true" aria-labelledby="tx-modal-title">` sobre `--color-backdrop`, `rounded-xl bg-[var(--color-surface)] p-5 max-w-md w-full`.
- **Proteção contra Perda de Dados (Obrigatório):**
  - **Clique no backdrop:** **NÃO** fecha o modal e **NÃO** limpa os campos (em nenhum estado).
  - **Tecla `Escape` ou botão `"Cancelar"` / `"Fechar"`:**
    - Se formulário **limpo** (sem alteração do usuário): fecha imediatamente.
    - Se formulário **sujo** (rascunho com dados): abre diálogo de confirmação (`role="alertdialog"`) com título **`"Descartar o preenchimento?"`**, texto `"Os dados preenchidos serão perdidos."` e 2 botões `min-h-12`: `"Continuar preenchendo"` (primário/foco inicial) e `"Descartar"` (destrutivo — limpa rascunho no `sessionStorage` e fecha).
  - **Rascunho automático:** Persiste em `sessionStorage` a cada alteração; limpo somente em sucesso (`201`/`200`), descarte confirmado ou logout.
- **Campos do Formulário (enxuto — zero campos extras):**
  1. **Tipo (Segmented Control `role="radiogroup"`):** `Despesa (-)` (pré-selecionado ao clicar em `"Adicionar despesa"`) e `Receita (+)`, cada opção `min-h-12`, com símbolo `+`/`-` + rótulo textual. Ao alternar, recarrega/filtra as categorias compatíveis.
  2. **Valor (`R$`):** `<input inputMode="decimal" />`, `min-h-12`, texto `16px tabular-nums`, label `"Valor (R$)"`. Mensagem de erro exata (`SPEC §8.7`): `"Informe um valor maior que zero."`
  3. **Categoria:** `<select>` (ou combobox acessível), `min-h-12`, label `"Categoria"`. Mensagem de erro exata: `"Selecione uma categoria."`
  4. **Data:** `<input type="date" max={hojeLocal} />`, `min-h-12`, pré-preenchida com a data de hoje (`America/Sao_Paulo`), label `"Data"`. Mensagem de erro exata: `"Verifique a data informada."`
  5. **Descrição (opcional):** `<input type="text" maxLength={200} />`, `min-h-12`, label `"Descrição (opcional)"`. Mensagem de erro exata: `"A descrição deve ter no máximo 200 caracteres."`
- **Ações e Estados de Envio:**
  - **Botão Primário:** `"Salvar despesa"` / `"Salvar receita"` (ou `"Salvar alterações"` em edição), `min-h-12`.
  - **Estado `submitting` (`< 100 ms`):** Botão imediatamente desabilitado (`disabled`, `aria-busy="true"`) exibindo **`"Salvando..."`**; mantém a mesma `Idempotency-Key` (UUID v4) gerada para aquela intenção.
  - **Erro de validação (`400`/`422` ou Zod cliente):** Exibe erro inline sob cada campo inválido (`aria-invalid="true"`, `aria-describedby`), move o foco para o primeiro campo inválido e **mantém todos os demais campos intactos**.
  - **Falha de rede / `5xx`:** Preserva todos os dados preenchidos, exibe alerta `role="alert"` (`"Não foi possível salvar agora. Seus dados continuam preenchidos."`) com 3 ações claras `min-h-12`: **`"Tentar novamente"`** (reutiliza a mesma `Idempotency-Key`), **`"Revisar dados"`** (retorna foco ao formulário) e **`"Cancelar"`** (passa pela confirmação de descarte).
  - **Sucesso:** Limpa rascunho do `sessionStorage`, fecha o modal, anuncia via região `aria-live="polite"` **`"Despesa salva"`** (ou **`"Receita salva"`** / **`"Lançamento atualizado"`**) e revalida Painel + Histórico.

---

### 4.4 Tela 4 — Histórico de Movimentações (`T-13`)
*Referência Figma: `2:8954` (Histórico de movimentações — recortado ao escopo MVP, sem dados bancários/Open Finance).*

- **Cabeçalho:** Título `<h1>` `"Movimentações"` + botão compacto acessível `"+ Adicionar despesa"` (`min-h-12`).
- **Barra de Filtros (acessível, sem sobrecarga):**
  - **Pílulas de Tipo (`min-h-12`):** `Todas`, `Receitas (+)`, `Despesas (-)` (ativa: `bg-[var(--color-primary)] text-white`; inativa: `bg-[var(--color-surface-subtle)] text-[var(--color-primary)]`).
  - **Filtros de Período e Categoria:** `De` (`type="date"`), `Até` (`type="date"`) e `Categoria` (`<select>` com opção `"Todas as categorias"`), todos `min-h-12` com `<label>` visível e validação inline caso `De > Até`.
- **Lista de Transações (agrupada ou ordenada por `occurred_at DESC, created_at DESC`):**
  - Cada item em card `--color-surface rounded-lg border border-[var(--color-border-subtle)] p-4`:
    - Esquerda: ícone circular da categoria (`--color-surface-danger` para despesa / `--color-surface-subtle` para receita), nome da categoria (ou descrição + subtítulo com categoria e data formatada `dd/MM/yyyy`).
    - Direita: valor em `tabular-nums` com sinal explícito (`- R$ 80,00` em `--color-expense` ou `+ R$ 5.000,00` em `--color-income`) + rótulo de tipo para leitores de tela (`sr-only`: `"Despesa"` / `"Receita"`).
    - Ações por item (`gap-2`, cada botão `min-h-12 min-w-12`): **`Editar`** (`aria-label="Editar lançamento <descrição/categoria>"`) e **`Excluir`** (`aria-label="Excluir lançamento <descrição/categoria>"`).
- **Paginação:** Controles `"Anterior"` e `"Próxima"` (`min-h-12`) + indicador `"Página X de Y"`.
- **Confirmação de Exclusão (Obrigatório — `RF-10`):**
  - Ao acionar `Excluir`, abre `role="alertdialog"` com título **`"Excluir lançamento?"`**, resumo do item (categoria, data e valor) e 2 botões `min-h-12`: **`"Cancelar"`** (foco inicial) e **`"Excluir"`** (`bg-[var(--color-expense)] hover:bg-[var(--color-expense-strong)] text-white`).
  - Durante exclusão: botão exibe `"Excluindo..."` (`disabled`, `aria-busy="true"`).
  - Sucesso: anuncia **`"Lançamento excluído"`** (`aria-live="polite"`) e atualiza lista e Painel.
- **Estados Obrigatórios:**
  - `loading`: Lista de skeletons com `aria-busy="true"`.
  - `empty` (sem registros ou filtro sem resultado): Mensagem contextual (`"Nenhuma movimentação encontrada para os filtros selecionados."`) + ação `"Limpar filtros"` ou `"Adicionar despesa"`.
  - `error`: Banner `role="alert"` + botão `"Tentar novamente"`.

---

## 5. Checklist Anti-AI Slop (Verificação Obrigatória no `code-reviewer`)

- [ ] **Zero gradientes decorativos / roxos / neon / glassmorphism:** Apenas as superfícies sólidas dos tokens (`#F7FCFA`, `#FFFFFF`, `#087D68`, `#176B5A`, `#E5F7F0`, `#FFF0EB`).
- [ ] **Zero valores hardcoded fora de `tokens.css`:** Nenhuma classe arbitrária de cor (`bg-[#...]`, `text-[#...]`) ou espaçamento arbitrário (`p-[13px]`) nos componentes.
- [ ] **Zero gráficos densos ou KPIs decorativos no Painel:** Máximo de 1 card de saldo + 2 subcards (Receitas/Despesas) acima da dobra no mobile; resumo por categoria é textual com barra simples.
- [ ] **Zero copy genérica ou em inglês:** Proibido *"Lorem ipsum"*, *"Bem-vindo ao futuro das finanças"*, *"Submit"* ou *"Save"*. Usar exclusivamente microcopy direta em português definida na Seção 4 e em `docs/SPEC.md` §8.7.
- [ ] **Zero `<label>` substituído por `placeholder`:** Todo campo de formulário possui `<label>` visível vinculado por `htmlFor`/`id`.
- [ ] **Zero telas/abas mortas de `Won't Have`:** Nenhum link quebrado para *Planos*, *Metas*, *Orçamento* ou *Open Finance / Nubank*.
- [ ] **Zero estado baseado apenas em cor:** Todo valor financeiro e alerta combina cor + ícone/símbolo (`+`/`-`) + rótulo textual.
- [ ] **Auditoria automatizada limpa:** `vitest-axe` retorna **0 violações** nos testes de Login/Cadastro, Painel, Modal de Transação e Histórico.
