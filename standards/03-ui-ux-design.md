# Playbook 03 — UI/UX Design, Acessibilidade (WCAG 2.2) e Figma MCP

> **Agente:** `ui-ux-designer` | **Escrita permitida:** apenas `docs/` (`docs/DESIGN.md`).  
> **Teste do Sim/Não:** Toda regra abaixo deve ser verificável por inspeção de tokens, DOM/ARIA ou ferramentas automatizadas (Lighthouse / axe-core).

---

## 1. Acessibilidade Verificável (W3C WCAG 2.2 Nível AA + Ergonomia Móvel)

1. **Contraste mínimo (SC 1.4.3 e SC 1.4.11):**
   - Exija razão de contraste **`>= 4.5:1`** para texto normal (`< 18pt` ou `< 14pt` negrito).
   - Exija **`>= 3:1`** para texto grande (`>= 18pt` ou `>= 14pt` negrito), bordas de inputs, ícones informativos e gráficos.
2. **Zero dependência exclusiva de cor (SC 1.4.1):** Todo estado semântico ou financeiro (receita, despesa, alerta, erro, sucesso) **deve** combinar **cor + ícone/símbolo (`+`/`-`, ícone de alerta/check) + rótulo textual**. **Rejeite** indicadores diferenciados apenas por cor.
3. **Tamanho de alvo de toque (SC 2.5.8 + Material 3 + Apple HIG):**
   - Mínimo legal WCAG 2.2 AA: **`>= 24×24 CSS px`** (ou espaçamento equivalente sem sobreposição de área de 24px).
   - Padrão ergonômico mobile obrigatório para ações primárias, botões e controles de formulário: **`>= 48×48 dp`** (Material Design 3) / **`>= 44×44 pt`** (Apple HIG), com espaçamento mínimo de **`8px`** entre alvos adjacentes.
4. **Teclado e Foco Visível (SC 2.4.7 e SC 2.4.11):**
   - Toda ação executável por mouse/toque deve ser operável integralmente via teclado (`Tab`, `Shift+Tab`, `Enter`, `Space`, `Escape`) em ordem lógica do DOM.
   - O indicador de foco (`:focus-visible`) deve ter contraste `>= 3:1` e **nunca** ficar totalmente oculto por headers/footers fixos (use `scroll-margin-top` / `scroll-padding-top`).
5. **Redimensionamento de texto (SC 1.4.4):** A interface deve suportar zoom/redimensionamento de texto até **`200%`** sem corte de texto, sobreposição ou barra de rolagem horizontal em viewport de `320 CSS px`.
6. **Erros de formulário acessíveis (WAI-ARIA APG):**
   - Exiba mensagens de erro **inline**, específicas por campo, vinculadas via `aria-describedby` e marque o campo com `aria-invalid="true"`.
   - **Preservação obrigatória:** nunca limpe os dados digitados em caso de erro de validação/rede ou toque acidental fora de um modal.

---

## 2. Psicologia Cognitiva (IHC) e Proteção de Dados na UI

7. **Reduza carga de decisão (Lei de Hick-Hyman):** Exiba no máximo **1 ação primária** por tela/modal e restrinja formulários aos campos estritamente obrigatórios (mover campos opcionais para seção expansível *"Mais opções"*).
8. **Feedback explícito de estado assíncrono:** Toda mutação ou carregamento deve especificar 4 estados em `docs/DESIGN.md`: `loading` (ex.: botão com texto `Salvando...`), `empty` (com ação clara), `error` (mensagem acionável + botão `Tentar novamente`) e `success`.
9. **Proteção contra duplo clique:** Desabilite o botão de envio (`disabled` + `aria-busy="true"`) imediatamente no primeiro clique até a resposta da API.
10. **Proteção de rascunho em modais/formulários:** Se o formulário tiver alterações não salvas (*dirty state*), **bloqueie** o fechamento silencioso ao clicar no backdrop ou pressionar `Escape` e exiba confirmação explícita (`Descartar alterações?`).

---

## 3. Fluxo Obrigatório com Figma MCP (`docs/DESIGN.md`)

11. **Extraia tokens fechados via Figma Dev Mode / MCP Server:** Ao receber link/frame do Figma, leia **Figma Variables**, estilos locais e propriedades de **Auto Layout** para documentar em `docs/DESIGN.md`:
    - Paleta semântica (`--color-bg`, `--color-surface`, `--color-text`, `--color-primary`, `--color-danger`, `--color-success`).
    - Escala tipográfica (família, tamanhos, pesos, `line-height`).
    - Escala de espaçamento (múltiplos de `4px`/`8px`), `border-radius` e estados (`default`, `hover`, `focus`, `disabled`, `error`).
12. **Proíba valores hardcoded fora dos tokens:** Todo componente implementado deve referenciar exclusivamente os tokens de `docs/DESIGN.md` (mapeados no tema do Tailwind). **Rejeite** cores hexadecimais ou medidas arbitrárias (`bg-[#3a1f9c]`, `p-[13px]`) não declaradas nos tokens.
13. **Fallback objetivo sem Figma MCP:** Se o servidor MCP do Figma estiver indisponível, exija exportação manual dos tokens (JSON/CSS variables do Dev Mode ou tabela preenchida pelo usuário em `docs/DESIGN.md`) antes de liberar o `developer` — nunca "adivinhe" cores ou espaçamentos a partir de screenshots sem registrar os tokens.

---

## 4. Regras Anti-AI Slop (Bloqueio Visual)

- ❌ Gradientes roxos/neon genéricos, efeitos *glassmorphism* sem função ou sombras excessivas não previstas no Figma.
- ❌ Cards decorativos sem ação nem dado real, ou excesso de KPIs/gráficos na tela inicial (limite: **<= 4 KPIs** visíveis acima da dobra no desktop e **<= 2** no mobile).
- ❌ Textos *placeholder* genéricos (*"Lorem ipsum"*, *"Bem-vindo ao futuro das finanças"*, *"Gerencie tudo em um só lugar"*). Use microcopy direta em português real do domínio.
- ❌ Substituir `<label>` visível por atributo `placeholder` em campos de formulário.

---

## 5. Checklist de Saída do `ui-ux-designer`

- [ ] Escrita restrita exclusivamente a `docs/DESIGN.md`.
- [ ] Tokens fechados (cores, tipografia, espaçamentos, raios, estados) extraídos do Figma MCP ou fallback registrado.
- [ ] Contraste `>= 4.5:1` (texto) / `>= 3:1` (UI) e zero estado dependente apenas de cor verificados.
- [ ] Alvos de toque `>= 44×44 pt` / `48×48 dp` (mobile) e `>= 24×24 px` (WCAG 2.2) especificados.
- [ ] Estados `loading`, `empty`, `error` (com retry), bloqueio de duplo clique e proteção de rascunho documentados.
- [ ] Zero elementos de AI Slop e todos os erros de campo especificados com `aria-invalid` + `aria-describedby`.

---

## Referências

- W3C WCAG 2.2 (`https://www.w3.org/TR/WCAG22/`) & WAI-ARIA APG (`https://www.w3.org/WAI/ARIA/apg/`)
- Material Design 3 (`https://m3.material.io`) & Apple Human Interface Guidelines (`https://developer.apple.com/design/human-interface-guidelines/`)
- Figma Dev Mode & MCP Server (`https://developers.figma.com` / `https://help.figma.com`)
- `03_UI_UX_Design/UX e Usabilidade Aplicados em Mobile e Web - Autor (Caelum).pdf` & `Web Design Responsivo - Autor (Casa do Código).pdf`
