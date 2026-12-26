# EditalFoco — Fonte Única de Verdade (v5.1)

> **Documento oficial consolidado do repositório (`README.md`)**
> Este arquivo reúne, em um único lugar, o README, a especificação funcional (SPEC), a documentação técnica, o modelo de dados, o mapa completo do repositório, os resultados de testes, a matriz de rastreabilidade, os riscos/dívidas técnicas, o histórico de versões e o roadmap do projeto.
>
> - **Estado real verificado no código (`M0`, bugfixes de `PomodoroController`, `M1`, `M2`, `M3` e `M4` concluídas — parada obrigatória após `M4`):** **v5.1 + otimizações `P1`–`P7` concluídas (com correções de robustez da `P7`)** — Room **v6** (`idx_study_sessions_pending_summary` + `idx_review_tasks_unique_pending`, schema `6.json` inalterado em `a9b03351...`), backup JSON **v5** exclusivamente em **streaming**. Bugfixes de `PomodoroController.kt` validados (`PomodoroNaturalCompletionRegressionTest`, `4/4`), `M1` concluída (`PomodoroControllerTest`, `10/10`), `M2` concluída (`M2DaoCharacterizationTest`, `4/4`, 4 arquivos DAO), `M3` concluída (`StartSessionContextHelper.kt`, `StartSessionSheetCharacterizationTest` `6/6` + `StartSessionContextHelperTest` `2/2`) e `M4` concluída (`M4BackupEdgeCasesTest`, `4/4`, `LocalBackupManager.kt` intacto com codec mantido internamente). Suíte completa: **`120/121` aprovados** (única falha conhecida: `Stage7FeaturesTest.CT042b` pela ausência de `3.json`). `M5` e `M6` não foram iniciadas.
> - **Identificadores do app:** `applicationId = "com.aistudio.editalfoco.kqzmtv"` · `namespace = "com.example"` · `rootProject.name = "EditalFoco"` · `versionCode = 1` · `versionName = "1.0"`.
> - **Consolidação documental:** o documento legado `docs/ESPECIFICACAO_EDITALFOCO.md` (v4) foi auditado, teve suas informações históricas relevantes incorporadas aqui e foi **removido** do repositório. Não existem outros arquivos Markdown internos concorrentes.

### Legenda de Status

| Status | Significado |
| :--- | :--- |
| **Implementado e validado** | Presente no código atual (v5.1) e coberto por testes JVM/Robolectric aprovados. |
| **Implementado, mas com validação incompleta** | Presente no código atual, mas com lacuna de teste automatizado ou validação pendente em dispositivo físico. |
| **Planejado** | Definido para execução futura, ainda sem implementação no código. |
| **Em andamento** | Implementação iniciada, ainda não finalizada/validada. |
| **Substituído** | Requisito ou mecanismo anterior trocado por solução mais simples (mantido para rastreabilidade). |
| **Removido** | Excluído estruturalmente do código, schema, backup e UI (mantido para rastreabilidade). |

---

## Índice Navegável

1. [Apresentação e Princípios do Projeto](#1-apresentação-e-princípios-do-projeto)
2. [Escopo Atual e Funcionalidades Implementadas (v5.1)](#2-escopo-atual-e-funcionalidades-implementadas-v51)
3. [Especificação Funcional e Comportamental](#3-especificação-funcional-e-comportamental)
4. [Requisitos Funcionais e Não Funcionais](#4-requisitos-funcionais-e-não-funcionais)
5. [Regras de Negócio](#5-regras-de-negócio)
6. [Histórias de Usuário e Casos de Uso](#6-histórias-de-usuário-e-casos-de-uso)
7. [Arquitetura e Decisões Técnicas](#7-arquitetura-e-decisões-técnicas)
8. [Modelo de Dados, Banco e Migrações](#8-modelo-de-dados-banco-e-migrações)
9. [Fluxos e Diagramas](#9-fluxos-e-diagramas)
10. [Estrutura Completa do Repositório](#10-estrutura-completa-do-repositório)
11. [Estratégia de Testes e Resultados Verificados](#11-estratégia-de-testes-e-resultados-verificados)
12. [Matriz de Rastreabilidade](#12-matriz-de-rastreabilidade)
13. [Riscos, Limitações e Dívidas Técnicas](#13-riscos-limitações-e-dívidas-técnicas)
14. [Histórico de Versões e Decisões](#14-histórico-de-versões-e-decisões)
15. [Roadmap e Acompanhamento de Trabalhos Técnicos](#15-roadmap-e-acompanhamento-de-trabalhos-técnicos)

---

## 1. Apresentação e Princípios do Projeto

O **EditalFoco** é um aplicativo Android nativo, leve e **offline-first** desenvolvido em Kotlin e Jetpack Compose para executar sessões Pomodoro resilientes, organizar estudos (disciplinas, assuntos, ciclos e agendas semanais), agendar revisões espaçadas **individuais por assunto**, acompanhar métricas essenciais e bloquear distrações localmente.

1. **Simplicidade funcional:** apenas **4 telas principais** (`Foco`, `Estudos`, `Métricas`, `Configurações`) + sub-rota `Bloqueador local`.
2. **Revelação progressiva:** detalhes, configurações do temporizador, meta diária, seletor de cores e formulários aparecem apenas sob demanda.
3. **Ponto único de início de sessão:** toda sessão de estudo (incluindo revisões pendentes) começa exclusivamente pela tela **`Foco`**; **`Estudos`** destina-se apenas à organização e gestão.
4. **Sem domínio de concursos/provas:** provas, pesos, multiplicadores, perfis de revisão, widget de tela inicial e lançamento manual de sessão foram removidos estruturalmente na v4.
5. **Offline-first e privacidade local:** dados, preferências, revisões, métricas e backup são 100% locais (sem backend, conta, login ou nuvem). A rede é utilizada exclusivamente pelo `LocalDnsVpnService` para encaminhar consultas DNS de domínios permitidos.

---

## 2. Escopo Atual e Funcionalidades Implementadas (v5.1)

### 2.1 Funcionalidades Ativas no Código (v5.1)
- **Temporizador Pomodoro (`Foco`):** modos `Foco`, `Curta` e `Longa` alternáveis por clique no seletor segmentado ou deslize horizontal (`HorizontalPager` sincronizado sem retorno automático), confirmação de 2 opções ao trocar modo/pular/parar em foco ativo, edição rápida da meta diária no card **Meta diária** (`DailyGoalDialog`, `-`/`+` e digitação `1..50`), alarme `AlarmManager.setAndAllowWhileIdle`, recuperação após *kill*/*reboot* (`BOOT_COUNT` + relógio monotônico/parede), som e vibração reais, manter tela ligada (`FLAG_KEEP_SCREEN_ON`) e manter bloqueador na pausa (`keepBlockerOnBreak`).
- **Início exclusivo em `Foco` com origem `Revisão`:** o `StartSessionSheet` é aberto apenas a partir de `Foco` e oferece `Ciclo`, `Agenda`, `Revisão` e `Livre`. Escolher `Revisão` lista as tarefas `PENDING` (atrasadas e de hoje priorizadas no topo) e vincula `reviewTaskId` à sessão sem exibir o checkbox *Agendar revisão ao concluir*.
- **Persistência atômica e idempotente (`session_uid UNIQUE` + `pending_post_summary`):** transação SQLite única para gravar `StudySession`, avançar ciclo, marcar `topic.lastStudiedAtMillis` e concluir `ReviewTask` (agendando automaticamente a próxima etapa quando o assunto possui intervalos configurados); `SettingsDataStore` limpo somente após o commit do Room.
- **Disciplinas, Assuntos e Paleta de Cores (v5.1):** hierarquia 1:N gerenciada inline no acordeão `Disciplinas` de `Estudos`, 4 estados (`NOT_STARTED`, `IN_PROGRESS`, `STUDIED`, `MASTERED`), proteção `RESTRICT` ao excluir disciplina em uso (`ConfirmSubjectInUseDialog` permitindo arquivar) e `is_archived` preservado no schema. A seleção de cor usa gatilho compacto (`SubjectColorSwatchButton`) que abre grade visual com **24 cores predefinidas `#RRGGBB` + 1 opção personalizada HSV** (gradiente 2D saturação × brilho + barra de matiz, sem nomes, sem códigos HEX/RGB e sem textos explicativos), preservando o valor exato `#RRGGBB` nos temas claro e escuro, adaptando apenas elementos auxiliares (bordas, ícones e textos) e mantendo compatibilidade com os 5 tokens legados sem migração de banco.
- **Ciclos de estudo e Agendas semanais:** múltiplos ciclos e agendas (máximo 1 ativo de cada), edição, duplicação, progresso circular do ciclo (somando tempo líquido de `COMPLETED`, `INTERRUPTED >= limiar` e `MANUAL` legadas), `schedule_blocks.topic_id` nullable no schema e alerta não bloqueante de sobreposição de horários. Sem ações de iniciar sessão em `Estudos`.
- **Revisões individuais por assunto (v5):** grade visual fixa 4×3 (`1, 3, 5 / 7, 10, 14 / 20, 28, 30 / 60, 90, 120` dias) armazenada em `topics.review_intervals_csv`, filtros clicáveis *Atrasadas*/*Hoje*/*Todos*, agrupamento por disciplina, painel `TopicReviewDetailSheet` (grade 4×3, prévia textual, próxima pendência com *Concluir*, *Adiar*, *Ignorar* já existente e *Excluir*, contador e histórico decrescente), `stage_index = 0` na primeira revisão, avanço `+1` e repetição indefinida do último intervalo na conclusão efetiva, lista vazia preservando pendência e histórico sem agendar próxima etapa, novos assuntos iniciando com `""` e gating de migração segura (`ReviewMigrationGate`).
- **Tipos de atividade (`Configurações`):** criar, renomear (preservando `id` e histórico), alternar disponibilidade (`is_active`) e excluir fisicamente apenas sem histórico vinculado e nunca o último ativo.
- **Bloqueador local (4 camadas):** `LocalDnsVpnService` (DNS upstream dinâmico com fallback `1.1.1.1`, detecção de outra VPN ativa e resposta local `NXDOMAIN`), `FocusGuardService` (`UsageStatsManager`), aviso *heads-up* e `FocusRedirectActivity` opt-in (`SYSTEM_ALERT_WINDOW`).
- **Backup e restauração JSON local (SAF, streaming `P7`):** exclusivamente `exportToStream`/`importFromStream` (métodos `exportToJson`/`importFromJson` removidos), `android.util.JsonWriter`/`JsonReader` nativos com buffers de `16 KB`, exportação com snapshot consistente em `useReaderConnection` + `Transactor.SQLiteTransactionType.DEFERRED` + `usePrepared()` gravada em arquivo temporário local (`cacheDir`) antes de copiar para o `OutputStream` do chamador (com `INSERT OR ABORT`, `PRAGMA defer_foreign_keys = ON` + `PRAGMA foreign_key_check` pré-commit na importação em 2 passes), exportação **v5** (`CURRENT_SCHEMA_VERSION = 5`, sem `defaultReviewIntervalsCsv`) e importação retrocompatível **v1–v5**.
- **Aparência:** tema `Sistema`, `Claro` ou `Escuro`.
- **Métricas essenciais:** filtro (`Hoje`, `7 dias`, `30 dias`, `Tudo`), 3 KPIs (**Tempo estudado**, **Pomodoros**, **Sequência**), barras por disciplina (`Canvas` com contorno auxiliar adaptativo quando o contraste contra a trilha for `< 3:1`) e histórico com paginação infinita keyset em SQLite (30 itens/página, filtro SQL por disciplina, editar anotação e excluir com confirmação).

### 2.2 Removido Estruturalmente (Confirmado no Código)
- **Provas / concursos:** `exams`, `exam_subjects`, `ExamEntity`, `ExamDao`, `ExamsTab`, `ExamFormDialog`, `ManageExamLinksDialog`, campos `board`, `is_primary`, contagem regressiva e `exam_id` em ciclos/agendas.
- **Pesos e multiplicadores:** `default_weight`, `exam_subjects.weight`, `default_exam_weight`, `default_weight_multipliers_json`, `use_subject_weight`.
- **Perfis de revisão e estratégia híbrida:** `review_profiles`, `default_review_profile_id`, `review_tasks.profile_id`, `ReviewProfile`, `HybridAutoReviewStrategy`, `ManualPresetReviewStrategy`, `ReviewProfileEditorDialog`, compressão perto de prova.
- **Tela separada de disciplina:** `SubjectDetailScreen` e rota `subject/{subjectId}`.
- **Widget da tela inicial:** `EditalFocoWidgetProvider`, layouts/XMLs e `<receiver>`.
- **Atalhos duplicados do bloqueador em `Foco` / sessão:** ícone de escudo na top bar de `Foco` e switch rápido em `StartSessionSheet` (`autoEnableBlockerOnFocus` fica centralizado em **Configurações → Bloqueador local**).
- **Preferência `defaultPlanningMode` (`PlanningMode`):** removida do domínio, `SettingsDataStore`, `MainViewModel`, `SettingsScreen`, `FocusSummarySection` e backup.
- **Em `Métricas`:** KPI separado `Dias ativos`, card `Por tipo de atividade`, filtro por assunto e lançamento manual (`ManualSessionDialog`).
- **Início de sessões a partir de `Estudos` (removido na v5.1):** `onStartContext`, botões `"Iniciar"`/`"Focar neste ..."` e ícone `PlayArrow` removidos de `Disciplinas`, `Ciclos`, `Agendas`, `Revisões` e `TopicReviewDetailSheet`.
- **Configuração global ativa de intervalos de revisão (substituída na v5):** `default_review_intervals_csv` mantida apenas para leitura única no backfill v4→v5 e importação de backups v1–v4.
- **Removidos desde v2/v3:** lembretes diários de revisão, `WorkManager`, aba `Hoje` e `StartDestination` (`RF003`).

---

## 3. Especificação Funcional e Comportamental

### 3.1 Rotas e Telas

| Rota | Tela | Responsabilidade principal |
| :--- | :--- | :--- |
| `focus` | **Foco** (`FocusScreen.kt`) | Tela inicial fixa. Alternância `Foco`/`Curta`/`Longa` (clique segmentado ou deslize horizontal com guarda `programmaticTargetPage` + `settledPage`), pílula de contexto, anel circular (`long-press` abre `TimerSettingsSheet`), botões `Encerrar`/`Iniciar`/`Pausar`/`Retomar`/`Pular`, banner de conclusão e resumo diário recolhível com card **Meta diária** clicável (`DailyGoalDialog`). |
| `planner` | **Estudos** (`PlannerScreen.kt`) | Exclusivamente organização e gestão em 4 acordeões independentes: **Disciplinas** (`SubjectsTab.kt`), **Ciclos** (`CyclesTab.kt`), **Agendas** (`SchedulesTab.kt`) e **Revisões** (`ReviewsScreen.kt`). Expandir/recolher não altera `isActive` de ciclos ou agendas. |
| `metrics` | **Métricas** (`MetricsScreen.kt`) | Filtro de período (`Hoje`, `7 dias`, `30 dias`, `Tudo`), 3 KPIs (**Tempo estudado**, **Pomodoros**, **Sequência**), barras por disciplina (`Canvas` com borda auxiliar adaptativa) e histórico cronológico paginado (keyset SQLite) com filtro por disciplina, edição de anotação e exclusão. |
| `settings` | **Configurações** (`SettingsScreen.kt`) | Acesso a `Bloqueador local` (com status resumido), backup/restauração JSON via SAF, tema (`Sistema`/`Claro`/`Escuro`) e CRUD compacto de tipos de atividade. |
| `blocker` | **Bloqueador local** (`FocusBlockerScreen.kt`) | Sub-rota aberta por `Configurações`. Abas `Status` (4 camadas, DNS upstream ativo, conflito DNS privado/VPN externa, checklist de permissões, `autoEnableBlockerOnFocus` e modo de redirecionamento), `Apps` e `Sites`. |

### 3.2 Revisões Individuais por Assunto (v5)

#### Grade Visual 4×3
- Lista canônica em `ReviewSequenceCalculator.OPTIONS`:

| Coluna 1 | Coluna 2 | Coluna 3 |
| :---: | :---: | :---: |
| **1 dia** | **3 dias** | **5 dias** |
| **7 dias** | **10 dias** | **14 dias** |
| **20 dias** | **28 dias** | **30 dias** |
| **60 dias** | **90 dias** | **120 dias** |

- Seleção múltipla livre (`>= 48.dp` por célula), sempre deduplicada e ordenada de forma crescente ao persistir em `topics.review_intervals_csv` (ex.: `"1,7,28,60"` ou `""`).
- Novos assuntos iniciam com `review_intervals_csv = ""`. Ao solicitar revisão de um assunto sem intervalos configurados, `SimpleReviewSheet` exibe a grade 4×3 para seleção antes da confirmação.

#### Cálculo e Progressão (`stage_index`)
Seja `L = [i_0, i_1, ..., i_{k-1}]` a lista ordenada de intervalos válidos do assunto:
- **Lista vazia (`L.isEmpty()`):** retorna `null` explicitamente **antes** de acessar `L[0]` ou `L.last()`; não cria revisão automática e preserva todo o histórico.
- **Primeira revisão agendada:** `stage_index = 0`, `intervalDays = L[0]`, `dueDateEpochDay = referenceEpochDay + L[0]`.
- **Progressão após conclusão de etapa `s`:**
  ```kotlin
  if (intervals.isEmpty()) return null // guarda obrigatória antes de indexar ou chamar last()
  val nextStage = (completedStageIndex + 1).coerceAtLeast(0)
  val days = if (nextStage < intervals.size) intervals[nextStage] else intervals.last()
  // dueDateEpochDay = completionEpochDay + days (sempre sobre a data efetiva de conclusão)
  ```
- **Alteração dos intervalos com pendência/histórico:**
  - Histórico `COMPLETED`/`SKIPPED` permanece intacto.
  - Tarefa `PENDING` existente mantém sua data original e `stage_index` **não** é reiniciado.
  - Na conclusão da pendente, `nextStage = s + 1` é aplicado sobre a **nova** lista (substituição usa `L[s+1]`, expansão usa `L[s+1]`, redução com `s+1 >= L.size` repete `L.last()`).
  - Limpar todos os intervalos (`""`) mantém eventual `PENDING` intacta; ao concluí-la, registra `COMPLETED`, preserva histórico e não gera nova revisão automática.
- **Interface `Estudos → Revisões`:** indicadores clicáveis (**Atrasadas**, **Hoje**, **Todos**), assuntos agrupados por disciplina (incluindo os sem intervalos) e abertura de `TopicReviewDetailSheet` protegido por `ReviewMigrationGate`.

### 3.3 Cores das Disciplinas (v5.1)
- **24 cores predefinidas `#RRGGBB`** equilibradas (`SubjectColorPalette.presetHexColors`) + **1 opção personalizada** com seletor HSV visual (`CustomColorPickerDialog`: quadrado 2D saturação × brilho + barra deslizante de matiz + prévia + *Confirmar*/*Cancelar*).
- **Minimalismo visual:** sem nomes de cores, sem códigos HEX/RGB e sem textos explicativos na tela; alvos de toque `>= 48.dp`.
- **Temas claro e escuro:** o valor `#RRGGBB` armazenado em `subjects.color_token` é renderizado **exatamente igual** nos dois temas (nunca modificado ou substituído automaticamente). Apenas elementos auxiliares (contorno/borda com limiar WCAG `3:1`, cor de ícone de seleção com melhor contraste preto/branco e cores de rótulos sobre a superfície do tema) são adaptados.
- **Compatibilidade retroativa:** os 5 tokens legados (`"primary"`, `"tertiary"`, `"secondary"`, `"warning"`, `"error"`) continuam resolvendo para as cores do tema M3 sem migração de banco; tokens inválidos fazem fallback seguro para `colorScheme.primary`.
- **Consistência:** aplicado em `Disciplinas`, `Ciclos`, `Agendas`, `Revisões`, `TopicReviewDetailSheet` e barras de `Métricas`.

### 3.4 Catálogo de Janelas e Modais

| Janela / Modal | Gatilho | Comportamento Principal |
| :--- | :--- | :--- |
| **`StartSessionSheet`** | *Iniciar* / pílula exclusivamente em `Foco` | Seletor segmentado `Ciclo \| Agenda \| Revisão \| Livre`. Em `Ciclo`/`Agenda`/`Livre`: Disciplina, Assunto (todos os ativos, sem limite artificial), Tipo de atividade, Anotação opcional e checkbox *Agendar revisão ao concluir* (quando há assunto). Em `Revisão`: lista de `ReviewTask` `PENDING` priorizadas por atraso/data (esconde Disciplina/Assunto/checkbox e desabilita confirmação se não houver pendência). Sem switch de bloqueador. |
| **`DailyGoalDialog`** | Toque no card **Meta diária** em `Foco` | Botões `-` e `+`, campo numérico centralizado (`96.dp` fixo para evitar loop de layout de `OutlinedTextField` em `AlertDialog`), validação `1..50` inline e gravação em `SettingsDataStore`. |
| **`TimerSettingsSheet`** | Ícone discreto ou long-press no relógio em `Foco` | Foco (`1–240`), Pausa curta (`1–60`), Pausa longa (`1–120`), Ciclos (`1–12`), Meta diária (`1–50`), Limiar interrupção (`10–300s`), Som, Vibração, Auto-iniciar pausa, Manter tela ligada, Manter bloqueador na pausa e *Restaurar sugeridos* (com confirmação). |
| **`ConfirmModeSwitchDialog`** | Clique ou deslize de modo durante foco `RUNNING`/`PAUSED` ou pausa `RUNNING` | 2 opções: *Continuar* ou *Confirmar a troca* (`RN003`). |
| **`ConfirmStopDialog`** | *Encerrar* em `RUNNING`/`PAUSED` | Exibe tempo líquido e consequência (`>= limiar` salva `INTERRUPTED` sem agendar revisão; `< limiar` descarta). |
| **`ConfirmSkipFocusDialog`** | *Pular* em `FOCUS` `RUNNING`/`PAUSED` | Exibe efeito exato (`RN003`) e avança para pausa em `IDLE`. |
| **`PostSessionSheet`** | Room com `pending_post_summary = 1` após `COMPLETED` natural | Resumo salvo, anotação e destaque **Confirmar datas de revisão** quando `pending_review_session_uid` coincide. *Fechar temporariamente* mantém `pending_post_summary = 1`; *Salvar/Concluir* ou *Dispensar* grava `0`. |
| **`SimpleReviewSheet`** | Via `PostSessionSheet` (revisão solicitada pós-foco) | Exibe próxima data (`hoje + L[0]`) quando há intervalos; se o assunto não tiver intervalos configurados, apresenta a grade 4×3 ali mesmo antes de confirmar. |
| **`TopicReviewDetailSheet`** | Toque em assunto em `Estudos → Revisões` | Grade 4×3 com prévia textual + salvar intervalos, próxima revisão pendente (*Concluir*, *Adiar*, *Ignorar*, *Excluir* — **sem** `"Iniciar"`), contador de concluídas e histórico decrescente. |
| **`SubjectFormDialog` / `TopicFormDialog`** | `Estudos → Disciplinas` | Disciplina: nome único entre ativas + `SubjectColorSwatchButton` (troca limpa para `SubjectColorGridDialog` sem empilhar `AlertDialog`s). Assunto: título, status (4 estados) e notas. |
| **`SubjectColorGridDialog` / `CustomColorPickerDialog`** | Toque na amostra de cor em `SubjectFormDialog` | Grade visual 24 predefinidas + 1 personalizada (sem nomes/HEX/RGB, `48.dp`). A opção personalizada abre gradiente 2D S/V + slider de matiz em `Canvas` com prévia, *Confirmar* e *Cancelar*. |
| **`CycleFormDialog` / `CycleItemFormDialog`** | `Estudos → Ciclos` | Nome, ativo, duplicar; item: disciplina ativa + meta `5–600` min + ordem. |
| **`ScheduleFormDialog` / `ScheduleBlockFormDialog`** | `Estudos → Agendas` | Nome, ativo, duplicar; bloco: dia `Seg–Dom`, disciplina, meta `5–600` min, horário `HH:MM` opcional (alerta não bloqueante de sobreposição). |
| **`DuplicatePlanDialog`** | Duplicação de ciclo ou agenda | Solicita nome da cópia mantendo itens/blocos. |
| **`EditSessionNoteDialog`** | `Métricas → Histórico` | Edita apenas `notes`. |
| **`ConfirmDeleteDialog` / `ConfirmSubjectInUseDialog` / `ConfirmRestoreDefaultsDialog`** | Exclusões, restrição `RESTRICT` e reset do timer | Confirmação explícita com impacto real (arquivar disciplina em uso). |
| **`AppPickerDialog`** | `Bloqueador local → Apps` | Busca + apps lançáveis via `<queries>`. |

---

## 4. Requisitos Funcionais e Não Funcionais

### 4.1 Requisitos Funcionais (`RF001`–`RF022`)

| ID | Título | Status | Especificação Atual |
| :--- | :--- | :--- | :--- |
| **RF001** | Temporizador Pomodoro, Clique/Deslize, Pular e Recuperação | **Implementado e validado** | `Foco`/`Curta`/`Longa` sincronizados entre clique segmentado e deslize sem retorno automático; confirmação de 2 opções em foco ativo; recuperação `ActiveTimerSnapshot` (`BOOT_COUNT` + monotônico/parede). Conclusão natural validada após correções pontuais (`cancelTickLoop = false` em `startTickLoop` e sync de `completedFocusInRound` em `startNewSegmentLocked`), coberta por `PomodoroControllerTest` (`10/10`), `PomodoroNaturalCompletionRegressionTest` (`4/4`) e `P2TimerTickIsolationTest` (`3/3`). |
| **RF002** | Durações e Meta Diária | **Implementado e validado** | Defaults `25/5/15`, 4 ciclos, meta `8`, limiar `60s`. Configurável em `TimerSettingsSheet` e meta editável rapidamente em `DailyGoalDialog` (`1..50`). |
| **RF003** | ~~Tela Inicial Configurável~~ | **Substituído** | Rota inicial fixa em `focus`. |
| **RF004** | ~~Gestão de Concursos / Provas~~ | **Removido** | Removido estruturalmente na v4. |
| **RF005** | Disciplinas e Cores Personalizáveis | **Implementado, mas com validação incompleta** | CRUD inline em `Estudos → Disciplinas`, unicidade entre ativas e `RESTRICT`. Paleta visual 24 predefinidas + seletor HSV (`#RRGGBB` exato nos dois temas, adaptação apenas de elementos auxiliares, compatível com 5 tokens legados). *Validação pendente:* toque/arraste do seletor HSV e abertura completa do `SubjectFormDialog` em aparelho real (ver Seção 13). |
| **RF006** | Assuntos | **Implementado e validado** | CRUD inline com 4 estados e notas; armazena `review_intervals_csv` (v5); sem botão de iniciar sessão (`PlayArrow`) em `Disciplinas` (v5.1). |
| **RF007** | Tipos de Atividade | **Implementado e validado** | Seção compacta em `Configurações`: criar, renomear (mantendo histórico), ativar/ocultar e excluir seguro (`RN012`). |
| **RF008** | Ciclos de Estudo | **Implementado e validado** | Múltiplos ciclos (1 ativo), duplicação, ordenação, voltas e soma de `INTERRUPTED >= limiar`; sem botão de iniciar sessão diretamente do item do ciclo. `CycleDao` extraído em arquivo próprio (`82L`) e coberto por `M2DaoCharacterizationTest` (`4/4`). |
| **RF009** | Agendas Semanais | **Implementado e validado** | Múltiplas agendas (1 ativa), blocos `Seg–Dom`, horário opcional e alerta de sobreposição; sem botão de iniciar sessão diretamente do bloco. `ScheduleDao` extraído em arquivo próprio (`80L`) e coberto por `M2DaoCharacterizationTest` (`4/4`). |
| **RF010** | Configuração da Sessão Pré-Pomodoro (Exclusiva em `Foco`) | **Implementado e validado** | `StartSessionSheet` sem switch do bloqueador, único ponto de entrada para sessões, com origens `Ciclo \| Agenda \| Revisão \| Livre` vinculando `reviewTaskId` e lógica pura extraída em `StartSessionContextHelper.kt`. Coberto por `CT010`/`CT032`/`CT034`, `CT058`/`CT058b`, `StartSessionSheetCharacterizationTest` (`6/6`) e `StartSessionContextHelperTest` (`2/2`). *(Nota de UX registrada em `15.4.4`: fallback silencioso `CYCLE`/`WEEKLY_SCHEDULE` sem item/bloco → `FREE` preservado intacto.)* |
| **RF011** | Conclusão Atômica/Idempotente e Interrupção | **Implementado e validado** | Transação SQLite única (`session_uid UNIQUE` + `pending_post_summary = 1`) com consulta otimizada pelo índice parcial `idx_study_sessions_pending_summary` (`P6`, Room v6); concluir `ReviewTask` na transação agenda automaticamente a próxima etapa quando configurada; `INTERRUPTED`/descarte nunca agenda nem conclui revisão. |
| **RF012** | Configuração Individual de Intervalos por Assunto (Grade 4×3) | **Implementado e validado** | Grade fixa 4×3 (`1, 3, 5 / 7, 10, 14 / 20, 28, 30 / 60, 90, 120` dias) sem campo de texto, independente por `topic_id`, armazenada em `topics.review_intervals_csv`. *(Substitui global v4 e perfis v3.)* |
| **RF013** | Revisões Agrupadas, Progressão e Histórico | **Implementado e validado** | Filtros (*Atrasadas*, *Hoje*, *Todos*), agrupamento por disciplina e `TopicReviewDetailSheet` (grade 4×3, próxima, concluídas e histórico); sem `"Iniciar"`, mantendo *Concluir*, *Adiar*, *Excluir* e *Ignorar* (já existente). |
| **RF014** | Métricas Simples e Histórico | **Implementado e validado** | `Tempo estudado`, `Pomodoros`, `Sequência` (`RN016`), barras por disciplina (`Canvas`) com `#RRGGBB` exato e contorno auxiliar adaptativo (`adaptiveOutlineColor`) nos dois temas, e histórico com filtro por disciplina. |
| **RF015** | Lista de Bloqueio (Apps e Sites) | **Implementado e validado** | Apps via `<queries>` e domínios normalizados (`RN010`), unicidade `(target_type, identifier)`. |
| **RF016** | Serviço Local de Bloqueio (4 Camadas) | **Implementado, mas com validação incompleta** | `LocalDnsVpnService`, `FocusGuardService`, aviso *heads-up* e `FocusRedirectActivity` opt-in. *Validação pendente:* bloqueio real de apps de terceiros, DoT/DoH e bateria em aparelho físico. |
| **RF017** | Diagnóstico e Permissões do Bloqueador | **Implementado, mas com validação incompleta** | Modos `OFF`, `DNS_ONLY`, `WARNING_ONLY`, `REDIRECT_ACTIVE`, DNS upstream ativo, conflito DNS privado/VPN e `autoEnableBlockerOnFocus`. *Validação pendente:* conflito real de VPN/DNS privado em aparelho físico. |
| **RF018** | Tema, Feedback e Comportamento do Timer | **Implementado e validado** | Tema em `Configurações`; som, vibração, `FLAG_KEEP_SCREEN_ON` e `keepBlockerOnBreak` em `TimerSettingsSheet`. |
| **RF019** | Edição de Anotação e Exclusão no Histórico | **Implementado e validado** | `EditSessionNoteDialog` e exclusão com confirmação; registro manual removido na v4. |
| **RF020** | Notificações e Recuperação de Boot | **Implementado e validado** | `AlarmManager.setAndAllowWhileIdle` e `BootRecoveryReceiver` (sem `WorkManager`). |
| **RF021** | Backup e Restauração JSON via SAF | **Implementado e validado** | `CURRENT_SCHEMA_VERSION = 5` em streaming (`P7`: `JsonWriter`/`JsonReader` em 2 passes, JSON compacto, `EXPORT_BATCH_SIZE = 500`, `INSERT OR ABORT`, `PRAGMA foreign_key_check` pré-commit), exportação limpa de 10 tabelas (incluindo `topics.review_intervals_csv`, sem `defaultReviewIntervalsCsv`) e importação retrocompatível v1–v5. |
| **RF022** | ~~Widget de Tela Inicial~~ | **Removido** | `EditalFocoWidgetProvider` removido na v4. |

### 4.2 Requisitos Não Funcionais (`RNF001`–`RNF011`)

| ID | Categoria | Status | Descrição Real |
| :--- | :--- | :--- | :--- |
| **RNF001** | Desempenho/Bateria | **Implementado, mas com validação incompleta** | Sem *WakeLock* contínuo, polling ocioso ou `WorkManager`; medição real de bateria/OEMs agressivos depende de aparelho físico. |
| **RNF002** | Armazenamento | **Implementado e validado** | Room **v6** indexado com 10 tabelas (`topics.review_intervals_csv` adicionada na v5) e 2 índices parciais (`idx_review_tasks_unique_pending` + `idx_study_sessions_pending_summary`). |
| **RNF003** | Usabilidade | **Implementado, mas com validação incompleta** | 4 abas fixas, acordeões em `Estudos`, grade 4×3, paleta visual 24+HSV e início exclusivo em `Foco`; validação de espaçamento em telas estreitas pendente em aparelho físico. |
| **RNF004** | Acessibilidade | **Implementado, mas com validação incompleta** | Alvos `>= 48.dp` (incluindo células 4×3 e quadrados de cores), `contentDescription`, `testTag`, `sp` e contraste adaptativo para elementos auxiliares; conferência visual com fonte ampliada/TalkBack pendente. |
| **RNF005** | Offline | **Implementado e validado** | Dados 100% locais; rede usada apenas no DNS permitido do `LocalDnsVpnService`. |
| **RNF006** | Integridade | **Implementado, mas com validação incompleta** | FKs ativas, `withTransaction`, `session_uid UNIQUE`, `pending_post_summary`, `exportSchema = true`, migrações `1→2→3→4→5→6` (`6.json` exportado) e backfill v5 idempotente com gating até commit + flag no DataStore. *Lacuna:* `app/schemas/.../3.json` está ausente no repositório, impedindo validação automatizada de `CT042b`. |
| **RNF007** | Privacidade | **Implementado e validado** | Zero telemetria/proxy externo; DNS upstream do sistema (fallback `1.1.1.1`). |
| **RNF008** | Play Policy | **Implementado e validado** | Sem `QUERY_ALL_PACKAGES`, `USE_EXACT_ALARM` ou storage amplo; `specialUse` e `SYSTEM_ALERT_WINDOW` opt-in. |
| **RNF009** | Compatibilidade | **Implementado e validado** | API `24–37`, `enableEdgeToEdge()`, `WindowInsets`, `NavigationBar`/`NavigationRail`. |
| **RNF010** | Manutenibilidade | **Implementado, mas com validação incompleta** | MVVM + `AppContainer`; **55 de 58** arquivos em `app/src/main/java` têm `< 500` linhas (`LocalBackupManager.kt` **647L**, `MainViewModel.kt` **537L** e `PomodoroController.kt` **525L**). |
| **RNF011** | Escalabilidade Local | **Implementado e validado** | Índices nas FKs, `(status, due_date_epoch_day)`, `started_at_millis`, índice parcial único `idx_review_tasks_unique_pending` (`RN009`), índice parcial `idx_study_sessions_pending_summary` (`P6`), agregação SQL (`P1`/`P5`), paginação keyset (`P4`) e backup JSON exclusivamente em streaming (`P7`, snapshot `DEFERRED` + temp file, `0` OOM em `100k` sob `-Xmx192m`, heap vivo `<= 0,7 MB`). |

---

## 5. Regras de Negócio

| ID | Status | Regra Vigente |
| :--- | :--- | :--- |
| **RN001** | Implementado e validado | Foco `25` (`1–240`), Pausa curta `5` (`1–60`), Pausa longa `15` (`1–120`), Ciclos `4` (`1–12`), Meta diária `8` (`1–50`), Limiar interrupção `60s` (`10–300s`). |
| **RN002** | Implementado e validado | Apenas `FOCUS` `COMPLETED` soma `pomodoroCount` e meta diária. `INTERRUPTED >= limiar` e `MANUAL` legadas somam apenas tempo focado. |
| **RN003** | Implementado e validado | Trocar modo, `Pular` ou `Parar` em foco ativo exige confirmação de 2 opções: `< limiar` descarta; `>= limiar` salva `INTERRUPTED` (soma no ciclo, sem Pomodoro, sem concluir `ReviewTask` e sem agendar revisão). |
| **RN004** | Implementado e validado | Todo assunto pertence a 1 disciplina e tem 1 de 4 estados; disciplina em ciclo/agenda é protegida por `RESTRICT`. |
| **RN005** | Implementado e validado | Ciclo soma `durationSeconds / 60` (quando `>= 1` min) de `COMPLETED`, `INTERRUPTED >= limiar` e `MANUAL` legadas uma única vez por `session_uid`. Ao atingir `targetMinutes`, zera o item, avança `(idx + 1) % size` e incrementa `completedLaps` ao fechar a volta. |
| **RN006** | Implementado e validado | Múltiplos ciclos e agendas (no máximo 1 ativo de cada). |
| **RN007** | Implementado e validado (v5) | Intervalos são exclusivamente individuais por assunto (`topics.review_intervals_csv`), restritos às 12 opções fixas `{1, 3, 5, 7, 10, 14, 20, 28, 30, 60, 90, 120}` ou vazia (`""`). Novos assuntos iniciam vazios. Na migração v4→v5, valor global sem opções válidas após filtragem/deduplicação recebe fallback `"1,7,28,60"`. |
| **RN008** | Implementado e validado (v5) | `stage_index` (0-based) representa a posição da revisão na sequência. Estudo inicial usa `stage_index = 0` (`L[0]`); concluir etapa `s` agenda `s + 1` com `L[s+1]` (ou `L.last()` se `s + 1 >= L.size`). Sempre contado a partir da **data efetiva de conclusão do evento anterior**, nunca da data inicial ou prevista. |
| **RN009** | Implementado e validado (v5) | Índice único parcial SQL `idx_review_tasks_unique_pending(topic_id, due_date_epoch_day) WHERE status = 'PENDING'` **+** checagem transacional `countPendingForTopic(topic.id) > 0` impedindo criar segunda revisão `PENDING` automática para o mesmo `topic_id`. |
| **RN010** | Implementado e validado | Normalização de domínio (lowercase, sem esquema/porta/path/query/`www.`) e matching exato ou fronteira de subdomínio. |
| **RN011** | Implementado e validado | Bloqueador ativa em `FOCUS` `RUNNING` conforme `autoEnableBlockerOnFocus`; encerra ao pausar/parar, salvo `keepBlockerOnBreak = true`. |
| **RN012** | Implementado e validado | Mínimo 1 tipo de atividade ativo; renomear preserva `id` e histórico; exclusão física só ocorre quando `countSessionReferences(id) == 0` e não for o último ativo. |
| **RN013** | Removido | Regra de prova sem data removida na v4. |
| **RN014** | Implementado e validado | Detecção de DNS privado e outra VPN ativa (`TRANSPORT_VPN`) com aviso na UI. |
| **RN015** | Implementado e validado | Atomicidade/idempotência via `activeSessionUid`, `session_uid UNIQUE`, `pending_post_summary` e `pending_review_session_uid` (limpo apenas pós-commit). |
| **RN016** | Implementado e validado | **Sequência de dias:** ignora filtro de período; conta dia civil local (`startedAtMillis`) com ao menos 1 sessão `mode = 'FOCUS'` e `status IN ('COMPLETED', 'INTERRUPTED')`. Pausas e `MANUAL` legadas **não** contam. Cursor inicia em `hoje` ou `ontem`. |
| **RN017** | Implementado e validado (v5) | **Alteração de intervalos com pendência/histórico:** não reinicia `stage_index`, preserva todo histórico `COMPLETED`/`SKIPPED`, mantém eventual tarefa `PENDING` existente sem alterar sua data e aplica a nova sequência em `stage_index + 1` após a conclusão (repetindo `L.last()` se ultrapassar o tamanho). Limpar intervalos (`""`) impede novos agendamentos automáticos sem apagar histórico (guarda explícita antes de `L.last()`). |

---

## 6. Histórias de Usuário e Casos de Uso

### 6.1 Histórias de Usuário (`US001`–`US008`)
- **US001 (Implementado e validado):** abrir em `Foco`, alternar modos por clique ou deslize com confirmação, ajustar meta diária no card, `Pular` protegido e conclusão idempotente.
- **US002 (Implementado, validação visual parcial de cores):** gerenciar disciplinas (com paleta visual de 24 cores + seletor HSV) e assuntos inline no acordeão `Disciplinas`.
- **US003 (Implementado e validado):** gerenciar múltiplos ciclos e agendas em `Estudos` (sem botões de iniciar sessão).
- **US004 (Implementado e validado):** configurar sessão exclusivamente em `Foco` (`Ciclo`, `Agenda`, `Revisão` ou `Livre`, com opção `Agendar revisão ao concluir`) e confirmar datas apenas após `COMPLETED`.
- **US005 (Implementado e validado):** selecionar visualmente (grade 4×3) os intervalos de revisão de cada assunto de forma independente, filtrar atrasadas/hoje em `Estudos → Revisões` e ter a próxima revisão agendada automaticamente ao concluir cada etapa.
- **US006 (Implementado e validado):** acompanhar tempo estudado, Pomodoros, sequência (`RN016`), distribuição por disciplina (preservando cores exatas com borda auxiliar quando necessário) e histórico.
- **US007 (Implementado, validação física pendente):** bloquear apps e sites localmente com transparência de camadas/permissões.
- **US008 (Implementado e validado):** app leve, offline, tema claro/escuro/sistema e backup JSON local v1–v5.

### 6.2 Casos de Uso (`UC01`–`UC15`)

| UC | Caso de Uso | Status |
| :--- | :--- | :--- |
| **UC01** | Executar Sessão Pomodoro (clique/deslize, `Pular`, conclusão idempotente, recuperação) | Implementado e validado |
| **UC02** | Configurar Sessão exclusivamente em `Foco` (`StartSessionSheet`: `Ciclo`, `Agenda`, `Revisão`, `Livre`) | Implementado e validado |
| **UC03** | Configurar Temporizador e Meta Diária (`TimerSettingsSheet` + `DailyGoalDialog`) | Implementado e validado |
| **UC03b** | Configurar Aparência e Backup JSON SAF v1–v5 (`Configurações`) | Implementado e validado |
| **UC04** | ~~Gerenciar Provas / Concursos~~ | Removido |
| **UC05** | Gerenciar Disciplinas (com 24 cores + HSV) e Assuntos inline | Implementado, validação visual parcial |
| **UC06** | Gerenciar Tipos de Atividade (criar, renomear, ocultar, excluir seguro) | Implementado e validado |
| **UC07** | Gerenciar Ciclos de Estudo | Implementado e validado |
| **UC08** | Gerenciar Agendas Semanais | Implementado e validado |
| **UC09** | ~~Registrar Sessão Manual~~ *(editar nota / excluir mantidos em `RF019`)* | Removido |
| **UC10** | Configurar Intervalos de Revisão por Assunto (Grade 4×3 em `Estudos → Revisões`) | Implementado e validado |
| **UC11** | Agendar Primeira Revisão, Concluir com Progressão Automática e Consultar Histórico | Implementado e validado |
| **UC12** | Visualizar Métricas Simples e Histórico | Implementado e validado |
| **UC13** | Configurar Lista de Bloqueio | Implementado e validado |
| **UC14** | Ativar Bloqueio Local automaticamente no foco | Implementado, validação física pendente |
| **UC15** | Diagnosticar Permissões e Camadas de Bloqueio | Implementado, validação física pendente |

---

## 7. Arquitetura e Decisões Técnicas

- **Padrão arquitetural:** MVVM + Clean Architecture leve com injeção manual (`AppContainer` em `EditalFocoApp.kt`, sem Hilt).
- **Concorrência & Estado:** Kotlin Coroutines, `StateFlow` (`WhileSubscribed(5_000)`) + `collectAsStateWithLifecycle()`.
- **Persistência:** Room `2.7.0` (KSP `2.3.14`, `exportSchema = true`) + DataStore Preferences `1.1.7` (`editalfoco_prefs`).
- **UI & Adaptatividade:** Jetpack Compose + Material 3 (BOM `2026.06.01`), `Navigation Compose 2.8.9`, `enableEdgeToEdge()`, `WindowInsets`, `NavigationBar` (`< 600.dp`) / `NavigationRail` (`>= 600.dp`), fontes locais (`plus_jakarta_sans.ttf` e `inter.ttf`).
- **Stack & Toolchain (verificado em `gradle/libs.versions.toml`, `gradle-wrapper.properties` e `app/build.gradle.kts`):** Kotlin `2.4.21` (Compose plugin), Gradle Wrapper `9.3.1`, AGP `9.1.1`, KSP `2.3.14`, Java `11`, `compileSdk = 37`, `targetSdk = 37`, `minSdk = 24`, Core KTX `1.18.0`, Lifecycle `2.8.7`, Activity Compose `1.10.1`, Coroutines `1.10.2`, JUnit `4.13.2`, Robolectric `4.16.1` (`sdk=36` via `robolectric.properties`), Secrets Gradle Plugin `2.0.1`, Google Services `4.5.0` *(dependências Firebase e WorkManager permanecem comentadas/inativas)*.
- **Permissões (`AndroidManifest.xml`):** `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `PACKAGE_USAGE_STATS`, `SYSTEM_ALERT_WINDOW`, `<queries>` (launcher apps) e `BIND_VPN_SERVICE`. Sem `QUERY_ALL_PACKAGES`, `USE_EXACT_ALARM` ou storage amplo.

```mermaid
flowchart TD
    UI["Jetpack Compose UI (M3)\n4 telas: Foco, Estudos, Métricas, Configurações\n+ sub-rota blocker + sheets/diálogos"] --> VM["MainViewModel\nStateFlow / SharedFlow / Gating v5"]
    VM --> PC["PomodoroController\nSnapshotHelper / SessionRecorder\nAlarms / BootRecovery / Feedback"]
    VM --> REPO["StudyRepositoryImpl\n+ SessionAndReviewRepositoryHelper"]
    VM --> BK["LocalBackupManager (v5 streaming)\nJsonWriter/JsonReader compatível com v1–v5"]
    VM --> BL["AndroidBlockerCoordinator\nFocusGuardService / LocalDnsVpnService\nFocusRedirectActivity"]
    REPO --> DB[("Room AppDatabase v6\n10 tabelas + 2 idx parciais")]
    PC --> DS[("SettingsDataStore\npreferências + ActiveTimerSnapshot\n+ pending_review_session_uid\n+ v5_topic_intervals_migrated")]
    BK --> DB
    BK --> DS
```

### Principais Decisões de Produto e Engenharia
1. **Coluna `topics.review_intervals_csv` em vez de nova tabela:** armazena no máximo 12 inteiros fixos (~34 caracteres no pior caso), evitando JOINs extras, nova FK e sincronização adicional.
2. **Sem migração de banco para cores personalizadas (v5.1):** `subjects.color_token` já é `TEXT`, permitindo salvar `#RRGGBB` mantendo os 5 tokens legados (`primary`, `tertiary`, `secondary`, `warning`, `error`) sem alterar o schema v5.
3. **Troca limpa entre diálogos de cor:** `SubjectFormDialog` substitui temporariamente a si mesmo por `SubjectColorGridDialog` (que por sua vez troca para `CustomColorPickerDialog`), evitando empilhar `AlertDialog`s com duplo escurecimento.
4. **Início de sessões exclusivamente em `Foco`:** reduz duplicidade de fluxos e concentra toda seleção de contexto (inclusive revisões pendentes) em `StartSessionSheet`.
5. **Backfill v4→v5 idempotente com gating de UI:** impede leitura/edição de telas dependentes até commit SQLite **e** gravação da flag `v5_topic_intervals_migrated` no DataStore.

---

## 8. Modelo de Dados, Banco e Migrações

### 8.1 Diagrama Entidade-Relacionamento (Room v6 — 10 Tabelas)

```mermaid
erDiagram
    SUBJECTS ||--o{ TOPICS : "subject_id (CASCADE)"
    SUBJECTS ||--o{ CYCLE_ITEMS : "subject_id (RESTRICT)"
    SUBJECTS ||--o{ SCHEDULE_BLOCKS : "subject_id (RESTRICT)"
    SUBJECTS ||--o{ REVIEW_TASKS : "subject_id (CASCADE)"
    SUBJECTS ||--o{ STUDY_SESSIONS : "subject_id (SET NULL)"
    TOPICS ||--o{ REVIEW_TASKS : "topic_id (CASCADE)"
    TOPICS ||--o{ STUDY_SESSIONS : "topic_id (SET NULL)"
    ACTIVITY_TYPES ||--o{ STUDY_SESSIONS : "activity_type_id (SET NULL)"
    STUDY_CYCLES ||--o{ CYCLE_ITEMS : "cycle_id (CASCADE)"
    WEEKLY_SCHEDULES ||--o{ SCHEDULE_BLOCKS : "schedule_id (CASCADE)"
    CYCLE_ITEMS ||--o{ STUDY_SESSIONS : "cycle_item_id (SET NULL)"
    SCHEDULE_BLOCKS ||--o{ STUDY_SESSIONS : "schedule_block_id (SET NULL)"
    REVIEW_TASKS ||--o{ STUDY_SESSIONS : "review_task_id (SET NULL)"

    SUBJECTS { INTEGER id PK; TEXT name; TEXT name_key; TEXT color_token; INTEGER is_archived }
    TOPICS { INTEGER id PK; INTEGER subject_id FK; TEXT title; TEXT status; INTEGER last_studied_at_millis; TEXT notes; INTEGER sort_order; INTEGER is_archived; TEXT review_intervals_csv "v5 DEFAULT ''" }
    ACTIVITY_TYPES { INTEGER id PK; TEXT name; TEXT name_key UK; TEXT icon_name; INTEGER is_default; INTEGER is_active }
    STUDY_CYCLES { INTEGER id PK; TEXT name; INTEGER is_active; INTEGER current_index; INTEGER completed_laps }
    CYCLE_ITEMS { INTEGER id PK; INTEGER cycle_id FK; INTEGER subject_id FK; INTEGER target_minutes; INTEGER accumulated_minutes; INTEGER sort_order }
    WEEKLY_SCHEDULES { INTEGER id PK; TEXT name; INTEGER is_active }
    SCHEDULE_BLOCKS { INTEGER id PK; INTEGER schedule_id FK; INTEGER day_of_week; INTEGER subject_id FK; INTEGER target_minutes; INTEGER start_time_minutes; INTEGER sort_order; INTEGER topic_id }
    REVIEW_TASKS { INTEGER id PK; INTEGER topic_id FK; INTEGER subject_id FK; INTEGER due_date_epoch_day; INTEGER stage_index; INTEGER interval_days; TEXT status; TEXT rationale; INTEGER completed_at_millis; INTEGER source_session_id }
    STUDY_SESSIONS { INTEGER id PK; INTEGER subject_id FK; INTEGER topic_id FK; INTEGER activity_type_id FK; TEXT source_type; INTEGER cycle_item_id FK; INTEGER schedule_block_id FK; INTEGER review_task_id FK; TEXT mode; TEXT status; INTEGER started_at_millis; INTEGER ended_at_millis; INTEGER duration_seconds; INTEGER pomodoro_count; TEXT notes; TEXT session_uid UK; INTEGER pending_post_summary }
    BLOCK_RULES { INTEGER id PK; TEXT target_type; TEXT identifier; TEXT display_label; INTEGER is_enabled }
```

- **Índices parciais (`Callback.onCreate` / `Callback.onOpen` via `createPartialIndices`):**
  - `idx_review_tasks_unique_pending ON review_tasks(topic_id, due_date_epoch_day) WHERE status = 'PENDING'` (único — `RN009`).
  - `idx_study_sessions_pending_summary ON study_sessions(ended_at_millis DESC, id DESC) WHERE pending_post_summary = 1` (não único — `P6`).
- **Schemas Room em disco (`app/schemas/com.example.data.AppDatabase/`):**
  - `2.json` — versão `2`, **13 tabelas**, `identityHash = 48ce0764532447071dc54ba570e09c56` (37.118 B).
  - *`3.json` (histórico, ausente em disco)* — versão `3`, **13 tabelas**, `identityHash = 5276a42a1fd729050df655590a6b5458` *(referência preservada da antiga especificação v4; ausência causa a falha pré-existente `CT042b`)*.
  - `4.json` — versão `4`, **10 tabelas**, `identityHash = c12949b640263908db8e74fce46a353e` (28.895 B).
  - `5.json` — versão `5`, **10 tabelas**, `identityHash = 523a39ac9945fbf2bae84c10328febe7` (29.160 B).
  - `6.json` — versão `6`, **10 tabelas**, `identityHash = 523a39ac9945fbf2bae84c10328febe7` (29.160 B — diff apenas `"version": 5 → 6`; índice parcial fora de `@Entity`).

### 8.2 Migrações Room (`1 → 2 → 3 → 4 → 5 → 6`) e Backfill Seguro
- **`MIGRATION_1_2`:** adiciona `session_uid` (nullable + índice único) e `pending_post_summary` em `study_sessions`.
- **`MIGRATION_2_3`:** adiciona campos v3 opcionais e executa `DROP INDEX IF EXISTS idx_review_tasks_unique_pending` antes da validação do Room (recriado em `Callback.onOpen` via `createPartialIndices`).
- **`MIGRATION_3_4`:** remove `idx_review_tasks_unique_pending`, salva snapshots `_v4_bak_*`, remove tabelas filho→pai (`exam_subjects`, `exams`, `review_profiles` e reconstruídas), recria o schema v4 exato preservando IDs/`AUTOINCREMENT`, `is_archived`, `topic_id`, FKs e índices, e reinsere pai→filho seguro com `PRAGMA foreign_keys = ON`.
- **`MIGRATION_4_5`:** `DROP INDEX IF EXISTS idx_review_tasks_unique_pending` (recriado em `onOpen`) + `ALTER TABLE topics ADD COLUMN review_intervals_csv TEXT NOT NULL DEFAULT ''`.
- **`MIGRATION_5_6` (`P6`):** `DROP INDEX IF EXISTS idx_review_tasks_unique_pending` + `DROP INDEX IF EXISTS idx_study_sessions_pending_summary` antes da validação `onValidateSchema` do Room (que compara `PRAGMA index_list` com `@Entity`, onde cláusulas `WHERE` parciais não existem); imediatamente após a migração, `Callback.onOpen` executa `createPartialIndices(db)` recriando ambos os índices parciais sem duplicação de DDL. Nenhuma tabela, coluna, FK ou dado é alterado; `LocalBackupManager.CURRENT_SCHEMA_VERSION` permanece **`5`**.
- **Backfill único `runV5ReviewIntervalsBackfill(db, settingsStore)`:**
  1. Se `v5_topic_intervals_migrated == true`, retorna imediatamente.
  2. Lê `default_review_intervals_csv` legado, filtra para `{1, 3, 5, 7, 10, 14, 20, 28, 30, 60, 90, 120}`, deduplica e ordena; se restar vazio, aplica fallback `"1,7,28,60"`.
  3. Executa `db.withTransaction { db.topicDao().backfillEmptyReviewIntervals(effectiveCsv) }` (`WHERE review_intervals_csv = ''`).
  4. **Somente após o commit SQLite**, grava `v5_topic_intervals_migrated = true` no DataStore.
  5. Enquanto `false`, `ReviewMigrationGate` bloqueia acesso às telas dependentes (`PENDING`/`FAILED` com botão *Tentar novamente*).

### 8.3 Backup JSON Local (`LocalBackupManager`, `CURRENT_SCHEMA_VERSION = 5`, Streaming `P7`)
- **API exclusiva de streaming:** `exportToJson()` e `importFromJson(rawJson: String)` foram **removidos** para impedir materialização integral do backup em memória (o módulo `:app` é `com.android.application`, sem consumidores externos).
- **Exportação (`exportToStream(output: OutputStream)`):**
  1. Captura `settings = settingsDataStore.getSettingsSync()` **uma única vez** antes do snapshot Room *(Room e DataStore não possuem transação atômica conjunta)*.
  2. Cria arquivo temporário em `tempDir` (`context.cacheDir`) e abre `database.useReaderConnection { transactor -> transactor.withTransaction(Transactor.SQLiteTransactionType.DEFERRED) { ... } }` (no Room `2.7.0` com `SupportSQLiteDriver` padrão, chama `db.beginTransactionReadOnly()` em modo **`wal`**).
  3. Exporta todas as 10 tabelas e todas as páginas keyset (`SELECT * FROM \`$table\` WHERE \`id\` > ? ORDER BY \`id\` ASC LIMIT 500`) via `TransactionScope.usePrepared()` e `SQLiteStatement` (`androidx.sqlite.SQLITE_DATA_*`) na mesma conexão e snapshot, estabelecido pela primeira consulta real (`subjects`).
  4. Encerra a transação e libera a conexão de leitura **antes** de copiar o arquivo temporário para o `OutputStream` do chamador em blocos de `16 KB` (com `ensureActive()` e `flush()` sem fechar o stream externo), excluindo o arquivo temporário em `finally` (sucesso, erro de I/O, disco cheio ou cancelamento).
- **Importação (`importFromStream(openInput: () -> InputStream)`, `v1–v5`):** streaming em **2 passes** via `android.util.JsonReader` (zero DOM `org.json` e zero leitura de arquivo inteiro em `String`):
  1. **Passe 1 (metadados):** lê `schemaVersion`, `exportedAtMillis` e `SettingsPayload` tipado em qualquer ordem de chaves raiz, pula `"tables"` via `skipValue()`, valida `END_DOCUMENT` e `schemaVersion in 1..5` + presença de `"tables"` **antes** de tocar no banco.
  2. **Passe 2 (dados em transação Room única):** ativa `PRAGMA defer_foreign_keys = ON`, limpa tabelas em ordem reversa de FK, recria ambos os índices parciais via `AppDatabase.createPartialIndices(db)`, importa tabelas em qualquer ordem via `SupportSQLiteStatement` compilado (`INSERT OR ABORT`), ignora tabelas/chaves obsoletas, lê colunas válidas via `PRAGMA table_info`, aplica `resolveMigratedIntervalsCsv(...)` para `v1–v4` (fallback `"1,7,28,60"`), valida `END_DOCUMENT` e executa `PRAGMA foreign_key_check` explícito **antes do `COMMIT`** (rollback limpo em violação).
  3. **Pós-commit:** aplica `restoreSettings` com `coerceIn` e marca `v5_topic_intervals_migrated = true` somente após o commit bem-sucedido.

<details>
<summary><strong>Chaves completas em <code>SettingsDataStore</code> (<code>editalfoco_prefs</code>)</strong></summary>

- **Temporizador:** `focus_minutes` (`25`), `short_break_minutes` (`5`), `long_break_minutes` (`15`), `cycles_to_long_break` (`4`), `daily_goal_pomodoros` (`8`), `interrupted_min_seconds` (`60`), `sound_enabled` (`true`), `vibration_enabled` (`true`), `auto_start_break` (`false`), `keep_screen_on` (`false`), `keep_blocker_on_break` (`false`).
- **Preferências gerais:** `theme_mode` (`SYSTEM`), `auto_enable_blocker_on_focus` (`false`), `redirect_mode_enabled` (`false`).
- **Recuperação / estado (`RN015`):** `pending_review_session_uid`, `timer_status`, `timer_mode`, `timer_target_ms`, `timer_started_wall_ms`, `timer_seg_start_elapsed_ms`, `timer_seg_start_wall_ms`, `timer_end_elapsed_ms`, `timer_end_wall_ms`, `timer_boot_count`, `timer_accum_focused_ms`, `timer_paused_remaining_ms`, `timer_completed_focus_in_round`, `timer_active_session_uid`.
- **Contexto ativo persistido (`SessionContext`):** `ctx_source_type`, `ctx_subject_id`, `ctx_subject_name`, `ctx_topic_id`, `ctx_topic_title`, `ctx_activity_id`, `ctx_activity_name`, `ctx_cycle_item_id`, `ctx_schedule_block_id`, `ctx_review_task_id`, `ctx_notes`, `ctx_enable_blocker`, `ctx_request_review`.
- **Migração v5:** `v5_topic_intervals_migrated` (`false` até commit do backfill).
- **Legada somente-leitura (v4→v5):** `default_review_intervals_csv`.
- **Removidas na v4:** `default_planning_mode`, `default_exam_weight`, `default_weight_multipliers_json`.

</details>

---

## 9. Fluxos e Diagramas

### 9.1 Navegação Principal (v5.1)

```mermaid
flowchart LR
    F["Foco (focus)"] -->|Iniciar / Pílula| SS["StartSessionSheet\nCiclo | Agenda | Revisão | Livre"]
    F -->|Card Meta diária| DG["DailyGoalDialog\n(- / + / digitação 1..50)"]
    F -->|Ícone / Long-press| TS["TimerSettingsSheet"]
    F -->|Fim natural do FOCUS| PS["PostSessionSheet\n(pending_post_summary = 1)"]
    PS -->|Revisão solicitada| RS["SimpleReviewSheet\n(grade 4×3 se vazio)"]

    E["Estudos (planner)\nSomente gestão"] --> A1["Disciplinas & Assuntos\n(24 cores + HSV)"]
    E --> A2["Ciclos"]
    E --> A3["Agendas"]
    E --> A4["Revisões\n(filtros + agrupamento)"]
    A4 -->|Toque no assunto| TRD["TopicReviewDetailSheet\n(sem botão Iniciar)"]

    M["Métricas (metrics)"] -->|Editar nota / Excluir| M
    C["Configurações (settings)"] --> B["Bloqueador local (blocker)"]
    C --> BK["Backup JSON (SAF v1–v5)"]
    C --> TH["Aparência"]
    C --> AT["Tipos de atividade"]
```

### 9.2 Ciclo de Sessão, Agendamento e Progressão Automática

```mermaid
sequenceDiagram
    actor U as Estudante
    participant F as FocusScreen
    participant SS as StartSessionSheet
    participant PC as PomodoroController
    participant DB as Room (withTransaction)
    participant PS as PostSessionSheet
    participant RS as SimpleReviewSheet

    U->>F: Toca "Iniciar" / pílula de contexto
    F->>SS: Abre (Ciclo | Agenda | Revisão | Livre)
    alt Estudo inicial com "Agendar revisão ao concluir"
        U->>SS: Seleciona assunto e marca checkbox
        SS->>PC: startSessionWithContext(ctx)
        PC->>DB: COMPLETED -> StudySession(pending_post_summary=1) + CycleItem + lastStudied
        PC->>PC: Pós-commit: grava pending_review_session_uid no DataStore
        DB-->>PS: Abre PostSessionSheet
        U->>PS: Toca "Confirmar datas de revisão"
        PS->>RS: Consulta topic.review_intervals_csv (se vazio, exibe grade 4×3)
        U->>RS: Confirma única data (hoje + L[0])
        RS->>DB: Insere ReviewTask(stage=0, interval=L[0], PENDING)
    else Sessão vinculada a ReviewTask (origem Revisão em Foco)
        PC->>DB: Transação única: StudySession(COMPLETED) + ReviewTask(COMPLETED) + se L não vazio e sem PENDING -> insere próxima (stage+1, completedDay + nextInterval)
    else Interrompida / Cancelada / Descartada
        PC->>DB: Se >= limiar: INTERRUPTED + CycleItem (sem Pomodoro, sem concluir/agendar revisão)
    end
```

### 9.3 Alteração de Intervalos por Assunto com Histórico

```mermaid
flowchart TD
    A["Estudos → Revisões\n(Atrasadas / Hoje / Todos)"] --> B["Assuntos agrupados por Disciplina\n(inclui assuntos sem intervalos)"]
    B --> C["Toque no assunto → TopicReviewDetailSheet"]
    C --> D["Grade 4×3 (1,3,5 | 7,10,14 | 20,28,30 | 60,90,120)"]
    D --> E{"Salvar nova seleção"}
    E -->|Vazia| F["review_intervals_csv = ''\nHistórico e pendente intactos;\nsem próxima automática"]
    E -->|1..12 opções| G["Deduplica, ordena e grava\nPendente atual mantém data e stage_index"]
    G --> H["Ao concluir pendente ou próximo estudo\n→ calcula stage_index + 1 na nova lista (ou L.last())"]
```

---

## 10. Estrutura Completa do Repositório

### 10.1 Resumo Estrutural (44 diretórios, 122 arquivos)
- **Código-fonte principal (`app/src/main/java`):** **58 arquivos Kotlin** (**15.440 linhas**) — raiz (2), `blocker/` (4), `data/` (12), `domain/` (5), `timer/` (6), `ui/` (29).
- **Testes JVM / Robolectric (`app/src/test/java`):** **21 arquivos Kotlin** (**7.111 linhas**, **121 `@Test`**) + `robolectric.properties`.
- **Teste instrumentado (`app/src/androidTest/java`):** **1 arquivo Kotlin** (22 linhas — template).
- **Schemas Room (`app/schemas/com.example.data.AppDatabase/`):** **4 arquivos** (`2.json`, `4.json`, `5.json`, `6.json`; `3.json` ausente).
- **Recursos (`app/src/main/res/`):** **22 arquivos** em 10 subdiretórios.
- **Configuração, Gradle, manifesto e documentação:** **15 arquivos** (`.env.example`, `.gitignore`, `README.md`, `build.gradle.kts`, `gradle.properties`, `gradlew`, `metadata.json`, `settings.gradle.kts`, `gradle/libs.versions.toml`, `gradle/wrapper/*`, `app/.gitignore`, `app/build.gradle.kts`, `app/proguard-rules.pro`, `app/src/main/AndroidManifest.xml`).
- **Excluídos do inventário por não serem código/arquitetura:** `.git` *(recriado localmente neste workspace após reinício do container)*, `.gradle`, `build`, `app/build`, `.idea`, `.kotlin`, `.aistudio`, `.build-outputs`, `.android-preview`, `.env` *(gerado pela plataforma e ignorado no `.gitignore`)* e `debug.keystore*`. *(A pasta `docs/` foi removida junto com o documento substituído `docs/ESPECIFICACAO_EDITALFOCO.md`.)*

### 10.2 Árvore de Diretórios (44 diretórios, 122 arquivos)

```text
.
├── .env.example
├── .gitignore
├── README.md
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── metadata.json
├── settings.gradle.kts
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
│       ├── gradle-wrapper.jar
│       └── gradle-wrapper.properties
└── app/
    ├── .gitignore
    ├── build.gradle.kts
    ├── proguard-rules.pro
    ├── schemas/
    │   └── com.example.data.AppDatabase/
    │       ├── 2.json
    │       ├── 4.json
    │       ├── 5.json
    │       └── 6.json
    └── src/
        ├── androidTest/
        │   └── java/com/example/
        │       └── ExampleInstrumentedTest.kt
        ├── test/
        │   ├── java/com/example/
        │   │   ├── DomainLogicTest.kt
        │   │   ├── EditalFocoCoverageTest.kt
        │   │   ├── EditalFocoRobolectricTest.kt
        │   │   ├── ExampleRobolectricTest.kt
        │   │   ├── ExampleUnitTest.kt
        │   │   ├── M2DaoCharacterizationTest.kt
        │   │   ├── M4BackupEdgeCasesTest.kt
        │   │   ├── P1MetricsAndStreakTest.kt
        │   │   ├── P2TimerTickIsolationTest.kt
        │   │   ├── P3InstalledAppsLazyLoadTest.kt
        │   │   ├── P4SessionKeysetPaginationTest.kt
        │   │   ├── P5ReviewOptimizationTest.kt
        │   │   ├── P6PendingSummaryIndexTest.kt
        │   │   ├── P7StreamingBackupTest.kt
        │   │   ├── PomodoroControllerTest.kt
        │   │   ├── PomodoroNaturalCompletionRegressionTest.kt
        │   │   ├── ReviewV5Test.kt
        │   │   ├── Stage7FeaturesTest.kt
        │   │   ├── StartSessionContextHelperTest.kt
        │   │   ├── StartSessionSheetCharacterizationTest.kt
        │   │   └── V51AdjustmentsTest.kt
        │   └── resources/
        │       └── robolectric.properties
        └── main/
            ├── AndroidManifest.xml
            ├── java/com/example/
            │   ├── EditalFocoApp.kt
            │   ├── MainActivity.kt
            │   ├── blocker/
            │   │   ├── AndroidBlockerCoordinator.kt
            │   │   ├── FocusGuardService.kt
            │   │   ├── FocusRedirectActivity.kt
            │   │   └── LocalDnsVpnService.kt
            │   ├── data/
            │   │   ├── AppDatabase.kt
            │   │   ├── CycleDao.kt
            │   │   ├── Daos.kt
            │   │   ├── Entities.kt
            │   │   ├── LocalBackupManager.kt
            │   │   ├── RepositoryMappers.kt
            │   │   ├── ReviewDao.kt
            │   │   ├── ScheduleDao.kt
            │   │   ├── SessionAndReviewRepositoryHelper.kt
            │   │   ├── SessionDao.kt
            │   │   ├── SettingsDataStore.kt
            │   │   └── StudyRepositoryImpl.kt
            │   ├── domain/
            │   │   ├── DateUtils.kt
            │   │   ├── DomainLogic.kt
            │   │   ├── DomainModels.kt
            │   │   ├── RepositoryContracts.kt
            │   │   └── SubjectColorPalette.kt
            │   ├── timer/
            │   │   ├── FocusNotificationDispatcher.kt
            │   │   ├── PomodoroController.kt
            │   │   ├── PomodoroSessionRecorder.kt
            │   │   ├── PomodoroSnapshotHelper.kt
            │   │   ├── Receivers.kt
            │   │   └── TimerFeedbackPlayer.kt
            │   └── ui/
            │       ├── components/
            │       │   ├── CommonComponents.kt
            │       │   ├── ReviewIntervalsGrid.kt
            │       │   ├── SimpleReviewSheet.kt
            │       │   ├── StartSessionContextHelper.kt
            │       │   ├── StartSessionSheet.kt
            │       │   ├── SubjectColorPicker.kt
            │       │   └── TopicReviewDetailSheet.kt
            │       ├── navigation/
            │       │   └── EditalFocoAppUI.kt
            │       ├── screens/
            │       │   ├── FocusBlockerScreen.kt
            │       │   ├── FocusScreen.kt
            │       │   ├── MetricsScreen.kt
            │       │   ├── ReviewsScreen.kt
            │       │   ├── SettingsScreen.kt
            │       │   ├── blocker/
            │       │   │   └── BlockerRulesTabs.kt
            │       │   ├── focus/
            │       │   │   ├── FocusDialogs.kt
            │       │   │   ├── FocusSummarySection.kt
            │       │   │   ├── FocusTimerSection.kt
            │       │   │   └── PostSessionSheet.kt
            │       │   ├── metrics/
            │       │   │   └── MetricsDialogs.kt
            │       │   └── planner/
            │       │       ├── CatalogDialogs.kt
            │       │       ├── CyclesTab.kt
            │       │       ├── PlannerDialogs.kt
            │       │       ├── PlannerScreen.kt
            │       │       ├── SchedulesTab.kt
            │       │       └── SubjectsTab.kt
            │       ├── theme/
            │       │   ├── Color.kt
            │       │   ├── Theme.kt
            │       │   └── Type.kt
            │       └── viewmodel/
            │           └── MainViewModel.kt
            └── res/
                ├── drawable/
                │   ├── ic_editalfoco_fg.png
                │   ├── ic_launcher_background.xml
                │   └── ic_launcher_foreground.xml
                ├── font/
                │   ├── inter.ttf
                │   └── plus_jakarta_sans.ttf
                ├── mipmap-anydpi-v26/
                │   ├── ic_launcher.xml
                │   └── ic_launcher_round.xml
                ├── mipmap-hdpi/
                │   ├── ic_launcher.png
                │   └── ic_launcher_round.png
                ├── mipmap-mdpi/
                │   ├── ic_launcher.png
                │   └── ic_launcher_round.png
                ├── mipmap-xhdpi/
                │   ├── ic_launcher.png
                │   └── ic_launcher_round.png
                ├── mipmap-xxhdpi/
                │   ├── ic_launcher.png
                │   └── ic_launcher_round.png
                ├── mipmap-xxxhdpi/
                │   ├── ic_launcher.png
                │   └── ic_launcher_round.png
                ├── values/
                │   ├── colors.xml
                │   ├── strings.xml
                │   └── themes.xml
                └── xml/
                    ├── backup_rules.xml
                    └── data_extraction_rules.xml
```

### 10.3 Inventário Detalhado por Diretório (122 arquivos)

<details open>
<summary><strong>Configuração, Gradle, Schemas e Manifesto (19 arquivos)</strong></summary>

#### Raiz (`.`) — 8 arquivos
| Arquivo | Tamanho | Resumo e conteúdo principal |
| :--- | :---: | :--- |
| `.env.example` | 7L | Template comentado para `GEMINI_API_KEY` (não utilizado pelo app offline-first; Secrets Gradle Plugin aponta para este arquivo como padrão). |
| `.gitignore` | 19L | Ignora artefatos de build/IDE/ambiente (`*.iml`, `.gradle`, `.kotlin`, `/local.properties`, `/.idea/*`, `/build`, `.env`, `debug.keystore`, `.android-preview/`). |
| `README.md` | doc | Fonte única de verdade consolidada do projeto (estado v5.1, SPEC, arquitetura, testes, rastreabilidade, histórico e roadmap). |
| `build.gradle.kts` | 8L | Declaração raiz dos plugins Gradle (`android.application`, `kotlin.compose`, `google.devtools.ksp`, `secrets`, `google.services`) com `apply false`. |
| `gradle.properties` | 28L | Configurações globais JVM/Gradle (`-Xmx4g`, `org.gradle.parallel`, `nonTransitiveRClass`, cache de build/configuração, `workers.max=4`, estilo Kotlin `official`). |
| `gradlew` | 8,5 KB | Script shell do Gradle Wrapper. |
| `metadata.json` | 6L | Metadados de plataforma (`name = "EditalFoco"`, `description`, `requestFramePermissions = []`, `majorCapabilities`). *Dívida:* descrição ainda cita *"concursos"* e *"revisões híbridas"*. |
| `settings.gradle.kts` | 27L | Repositórios (`google`, `mavenCentral`, `gradlePluginPortal`), toolchain foojay `1.0.0`, `rootProject.name = "EditalFoco"` e módulo `:app`. |

#### `gradle/` e `gradle/wrapper/` — 3 arquivos
| Arquivo | Tamanho | Resumo e conteúdo principal |
| :--- | :---: | :--- |
| `gradle/libs.versions.toml` | 104L | Catálogo central de versões (`[versions]`, `[libraries]`, `[plugins]`), com Compose BOM `2026.06.01`, Room `2.7.0`, DataStore `1.1.7`, Navigation `2.8.9`, Robolectric `4.16.1`, AGP `9.1.1`, Kotlin `2.4.21` e entradas comentadas (Firebase, WorkManager). |
| `gradle/wrapper/gradle-wrapper.jar` | 46 KB | Binário executável do Gradle Wrapper. |
| `gradle/wrapper/gradle-wrapper.properties` | 7L | Fixa `gradle-9.3.1-bin.zip`, timeout `10000 ms` e validação de URL. |

#### `app/` — 3 arquivos
| Arquivo | Tamanho | Resumo e conteúdo principal |
| :--- | :---: | :--- |
| `app/.gitignore` | 1L | Ignora `/build` dentro do módulo `:app`. |
| `app/build.gradle.kts` | 148L | Config do módulo Android (`namespace = "com.example"`, `applicationId = "com.aistudio.editalfoco.kqzmtv"`, `compileSdk/targetSdk = 37`, `minSdk = 24`, Java `11`, `signingConfigs`, `compose`/`buildConfig`, `room.schemaLocation`, `unitTests.isIncludeAndroidResources = true`), dependências ativas e opcionais comentadas. |
| `app/proguard-rules.pro` | 21L | Regras padrão ProGuard/R8 (apenas comentários; `isMinifyEnabled = false`). |

#### `app/schemas/com.example.data.AppDatabase/` — 4 arquivos
| Arquivo | Tamanho | Resumo e conteúdo principal |
| :--- | :---: | :--- |
| `2.json` | 37,1 KB | Schema Room **v2** — 13 tabelas, `identityHash = 48ce0764532447071dc54ba570e09c56`. |
| `4.json` | 28,9 KB | Schema Room **v4** — 10 tabelas, `identityHash = c12949b640263908db8e74fce46a353e`. |
| `5.json` | 29,2 KB | Schema Room **v5** — 10 tabelas (`topics.review_intervals_csv`), `identityHash = 523a39ac9945fbf2bae84c10328febe7`. *(`3.json` ausente em disco.)* |
| `6.json` | 29,2 KB | Schema Room **v6** (`P6`) — 10 tabelas, mesmo `identityHash = 523a39ac9945fbf2bae84c10328febe7` (índice parcial fora de `@Entity`). |

#### `app/src/main/` — 1 arquivo
| Arquivo | Tamanho | Resumo e conteúdo principal |
| :--- | :---: | :--- |
| `AndroidManifest.xml` | 88L | Declara permissões (`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `PACKAGE_USAGE_STATS`, `SYSTEM_ALERT_WINDOW`), `<queries>` e componentes: `EditalFocoApp`, `MainActivity`, `FocusRedirectActivity`, `FocusGuardService`, `LocalDnsVpnService` (`android:permission="android.permission.BIND_VPN_SERVICE"`), `BootRecoveryReceiver` e `TimerAlarmReceiver`. |

</details>

<details>
<summary><strong>Código-fonte principal Kotlin (58 arquivos, 15.440 linhas)</strong></summary>

#### `app/src/main/java/com/example/` — 2 arquivos
| Arquivo | Linhas | Classes / Funções principais e responsabilidade |
| :--- | :---: | :--- |
| `EditalFocoApp.kt` | 51L | `AppContainer` (DI manual: `AppDatabase`, `SettingsDataStore`, `LocalBackupManager`, `StudyRepositoryImpl`, `FocusNotificationDispatcher`, `AndroidBlockerCoordinator`, `PomodoroController`); `EditalFocoApp` (`Application`, cria canais e atualiza status do bloqueador em `IO`), `hasContainer()`. |
| `MainActivity.kt` | 42L | `MainActivity` (`ComponentActivity`): `enableEdgeToEdge()`, observa `settings.themeMode`, trata extra `open_tab` (`onCreate`/`onNewIntent`) e renderiza `EditalFocoTheme { EditalFocoAppUI(...) }`. |

#### `app/src/main/java/com/example/blocker/` — 4 arquivos
| Arquivo | Linhas | Classes / Funções principais e responsabilidade |
| :--- | :---: | :--- |
| `AndroidBlockerCoordinator.kt` | 195L | `BlockerModeResolver.resolve(...)` e `AndroidBlockerCoordinator` (`refreshStatus`, `activateDuringFocus`, `deactivate`, `setRedirectModeEnabled`, `queryLaunchableApps`). |
| `FocusGuardService.kt` | 156L | `FocusGuardService` (foreground service `specialUse`): monitora app em primeiro plano via `UsageStatsManager`, dispara aviso *heads-up* ou `FocusRedirectActivity`. |
| `FocusRedirectActivity.kt` | 258L | `FocusRedirectActivity` (`singleInstance`, coleta `controller.tick`) e composable `RedirectScreen` (tempo restante ao vivo via `pomodoroTick` opcional, disciplina/assunto e pausar/voltar). |
| `LocalDnsVpnService.kt` | 344L | `DnsUpstreamResolver` (`filterUsableIpv4Servers`, `selectUpstreams`, `readSystemDnsServers`), `ParsedUdpPacket`, `DnsPacketCodec` (`parseIpv4UdpDns`, `extractQueryDomain`, `buildNxDomainResponse`, `buildIpv4UdpReply`) e `LocalDnsVpnService` (`NXDOMAIN` local para bloqueados + encaminhamento upstream). |

#### `app/src/main/java/com/example/data/` — 12 arquivos
| Arquivo | Linhas | Classes / Funções principais e responsabilidade |
| :--- | :---: | :--- |
| `AppDatabase.kt` | 357L | `AppDatabase` (**v6**, `exportSchema = true`, `DB_NAME = "editalfoco.db"`): 8 DAOs, `MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`, `MIGRATION_4_5`, `MIGRATION_5_6`, `runV5ReviewIntervalsBackfill()`, `createPartialIndices()` (`idx_review_tasks_unique_pending` + `idx_study_sessions_pending_summary`), `build()` e `ensureDefaults()`. |
| `CycleDao.kt` | 82L | `CycleDao` (extraído de `PlanAndSessionDaos.kt` em `M2`): ciclos, ponteiro, ordem e ativação de itens (`observeCycles`, `observeActiveCycle`, `getItemsSync`, `nextSortOrder`, `updatePointer`, `updateItemOrder`, `deactivateAllCycles`, `activateCycle`, CRUD). |
| `Daos.kt` | 244L | Projeções (`SubjectWithStatsRow`, `SubjectMetricRow`, `SessionTimestampRow`, `CycleItemRow`, `ScheduleBlockRow`, `ReviewTaskRow`, `TopicReviewSummaryRow`, `StudySessionRow`) e DAOs `SubjectDao` (`observeChanged`), `TopicDao` (`updateReviewIntervals`, `backfillEmptyReviewIntervals`), `ActivityTypeDao` e `BlockRuleDao`. |
| `Entities.kt` | 283L | `AppTypeConverters` e as 10 entidades Room: `SubjectEntity`, `TopicEntity` (`review_intervals_csv`), `ActivityTypeEntity`, `StudyCycleEntity`, `CycleItemEntity`, `WeeklyScheduleEntity`, `ScheduleBlockEntity`, `ReviewTaskEntity`, `StudySessionEntity` e `BlockRuleEntity`. |
| `LocalBackupManager.kt` | 647L | `BackupSummary` e `LocalBackupManager` (`CURRENT_SCHEMA_VERSION = 5`, `tempDir`, exclusivamente `exportToStream`/`importFromStream`): exportação em snapshot único `useReaderConnection` + `DEFERRED` + `usePrepared()` gravada em arquivo temporário antes da cópia ao stream SAF; importação em 2 passes (`INSERT OR ABORT`, `PRAGMA defer_foreign_keys = ON` + `PRAGMA foreign_key_check` pré-commit) compatível com `v1–v5`. ***Acima de 500 linhas.*** |
| `RepositoryMappers.kt` | 140L | Mapeadores *entity/row → domínio* para todas as entidades/projeções (incl. `TopicReviewSummaryRow`). |
| `ReviewDao.kt` | 119L | `ReviewDao` (extraído de `PlanAndSessionDaos.kt` em `M2`): `observeTasks`, `observePendingTasks`, `observePendingDueDaysForTopic`, `observeTopicReviewSummaries`, `observeTasksForTopic`, `observePendingCount`, `getPendingCountSync`, `completeTaskIfPending`, `countPendingForTopic`, `insertTaskIgnore`, `updateTaskDueDate`, `updateTaskStatus`, `deleteTaskById`. |
| `ScheduleDao.kt` | 80L | `ScheduleDao` (extraído de `PlanAndSessionDaos.kt` em `M2`): agendas semanais e blocos ordenados por dia/horário (`observeSchedules`, `observeActiveSchedule`, `getBlocksSync`, `observeBlocks`, `nextSortOrder`, `deactivateAllSchedules`, `activateSchedule`, CRUD). |
| `SessionAndReviewRepositoryHelper.kt` | 430L | `SessionAndReviewRepositoryHelper`: `observeSessions`, `getSessionsPage`, `observeMetricsInvalidation`, `recordSessionAndAdvanceIdempotent`, `advanceCycleProgressInternal`, `markPostSummaryCompleted`, `dismissPostSummaryPermanently`, `computeMetrics` (SQL), `computeStreak` (keyset progressivo sem `LIMIT` fixo), consultas específicas de revisão (`observePendingReviewTasks`, `observePendingDueDaysForTopic`, `observeTopicReviewSummaries`, `observeReviewTasksForTopic`), `saveSelectedReviews`, `completeReviewTask` (progressão `stage_index + 1`), `snoozeReviewTask`, `skipReviewTask`, `deleteReviewTask`. |
| `SessionDao.kt` | 365L | `SessionDao` (extraído de `PlanAndSessionDaos.kt` em `M2`): `observeSessionsAll`/`InRange`, `observeChanged`, agregação SQL `getSubjectMetricsAll`/`InRange`, streak keyset `getFocusTimestampsFirstPage`/`After`, 8 queries keyset `getSessionsPage*`, `observePendingPostSummary`, `findBySessionUid`, `completePostSummary`, `clearPendingPostSummary`, `updateNotes`, `deleteById`. |
| `SettingsDataStore.kt` | 270L | `SettingsDataStore` (`editalfoco_prefs`): `UserSettings`, `ActiveTimerSnapshot`, `v5_topic_intervals_migrated`, `getLegacyDefaultReviewIntervalsCsv`, `setPendingReviewSessionUid`, `updatePomodoroConfig`, `updateThemeMode`, `updateAutoEnableBlocker`, `updateRedirectModeEnabled`, `restoreSuggestedDefaults`. |
| `StudyRepositoryImpl.kt` | 414L | `StudyRepositoryImpl`: implementação de `StudyRepository` unindo DAOs, `withTransaction`, validações de domínio e delegação ao `SessionAndReviewRepositoryHelper` (incl. `getSessionsPage`, `observeMetricsInvalidation` e fluxos específicos de revisão `P5`). |

#### `app/src/main/java/com/example/domain/` — 5 arquivos
| Arquivo | Linhas | Classes / Funções principais e responsabilidade |
| :--- | :---: | :--- |
| `DateUtils.kt` | 192L | `DateUtils`: conversões `epochDay`/millis, formatação BR (`dd/MM/yyyy`, `dd/MM`, `HH:mm`, `mm:ss`, duração humana), parsers seguros e rótulos de semana. |
| `DomainLogic.kt` | 292L | `DomainNormalizer` (chaves, domínios, além de `parseIntervalsCsv`/`formatIntervalsCsv` legados `1..730`), `PomodoroValidation`, `CycleProgressionCalculator`, `TimerRecoveryCalculator`, `ReviewSequenceCalculator` (12 opções fixas, fallback `"1,7,28,60"`, `initialDraft`, `nextDraftAfterCompletion` com guarda de lista vazia, `previewSequence`) e `StudyStreakCalculator`. |
| `DomainModels.kt` | 340L | 11 enums (`TopicStatus`, `SessionMode`, `SessionStatus`, `SessionSourceType`, `ReviewStatus`, `ReviewMigrationState`, `BlockTargetType`, `BlockerEnforcementMode`, `TimerStatus`, `ThemeMode`, `MetricsPeriod`), 24 modelos (incl. `TopicReviewSummary`, `PomodoroTick`, `PomodoroConfig`, `UserSettings`, `Subject`, `Topic`, etc.) e `DomainValidationException`. |
| `RepositoryContracts.kt` | 105L | Interfaces `StudyRepository` (incl. `getSessionsPage`, `observeMetricsInvalidation` e fluxos específicos de revisão `P5`) e `BlockerCoordinator`. |
| `SubjectColorPalette.kt` | 127L | `SubjectColorPalette` (v5.1): 5 tokens legados, 24 `#RRGGBB` predefinidos, conversões `parseHexRgb`/`rgbToHex`/`hsvToRgb`/`rgbToHsv` e helpers WCAG (`relativeLuminance`, `contrastRatio`, `bestForegroundRgb`, `needsBoundaryOutline`, `boundaryOutlineRgb`). |

#### `app/src/main/java/com/example/timer/` — 6 arquivos
| Arquivo | Linhas | Classes / Funções principais e responsabilidade |
| :--- | :---: | :--- |
| `FocusNotificationDispatcher.kt` | 201L | `FocusNotificationChannels` (3 canais, permissão, `mainActivityIntent`, `scheduleTimerEndAlarm`, `cancelTimerEndAlarm`) e `FocusNotificationDispatcher` (`showRunningTimer`, `cancelRunningTimer`, `showSessionFinished`, `showDistractionAlert`). |
| `PomodoroController.kt` | 525L | `PomodoroController`: máquina de estados do timer (`state: StateFlow<PomodoroState>`, `tick: StateFlow<PomodoroTick>` isolado para o loop de `500 ms`, `recoverFromPersistence`, `selectMode`, `confirmModeSwitch`, `confirmSkipFocus`, `updateContext`, `startWithContext`, `togglePlayPause`, `skipCurrent`, `stopAndRecord`, `dismissFinishedBanner`, `toggleBlockerDuringSession`). ***Acima de 500 linhas.*** |
| `PomodoroSessionRecorder.kt` | 186L | `PomodoroSessionRecorder`: builders de snapshot (`buildRunningSnapshot`, `buildIdleSnapshot`, `buildPausedSnapshot`, `buildResumedSnapshot`), `recordInterruptedIfEligible` e `recordCompletedFocus` (`pending_review_session_uid` pós-commit). |
| `PomodoroSnapshotHelper.kt` | 71L | `PomodoroSnapshotHelper`: `currentBootCount`, `computeSegmentElapsed`, `elapsedFocusedSeconds`, `nextModeAfter`, `shouldKeepBlockerActive`, `contextLabel`. |
| `Receivers.kt` | 37L | `BootRecoveryReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`) e `TimerAlarmReceiver`. |
| `TimerFeedbackPlayer.kt` | 58L | `TimerFeedbackPlayer.playCompletion(...)`: som do sistema e vibração compatível com API 24–37. |

#### `app/src/main/java/com/example/ui/components/` — 7 arquivos
| Arquivo | Linhas | Composables / Funções principais e responsabilidade |
| :--- | :---: | :--- |
| `CommonComponents.kt` | 258L | `subjectAccentColor` (`#RRGGBB` exato + 5 tokens legados), `Color.toRgbInt`, `contrastingIconColor`, `adaptiveOutlineColor`, `SubjectColorDot`, `activityIcon`, `QuietCard`, `SectionHeader`, `EmptyStateView`, `ConfirmDeleteDialog`, `StatusBadge`. |
| `ReviewIntervalsGrid.kt` | 203L | `formatIntervalLabel`, `ReviewIntervalsGrid` (4×3, 12 opções fixas, alvos `>= 48.dp`) e `ReviewMigrationGate` (gating `PENDING`/`FAILED`). |
| `SimpleReviewSheet.kt` | 366L | `SimpleReviewSheet`: confirmação da primeira revisão pós-sessão; observa datas pendentes sob demanda por `topicId` (`observePendingDueDays`, mantendo `existingTasks` opcional para compatibilidade de testes) e exibe grade 4×3 para assunto sem intervalos. |
| `StartSessionContextHelper.kt` | 254L | `StartSessionDraft` e `StartSessionContextHelper` (extraído em `M3`, Kotlin puro sem Compose): `isLockedReview`, `initialDraft`, `canConfirm`, transições de origem/disciplina/assunto/atividade e `buildContext`, preservando integralmente regras existentes. |
| `StartSessionSheet.kt` | 483L | `StartSessionSheet`: único ponto de entrada para sessões (aberto exclusivamente de `Foco`), com `Ciclo \| Agenda \| Revisão \| Livre`, delegando regras/transições ao `StartSessionContextHelper` e mantendo `DateUtils.todayEpochDay()` sem `remember`. |
| `SubjectColorPicker.kt` | 487L | `SubjectColorSwatchButton`, `SubjectColorGridDialog` (24+1 visual, sem nomes/HEX/RGB) e `CustomColorPickerDialog` (gradiente 2D S/V + barra de matiz em `Canvas`, prévia, Confirmar/Cancelar). |
| `TopicReviewDetailSheet.kt` | 357L | `TopicReviewDetailSheet`: virtualizado em `LazyColumn` (sem keyset interno), grade 4×3, prévia textual, próxima pendência (*Concluir*, *Adiar*, *Ignorar*, *Excluir* — sem `"Iniciar"`), contador e histórico. |

#### `app/src/main/java/com/example/ui/navigation/` — 1 arquivo
| Arquivo | Linhas | Classes / Composables principais e responsabilidade |
| :--- | :---: | :--- |
| `EditalFocoAppUI.kt` | 337L | `Routes` (`focus`, `planner`, `metrics`, `settings`, `blocker`), `EditalFocoAppUI` (`NavigationBar`/`NavigationRail`, `NavHost`, sheets globais, encaminhamento de `viewModel.timerTick` sem coletar, coleta de `observePendingReviewTasks()` somente com `StartSessionSheet` aberto, snackbars), `maybeRequestNotificationPermission`, `navigateToTab`. |

#### `app/src/main/java/com/example/ui/screens/` — 5 arquivos
| Arquivo | Linhas | Composables / Funções principais e responsabilidade |
| :--- | :---: | :--- |
| `FocusBlockerScreen.kt` | 458L | `FocusBlockerScreen` e `BlockerStatusOverview` (4 camadas, DNS upstream, conflito VPN/DNS privado, permissões, `autoEnableBlockerOnFocus`, disparo sob demanda `ensureInstalledAppsLoaded`). |
| `FocusScreen.kt` | 416L | `FocusScreen` e `requestModeChange` (`HorizontalPager` sincronizado ao seletor `Foco`/`Curta`/`Longa`, confirmações, encaminha `timerTickFlow` opcional sem coletar, timer e resumo diário). |
| `MetricsScreen.kt` | 372L | `MetricsScreen` (período, 3 KPIs, barras `Canvas` com `#RRGGBB` exato e contorno auxiliar adaptativo, histórico com paginação infinita keyset via `LazyListState` + `snapshotFlow` e filtro SQL por disciplina). |
| `ReviewsScreen.kt` | 407L | `ReviewsSectionContent` (`ReviewMigrationGate`, projeção SQL agregada `observeTopicReviewSummaries(today)` com atualização de `today` em `ON_RESUME`, filtros *Atrasadas*/*Hoje*/*Todos*, agrupamento por disciplina e `TopicReviewDetailSheet` observando tarefas do assunto apenas quando aberto, sem botão Iniciar). |
| `SettingsScreen.kt` | 387L | `SettingsScreen` (tema, link para `Bloqueador local`, tipos de atividade e backup JSON via SAF transmitindo `OutputStream`/`InputStream` sem materializar `String`/`ByteArray`). |

#### `app/src/main/java/com/example/ui/screens/blocker/` — 1 arquivo
| Arquivo | Linhas | Composables principais e responsabilidade |
| :--- | :---: | :--- |
| `BlockerRulesTabs.kt` | 326L | `BlockedAppsTab`, `BlockedSitesTab`, `AppPickerDialog` e `AppPickerContent` (estados carregando/vazio/busca vazia/carregado e botão `"Atualizar"`). |

#### `app/src/main/java/com/example/ui/screens/focus/` — 4 arquivos
| Arquivo | Linhas | Composables principais e responsabilidade |
| :--- | :---: | :--- |
| `FocusDialogs.kt` | 451L | `ConfirmModeSwitchDialog`, `ConfirmStopDialog`, `ConfirmSkipFocusDialog`, `TimerSettingsSheet`, `ConfirmRestoreDefaultsDialog`. |
| `FocusSummarySection.kt` | 257L | `FocusTodaySummarySection` (card **Meta diária** clicável) e `DailyGoalDialog` (`-`/`+`, campo fixo `96.dp`, `1..50`). |
| `FocusTimerSection.kt` | 250L | `FocusTimerSection` (coleta `timerTickFlow` apenas na página ativa, anel `Canvas`, `TimerTextStyle`, controles e contexto). |
| `PostSessionSheet.kt` | 194L | `PostSessionSheet` (`pending_post_summary = 1`, anotação e destaque **Confirmar datas de revisão**). |

#### `app/src/main/java/com/example/ui/screens/metrics/` — 1 arquivo
| Arquivo | Linhas | Composables principais e responsabilidade |
| :--- | :---: | :--- |
| `MetricsDialogs.kt` | 57L | `EditSessionNoteDialog`. |

#### `app/src/main/java/com/example/ui/screens/planner/` — 6 arquivos
| Arquivo | Linhas | Composables principais e responsabilidade |
| :--- | :---: | :--- |
| `CatalogDialogs.kt` | 120L | `SubjectFormDialog` (usa `SubjectColorSwatchButton`, alternando limpo para `SubjectColorGridDialog`) e `TopicFormDialog`. |
| `CyclesTab.kt` | 318L | `CyclesSectionContent` (sem botão de iniciar sessão). |
| `PlannerDialogs.kt` | 303L | `CycleFormDialog`, `CycleItemFormDialog`, `ScheduleFormDialog`, `ScheduleBlockFormDialog` e `DuplicatePlanDialog`. |
| `PlannerScreen.kt` | 215L | `PlannerScreen` (4 acordeões independentes, sem `onStartContext`). |
| `SchedulesTab.kt` | 332L | `SchedulesSectionContent` (sem botão de iniciar sessão). |
| `SubjectsTab.kt` | 336L | `SubjectsSectionContent` (`SubjectColorDot`, sem botão de iniciar sessão e sem coleta global de `review_tasks`). |

#### `app/src/main/java/com/example/ui/theme/` — 3 arquivos
| Arquivo | Linhas | Declarações principais e responsabilidade |
| :--- | :---: | :--- |
| `Color.kt` | 79L | Paleta Material 3 clara/escura e tokens semânticos `StatusAmber*`. |
| `Theme.kt` | 153L | `EditalFocoLightColorScheme`, `EditalFocoDarkColorScheme`, `AppShapes`, `SemanticColors`, `LocalSemanticColors`, `EditalFocoTheme`. |
| `Type.kt` | 116L | `DisplayFontFamily` (`plus_jakarta_sans.ttf`), `BodyFontFamily` (`inter.ttf`), `TimerTextStyle` (`tnum`, `54.sp`), `AppTypography`. |

#### `app/src/main/java/com/example/ui/viewmodel/` — 1 arquivo
| Arquivo | Linhas | Classes / Funções principais e responsabilidade |
| :--- | :---: | :--- |
| `MainViewModel.kt` | 537L | `MainViewModel` (`AndroidViewModel`), `InstalledAppsUiState`, `SessionHistoryState`: `StateFlow`s (incl. `timerTick` e `sessionHistory` paginado sem `sessions`/`reviewTasks` ilimitados), `observeMetricsInvalidation().conflate()`, `ensureInstalledAppsLoaded`/`refreshInstalledApps`, `selectHistorySubjectFilter`, `loadNextSessionsPage`, fluxos sob demanda de revisões (`observePendingReviewTasks`, `observePendingDueDaysForTopic`, `observeTopicReviewSummaries`, `observeReviewTasksForTopic`), `retryReviewIntervalsMigration`, controle do timer/contexto/pós-sessão, CRUD completo, revisões, métricas, bloqueador, preferências, backup SAF em streaming (`exportBackupToStream`/`importBackupFromStream`) e snackbars. ***Acima de 500 linhas.*** |

</details>

<details>
<summary><strong>Recursos Android (<code>app/src/main/res/</code> — 22 arquivos em 10 subdiretórios)</strong></summary>

| Subdiretório / Arquivo | Tamanho | Resumo e conteúdo principal |
| :--- | :---: | :--- |
| `drawable/ic_editalfoco_fg.png` | 408 KB | Arte rasterizada do primeiro plano do ícone adaptativo. |
| `drawable/ic_launcher_background.xml` | 5L | Fundo sólido `#255566` do ícone adaptativo. |
| `drawable/ic_launcher_foreground.xml` | 8L | `layer-list` centralizando `@drawable/ic_editalfoco_fg` em `64dp`. |
| `font/inter.ttf` | 66 KB | Fonte local *Inter* (`BodyFontFamily`). |
| `font/plus_jakarta_sans.ttf` | 29 KB | Fonte local *Plus Jakarta Sans* (`DisplayFontFamily`, `TimerTextStyle`). |
| `mipmap-anydpi-v26/ic_launcher.xml` | 6L | Ícone adaptativo padrão (`background`, `foreground`, `monochrome`). |
| `mipmap-anydpi-v26/ic_launcher_round.xml` | 6L | Ícone adaptativo redondo. |
| `mipmap-mdpi/ic_launcher.png` | 3,4 KB | Ícone legado `mdpi`. |
| `mipmap-mdpi/ic_launcher_round.png` | 4,1 KB | Ícone legado redondo `mdpi`. |
| `mipmap-hdpi/ic_launcher.png` | 6,0 KB | Ícone legado `hdpi`. |
| `mipmap-hdpi/ic_launcher_round.png` | 7,3 KB | Ícone legado redondo `hdpi`. |
| `mipmap-xhdpi/ic_launcher.png` | 9,0 KB | Ícone legado `xhdpi`. |
| `mipmap-xhdpi/ic_launcher_round.png` | 11 KB | Ícone legado redondo `xhdpi`. |
| `mipmap-xxhdpi/ic_launcher.png` | 17 KB | Ícone legado `xxhdpi`. |
| `mipmap-xxhdpi/ic_launcher_round.png` | 20 KB | Ícone legado redondo `xxhdpi`. |
| `mipmap-xxxhdpi/ic_launcher.png` | 27 KB | Ícone legado `xxxhdpi`. |
| `mipmap-xxxhdpi/ic_launcher_round.png` | 33 KB | Ícone legado redondo `xxxhdpi`. |
| `values/colors.xml` | 10L | Cores XML legadas do template (`purple_*`, `teal_*`, `black`, `white`). Não usadas pelo Compose. |
| `values/strings.xml` | 60L | Strings PT-BR (`app_name`, `nav_*`, `action_*`, `mode_*`, `cd_*`, `channel_*`, `notif_*`, `redirect_*`). |
| `values/themes.xml` | 5L | Estilo base `Theme.EditalFoco` (`android:Theme.DeviceDefault.NoActionBar`). |
| `xml/backup_rules.xml` | 13L | Regras de Auto Backup (API `< 31`, modelo comentado). |
| `xml/data_extraction_rules.xml` | 19L | Regras de extração/backup (API `>= 31`, modelo comentado). |

</details>

<details>
<summary><strong>Testes Automatizados (23 arquivos: 21 unit/Robolectric + 1 recurso + 1 instrumentado)</strong></summary>

| Arquivo | Tamanho / Testes | Resumo e cobertura |
| :--- | :---: | :--- |
| `app/src/test/java/com/example/DomainLogicTest.kt` | 214L · 11 `@Test` | Normalização/matching de domínios, intervalos, `ReviewSequenceCalculator` (`CT047`/`CT049`–`CT051`), `StudyStreakCalculator` (`RN016`), `CycleProgressionCalculator`, `TimerRecoveryCalculator`, `PomodoroValidation`, `DateUtils`, `DnsPacketCodec`. |
| `app/src/test/java/com/example/EditalFocoCoverageTest.kt` | 397L · 6 `@Test` | Recuperação pós-crash (`CT037`/`CT044`), `StartSessionSheet` (`CT010`/`CT032`/`CT034`), `PostSessionSheet` (`CT040`), 4 acordeões em `Estudos` (`CT045`), navegação e métricas (`CT003`/`CT018`). |
| `app/src/test/java/com/example/EditalFocoRobolectricTest.kt` | 618L · 16 `@Test` | Room + Robolectric + UI: seed, unicidade/RESTRICTs, regras de bloqueio, idempotência (`CT036`), `INTERRUPTED` (`CT038`), `pending_post_summary` (`CT040`), `MANUAL` legada (`CT014`), tipos de atividade (`CT007`), `MIGRATION_1_2`, alternância de modos em `FocusScreen` e `DailyGoalDialog`. |
| `app/src/test/java/com/example/ExampleRobolectricTest.kt` | 21L · 1 `@Test` | Smoke test Robolectric (`read string from context`). |
| `app/src/test/java/com/example/ExampleUnitTest.kt` | 16L · 1 `@Test` | Smoke test JUnit (`addition_isCorrect`). |
| `app/src/test/java/com/example/M2DaoCharacterizationTest.kt` | 304L · 4 `@Test` | Suíte `M2` de caracterização dos 4 DAOs (`ScheduleDao`, `CycleDao` e lacunas diretas de `ReviewDao`/`SessionDao`), validada antes e depois da divisão em 4 arquivos (**`4/4` aprovados**, zero avisos). |
| `app/src/test/java/com/example/M4BackupEdgeCasesTest.kt` | 346L · 4 `@Test` | Suíte `M4` de borda de `LocalBackupManager`: coerção/tipos inválidos/`null` vs. `{}`/chaves desconhecidas em `SettingsPayload`, rejeição de `schemaVersion` 0/6 e `"tables"`/colunas malformadas com rollback, ciclo de vida de dupla abertura de `openInput()` (sucesso, falha na 2ª abertura e falha mid-read) e cancelamento cooperativo em `copyFileToStream()` (**`4/4` aprovados**, zero avisos). |
| `app/src/test/java/com/example/P1MetricsAndStreakTest.kt` | 344L · 5 `@Test` | Suíte `P1`: equivalência de métricas em todos os períodos, streak `RN016` (fusos, DST, ano bissexto, multi-lote sem `LIMIT` fixo), invalidação reativa Room e `EXPLAIN QUERY PLAN`. |
| `app/src/test/java/com/example/P2TimerTickIsolationTest.kt` | 202L · 3 `@Test` | Suíte `P2`: `_state` não reemite durante ticks de `500 ms`, pausa/parada/bloqueador preservados, `FocusScreen` e `RedirectScreen` atualizados via `PomodoroTick`. |
| `app/src/test/java/com/example/P3InstalledAppsLazyLoadTest.kt` | 168L · 4 `@Test` | Suíte `P3`: `0` chamadas em `MainViewModel.init`, carga na 1ª abertura, cache sem chamadas redundantes, refresh explícito e `AppPickerContent` (estados carregando/vazio/busca vazia/carregado/seleção). |
| `app/src/test/java/com/example/P4SessionKeysetPaginationTest.kt` | 315L · 4 `@Test` | Suíte `P4`: desempate em timestamps empatados, 4 combinações de filtro, paginação/mutações/troca rápida de filtro e período no `MainViewModel` e `EXPLAIN QUERY PLAN` das 8 consultas keyset. |
| `app/src/test/java/com/example/P5ReviewOptimizationTest.kt` | 358L · 5 `@Test` | Suíte `P5`: `observePendingReviewTasks` (`PENDING` + ordenação), `observePendingDueDaysForTopic` + duplicidade em `SimpleReviewSheet`, `observeTopicReviewSummaries` (filtros, dupla pendência atrasada+hoje, rollover de `today`), `observeReviewTasksForTopic` + virtualização `LazyColumn` com `1.000` itens e `EXPLAIN QUERY PLAN`. |
| `app/src/test/java/com/example/P6PendingSummaryIndexTest.kt` | 353L · 4 `@Test` | Suíte `P6`: casos vazio/único/múltiplos/`ended_at_millis DESC, id DESC`, reatividade criação/confirmação, `EXPLAIN QUERY PLAN` com `idx_study_sessions_pending_summary` (ausência de `TEMP B-TREE` e índices compostos), `MIGRATION_5_6` a partir de `5.json` preservando dados/campos/JOINs/flags/`idx_review_tasks_unique_pending` e round-trip streaming em arquivo temporário mantendo ambos os índices parciais. |
| `app/src/test/java/com/example/P7StreamingBackupTest.kt` | 537L · 7 `@Test` | Suíte `P7`: round-trip streaming (nulos, Unicode, settings, JSON compacto e ambos os índices parciais), chaves raiz/tabelas fora de ordem, compatibilidade `v1–v5`, rollback integral em JSON inválido/truncado/lixo final/FK quebrada/`dupPendingReview`, **consistência concorrente do snapshot `DEFERRED` entre tabelas (`subjects`/`topics`) e entre páginas keyset (`550` sessões) em DB em arquivo WAL + checkpoint**, e limpeza do arquivo temporário em erro de escrita e cancelamento. |
| `app/src/test/java/com/example/PomodoroControllerTest.kt` | 680L · 10 `@Test` | Suíte `M1` de caracterização do `PomodoroController` (`M1.1`–`M1.5`): **`10/10` aprovados** (inclui `tearDown` aguardando `IDLE` após `stopAndRecord()`). |
| `app/src/test/java/com/example/PomodoroNaturalCompletionRegressionTest.kt` | 385L · 4 `@Test` | Regressão dos 2 bugfixes do `PomodoroController` (`cancelTickLoop = false` e sync de `completedFocusInRound`): conclusão natural sem/com `autoStartBreak`, `keepBlockerOnBreak`, continuidade de ticks da pausa até o fim sem duplicação de sessão e `recoverFromPersistence()` padrão (**`4/4` aprovados**, zero avisos de depreciação). |
| `app/src/test/java/com/example/ReviewV5Test.kt` | 402L · 7 `@Test` | Suíte v5 (`CT047`–`CT056`): grade 4×3, independência por assunto, progressão automática sem duplicidade, lista vazia mantendo pendência/histórico, `SimpleReviewSheet`, `MIGRATION_4_5` + `MIGRATION_5_6` + backfill idempotente com fallback e `ReviewMigrationGate`. |
| `app/src/test/java/com/example/Stage7FeaturesTest.kt` | 494L · 9 `@Test` | `DnsUpstreamResolver`, `BlockerModeResolver`, `CT042a` (`2.json→v3→v4→v6`), **`CT042b` (única falha pré-existente: `3.json` ausente)**, backup v4/v3 (`CT043` via streaming), `RN016` (`CT046`), `SettingsDataStore` (`RF018`), `RedirectScreen` e `BlockerStatusOverview`. |
| `app/src/test/java/com/example/StartSessionContextHelperTest.kt` | 123L · 2 `@Test` | Suíte `M3` em JUnit puro (sem Compose/Robolectric): transições entre as 4 origens, fallback `FREE`, `canConfirm`, limpeza de tópico/revisão/atividade e seleção `"Livre"`/`"Geral"` (**`2/2` aprovados**, zero avisos). |
| `app/src/test/java/com/example/StartSessionSheetCharacterizationTest.kt` | 419L · 6 `@Test` | Suíte `M3` de caracterização Compose/Robolectric de `StartSessionSheet`: 4 origens, fallback `CYCLE`/`WEEKLY_SCHEDULE` → `FREE`, limpeza de chips/atividade, múltiplas revisões (`"Atrasada"`/`"Hoje"`/data), `isLockedReview` sem catálogo e seleção incompleta de revisão (**`6/6` aprovados**, zero avisos). |
| `app/src/test/java/com/example/V51AdjustmentsTest.kt` | 415L · 8 `@Test` | Suíte v5.1 (`CT057`–`CT062`): remoção de `"Iniciar"` em `TopicReviewDetailSheet` preservando `Ignorar`, origem `Revisão` em `StartSessionSheet`, grade 24+1 (`48.dp`, sem HEX/nomes), seletor HSV confirmar/cancelar, tokens legados/inválidos e preservação exata de `#RRGGBB` + contraste auxiliar em claro/escuro (incluindo extremos). |
| `app/src/test/resources/robolectric.properties` | 2L | Fixa `sdk=36` para Robolectric `4.16.1`. |
| `app/src/androidTest/java/com/example/ExampleInstrumentedTest.kt` | 22L | Template instrumentado (`useAppContext`); não executado sem emulador/ADB. |

</details>

---

## 11. Estratégia de Testes e Resultados Verificados

### 11.1 Última Execução Verificada (`M0`, bugfixes `PomodoroController`, `M1`, `M2`, `M3` e `M4` concluídas)
- **`./gradlew :app:testDebugUnitTest --console=plain` (pós-`M4`, sem alterações de código após o teste):** **`120/121` aprovados** em 48s (`BUILD FAILED` apenas pela falha conhecida `Stage7FeaturesTest.CT042b`). Evolução do lote: baseline pré-`M3` **`108/109`** (44s) → pós-`M3` **`116/117`** (56s) → pós-`M4` **`120/121`** (48s).
- **Suíte `M4` (`LocalBackupManager.kt` intacto):** `M4BackupEdgeCasesTest` (**`4/4`**, zero avisos: coerção/tipos inválidos/`null` vs. `{}` em `SettingsPayload`, rejeição de `schemaVersion` 0/6 e `"tables"`/colunas malformadas com rollback, dupla abertura/fechamento/falha na 2ª passagem de `openInput()` e cancelamento cooperativo em `copyFileToStream()` com payload `> 16 KB`). Codec de settings mantido interno.
- **Suíte `M3`:** `StartSessionSheetCharacterizationTest` (**`6/6`**, zero avisos; aprovada antes e depois da extração) e `StartSessionContextHelperTest` (**`2/2`**, JUnit puro, zero avisos), além de `EditalFocoCoverageTest` (`CT010`/`CT032`/`CT034`) e `V51AdjustmentsTest` (`CT058`/`CT058b`) aprovados na suíte completa.
- **Suíte `M2`:** `M2DaoCharacterizationTest` (**`4/4`**, zero avisos) aprovada **antes** da divisão (em 19s sobre `PlanAndSessionDaos.kt`) e **após** a divisão em `CycleDao.kt` (`82L`), `ScheduleDao.kt` (`80L`), `ReviewDao.kt` (`119L`) e `SessionDao.kt` (`365L`). `app/schemas/com.example.data.AppDatabase/6.json` intacto (`git diff` vazio; SHA-256 `a9b03351ad23ee8dc7a21b10251b77bf1451e06c5a6a911b33d81cd104a3b520`).
- **Suíte direcionada de temporizador (`M1`):** `PomodoroNaturalCompletionRegressionTest` (**`4/4`**, zero avisos), `PomodoroControllerTest` (**`10/10`**; `awaitCondition` default `8_000L` para evitar flake sob carga na suíte completa e `tearDown()` aguardando `IDLE` após `stopAndRecord()`), `P2TimerTickIsolationTest` (**`3/3`**), `EditalFocoCoverageTest` (**`6/6`**) e `EditalFocoRobolectricTest` (**`16/16`**) aprovadas.
- **Flake transitório observado (não modificado):** na primeira execução da suíte completa pós-`M4` (`119/121`), `PomodoroControllerTest.M1_4 recoverFromPersistence uses monotonic clock when bootCount matches` falhou uma vez com `UnExecutedRunnablesException` (looper do Robolectric). Passou imediatamente isolado (`10/10` em 18s) e na reexecução completa (`120/121` em 48s); nem `PomodoroController` nem `PomodoroControllerTest` foram alterados.
- **Dois bugs reais corrigidos em `PomodoroController.kt` antes de fechar `M1`:**
  1. **Autocancelamento de `tickJob` na conclusão natural** (`completeCurrentSessionLocked`, `L407-413` e `startTickLoop`, `L480-489`): as 3 falhas `M1_1` compartilhavam a mesma causa raiz (`stopTickLoop()` cancelava a própria corrotina antes de `recordCompletedFocus()`). Correção mínima: parâmetro `cancelTickLoop: Boolean = true`, passando `false` apenas na autochamada em `startTickLoop()`.
  2. **Contador de ciclos defasado em `autoStartBreak = true`** (`startNewSegmentLocked`, `L278-289`): `completedFocusInRound` era persistido no snapshot, mas omitido no `_state.update` (`expected:<1> but was:<0>` e `expected:<0> but was:<1>` no wrap para `LONG_BREAK`). Correção mínima: adicionar `completedFocusInRound = completedFocusInRound` no `_state.update`.
- **Avisos confirmados em `:app:compileDebugUnitTestKotlin` (pré-existentes, fora de escopo):** depreciação de `createComposeRule` (API `v2`) em **8 arquivos**, nome de parâmetro `sqlite` vs. `db` em `ReviewV5Test.kt:307,313,323` e depreciações `ShadowAlarmManager.nextScheduledAlarm` em `PomodoroControllerTest.kt`. Todos os novos arquivos (`PomodoroNaturalCompletionRegressionTest.kt`, `M2DaoCharacterizationTest.kt`, `StartSessionSheetCharacterizationTest.kt`, `StartSessionContextHelperTest.kt` e `M4BackupEdgeCasesTest.kt`) possuem **zero avisos**.
- **Falha conhecida preservada (fora de escopo):** `Stage7FeaturesTest.CT042b` (`java.util.NoSuchElementException` em `schemaFile(3)`, `Stage7FeaturesTest.kt:497` no stack trace de teste / helper `schemaFile(3)` em `L87`) pela ausência de `app/schemas/com.example.data.AppDatabase/3.json`.
- **Resultados históricos (não vigentes):** v4 (`44/44`), v5 (`50/51`), v5.1 pré-otimização (`58/59`), lote `P1`–`P4` (`74/75`), `P1`–`P5` (`79/80`), `P1`–`P6` (`83/84`), `P7` inicial (`87/88`), `P7` pós-correções pré-`M1` (`90/91`; mesma falha pré-existente em `CT042b`).

### 11.2 Casos de Teste v5 (`CT047`–`CT056` — `ReviewV5Test` e `DomainLogicTest`)

| ID | Cenário | Regra / RF | Tipo | Resultado Esperado |
| :--- | :--- | :--- | :--- | :--- |
| **CT047** | Combinações na grade 4×3 (`1,7,28,60`; `1,3,7,14,30`; `3,10,30,90`; fora de ordem). | RF012, RN007 | Unitário / UI | Aceita somente as 12 opções fixas, deduplica, ordena e persiste; sem campo de texto. |
| **CT048** | Configurações independentes entre assuntos. | RF012, RN007 | Room / UI | Alterar um assunto não interfere em nenhum outro. |
| **CT049** | Agendamento inicial após Foco `COMPLETED` com `Agendar revisão`. | RF010, RF011, RF013, RN008 | Room / UI | Consulta `review_intervals_csv`, apresenta `hoje + L[0]` e cria `ReviewTask` com `stage_index = 0` somente após confirmar; `INTERRUPTED` não agenda. |
| **CT050** | Progressão entre intervalos com atraso real (`1, 7, 28, 60`). | RF013, RN008 | Unitário | Dia 0 → dia 1 (`stage=0`); concluída dia 3 → dia 10 (`stage=1`); dia 10 → dia 38 (`stage=2`); dia 38 → dia 98 (`stage=3`). |
| **CT051** | Repetição indefinida do último intervalo (`1, 7, 28` e `30`). | RF013, RN008 | Unitário | `1→7→28→28→28...` e `30→30→30...` avançando `stage_index`. |
| **CT052** | Conclusão manual e via Foco vinculado agenda próxima uma única vez. | RF011, RF013, RN015 | Room | Marca `COMPLETED` e cria `PENDING` (`s + 1`) na mesma transação; replay com mesmo `session_uid` não duplica. |
| **CT053** | Alteração da lista com histórico, `PENDING` e vários `stage_index`. | RF012, RN008, RN017 | Room / UI | `stage_index` não reinicia; histórico e `PENDING` mantêm datas; substituição, redução (`L.last()`), expansão e lista vazia funcionam corretamente. |
| **CT054** | Assunto novo ou com todos os intervalos removidos (`""`). | RF012, RN007, RN017 | Room / UI | Novo inicia `""` e exibe grade 4×3 ao revisar; limpar com pendência preserva pendência/histórico e retorna `null` antes de `L.last()`. |
| **CT055** | Duplicidade, `MIGRATION_4_5`, fallback `"1,7,28,60"` e backup v1–v4 → v5. | RF013, RF021, RN007, RN009, RNF006 | Room | Bloqueia duplicidade automática; filtra global legado e aplica fallback `"1,7,28,60"` se restar vazio; filtros funcionam. |
| **CT056** | Interrupção durante backfill v4→v5 e retomada segura. | RF012, RF013, RNF006 | Room / UI | `ReviewMigrationGate` bloqueia UI enquanto `false`; rollback antes do commit e retomada idempotente pós-commit antes da flag. |

### 11.3 Casos de Teste v5.1 (`CT057`–`CT062` — `V51AdjustmentsTest`)

| ID | Cenário | Regra / RF | Tipo | Resultado Esperado |
| :--- | :--- | :--- | :--- | :--- |
| **CT057** | Auditoria de `Estudos` (`TopicReviewDetailSheet` e abas). | RF006, RF008, RF009, RF013 | UI / Robolectric | Sem `"Iniciar"`, `"Estudar agora"` ou `PlayArrow`; preserva gestão existente incluindo `Ignorar`. |
| **CT058** | Origem `Revisão` em `StartSessionSheet` (ativa e vazia / `CT058b`). | RF010, RF011, RF013 | UI / Room | Oferece `Ciclo \| Agenda \| Revisão \| Livre`, vincula `reviewTaskId`, desabilita sem pendências e conclui/avança sequência. |
| **CT059** | Seletor visual de cores (24 + 1). | RF005, RNF003, RNF004 | UI / Robolectric | Grade visual sem nomes/HEX/RGB/textos explicativos, alvos `>= 48.dp` e destaque de seleção. |
| **CT060** | Seletor personalizado HSV confirmar e cancelar (`CT060b`). | RF005 | Room / UI | Confirmar grava `#RRGGBB` no Room; Cancelar preserva cor anterior. |
| **CT061** | Compatibilidade com 5 tokens legados e fallback de inválidos. | RF005, RNF006 | Unitário / Room | 5 tokens resolvem ao tema M3 sem migração DB; inválidos recaem em `primary`. |
| **CT062** | Exatidão `#RRGGBB` e contraste auxiliar em claro/escuro (incluindo extremos). | RF005, RF014 | Unitário / UI | `#FFFFFF`, `#FFF9C4`, `#E8F5E9`, `#000000`, `#121212`, `#1A237E` mantêm `#RRGGBB` exato nos dois temas; ícone `>= 4.5:1` e contorno `>= 3.0:1`. |

*(Casos v4 preservados: `CT001–CT003`, `CT005–CT011`, `CT014–CT018`, `CT020–CT026`, `CT028`, `CT030–CT040`, `CT042a`, `CT042b` [falha por ausência de `3.json`], `CT043–CT046`. Removidos/substituídos: `CT004`, `CT012`, `CT019`, `CT027`, `CT029`, `CT041`.)*

---

## 12. Matriz de Rastreabilidade

| RF | RN | US | UC | Principais Arquivos / Componentes | Testes | Status | Evidência / Observação |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **RF001** | RN001–RN003, RN015 | US001 | UC01 | `FocusScreen`, `PomodoroController`, `PomodoroSessionRecorder`, `PomodoroSnapshotHelper`, `FocusDialogs` | CT001, CT011, CT023, CT025, CT026, CT031, `P2TimerTickIsolationTest`, `PomodoroControllerTest`, `PomodoroNaturalCompletionRegressionTest` | **Implementado e validado** | `PomodoroNaturalCompletionRegressionTest` (`4/4`), `PomodoroControllerTest` (`10/10`), `P2TimerTickIsolationTest` (`3/3`), `EditalFocoCoverageTest` (`6/6`) e `EditalFocoRobolectricTest` (`16/16`) aprovados após correção de `cancelTickLoop = false` (`startTickLoop`) e sync de `completedFocusInRound` (`startNewSegmentLocked`). *(Alarme/bloqueador real em aparelho físico segue pendente no checklist da Seção 15.2.)* |
| **RF002** | RN001 | US001 | UC03 | `TimerSettingsSheet`, `DailyGoalDialog`, `FocusSummarySection`, `SettingsDataStore` | CT002 + testes meta diária (`EditalFocoRobolectricTest`) | **Implementado e validado** | Validação `1..50`, `-`/`+` e digitação direta cobertos. |
| **RF003** | — | — | — | Rota fixa `focus` (`EditalFocoAppUI`) | CT003 | **Substituído** | Tela inicial configurável substituída por `focus` fixa. |
| **RF004** | RN013 | — | UC04 | *Removido* | ~~CT004~~ | **Removido** | Zero referências em `app/src/main/`. |
| **RF005** | RN004 | US002 | UC05 | `SubjectsTab`, `CatalogDialogs`, `SubjectColorPalette`, `SubjectColorPicker`, `CommonComponents` | CT005, CT024, CT035, CT045, CT059–CT062 | **Implementado, mas com validação incompleta** | Testes unitários/Room/UI aprovados (`V51AdjustmentsTest`); falta validar toque/arraste HSV e `SubjectFormDialog` completo em aparelho real (`CT060b` isolou o seletor por timeout do Robolectric). |
| **RF006** | RN004, RN007 | US002 | UC05 | `SubjectsTab`, `CatalogDialogs`, `TopicEntity.reviewIntervalsCsv` | CT006, CT045, CT048, CT057 | **Implementado e validado** | `PlayArrow` removido de `Disciplinas`; intervalos por assunto ativos. |
| **RF007** | RN012 | — | UC06 | `SettingsScreen`, `ActivityTypeDao`, `StudyRepositoryImpl` | CT007 | **Implementado e validado** | Renomear preserva histórico; exclusão valida `countSessionReferences` e último ativo. |
| **RF008** | RN005, RN006 | US003 | UC07 | `CyclesTab`, `PlannerDialogs`, `CycleProgressionCalculator`, `StudyRepositoryImpl`, `CycleDao.kt` | CT008, CT038, CT045, CT057, `M2DaoCharacterizationTest` | **Implementado e validado** | Sem ação de iniciar sessão em `Ciclos`; `CycleDao` extraído em arquivo próprio (`82L`) e coberto diretamente (`activate`/`deactivate`/`updatePointer`/`updateItemOrder`/`updateItemAccumulated`/cascade). |
| **RF009** | RN006 | US003 | UC08 | `SchedulesTab`, `PlannerDialogs`, `StudyRepositoryImpl`, `ScheduleDao.kt` | CT009, CT045, CT057, `M2DaoCharacterizationTest` | **Implementado e validado** | Sem ação de iniciar sessão em `Agendas`; `ScheduleDao` extraído em arquivo próprio (`80L`) e coberto diretamente (CRUD, ordenação dia/horário/`NULL`, `nextSortOrder`, `activate`/`deactivate`, cascade). |
| **RF010** | RN006, RN011, RN015 | US004 | UC02 | `StartSessionSheet`, `StartSessionContextHelper`, `EditalFocoAppUI`, `SessionContext` | CT010, CT030, CT032, CT034, CT044, CT049, CT058, CT058b, `StartSessionSheetCharacterizationTest`, `StartSessionContextHelperTest` | **Implementado e validado** | Ponto único em `Foco` com 4 origens (`Ciclo \| Agenda \| Revisão \| Livre`); lógica pura extraída em `StartSessionContextHelper.kt` (`254L`) e `StartSessionSheet.kt` reduzido para `483L` sem fragmentar UI nem alterar `testTag`s. Fallback silencioso `CYCLE`/`WEEKLY_SCHEDULE` vazio → `FREE` documentado na Seção `15.4.4`. *(Espaçamento visual em telas estreitas segue pendente em dispositivo físico.)* |
| **RF011** | RN002, RN003, RN005, RN015 | US001, US004 | UC01 | `AppDatabase` (`idx_study_sessions_pending_summary`), `SessionDao.observePendingPostSummary`, `PostSessionSheet`, `SessionAndReviewRepositoryHelper`, `SettingsDataStore` | CT011, CT022, CT030, CT036–CT040, CT044, CT049, CT052, CT058, `P6PendingSummaryIndexTest` | **Implementado e validado** | Transação única com `session_uid UNIQUE`, progressão automática e consulta pós-sessão via índice parcial `P6` (`0,016 ms` SQLite / `1,819 ms` Room em `100k`). |
| **RF012** | RN007, RN017 | US005 | UC10 | `ReviewIntervalsGrid`, `TopicEntity`, `TopicReviewDetailSheet`, `ReviewMigrationGate` | ~~CT012~~, ~~CT029~~, ~~CT041~~, CT047, CT048, CT053, CT054, CT056 | **Implementado e validado** | Substituiu perfis v3 e CSV global v4; coberto por `ReviewV5Test`. |
| **RF013** | RN007–RN009, RN017 | US005 | UC11 | `ReviewsScreen`, `TopicReviewDetailSheet`, `ReviewSequenceCalculator`, `SimpleReviewSheet`, `ReviewDao` | CT013, CT022, CT028, CT044, CT049–CT058, `P5ReviewOptimizationTest` | **Implementado e validado** | Agrupamento SQL (`P5`), filtros, `LazyColumn`, histórico e `Ignorar` preservado onde já existia (sem `"Iniciar"`). |
| **RF014** | RN002, RN016 | US006 | UC12 | `MetricsScreen`, `SessionDao`, `SessionAndReviewRepositoryHelper`, `adaptiveOutlineColor` | CT014, CT046, CT062, `P1MetricsAndStreakTest`, `P4SessionKeysetPaginationTest` | **Implementado e validado** | 3 KPIs agregados em SQL (`P1`), barras com `#RRGGBB` exato e contorno auxiliar adaptativo, histórico paginado keyset (`P4`). |
| **RF015** | RN010 | US007 | UC13 | `FocusBlockerScreen`, `BlockerRulesTabs`, `DomainNormalizer`, `BlockRuleDao` | CT015, CT021, CT028, `P3InstalledAppsLazyLoadTest` | **Implementado e validado** | Normalização, matching seguro e carga sob demanda com cache (`P3`) testados. |
| **RF016** | RN011, RN014 | US007 | UC14 | `FocusGuardService`, `LocalDnsVpnService`, `FocusRedirectActivity` | CT016, CT021 | **Implementado, mas com validação incompleta** | Lógica/codec testados em JVM; bloqueio real de terceiros, DoT/DoH e bateria exigem aparelho físico. |
| **RF017** | RN011, RN014 | US007 | UC15 | `AndroidBlockerCoordinator`, `BlockerModeResolver`, `FocusBlockerScreen` | CT017 | **Implementado, mas com validação incompleta** | Resolução de modos testada; conflito real de VPN/DNS privado exige aparelho físico. |
| **RF018** | — | US008 | UC03b | `SettingsScreen`, `TimerSettingsSheet`, `SettingsDataStore` | CT018 | **Implementado e validado** | Persistência e restauração de padrões cobertas em `Stage7FeaturesTest`. |
| **RF019** | RN002 | US006 | UC09 | `MetricsDialogs` (`EditSessionNoteDialog`), `MetricsScreen` | ~~CT019~~ | **Implementado e validado** | Editar anotação e excluir mantidos; registro manual removido na v4. |
| **RF020** | RN015 | US001 | UC01 | `FocusNotificationDispatcher`, `Receivers` | CT020, CT026, CT036, CT037 | **Implementado e validado** | `AlarmManager.setAndAllowWhileIdle` + `BootRecoveryReceiver` sem `WorkManager`. |
| **RF021** | RNF006 | US008 | UC03b | `LocalBackupManager` (v5 streaming), `MainViewModel`, `SettingsScreen` | CT043, CT055, `P6PendingSummaryIndexTest`, `P7StreamingBackupTest`, `M4BackupEdgeCasesTest` | **Implementado e validado** | Exporta v5 compacto em streaming (`EXPORT_BATCH_SIZE = 500`, independente de Room v6); importa v1–v5 em 2 passes (`INSERT OR ABORT` + `PRAGMA foreign_key_check` pré-commit), preservando ambos os índices parciais. Casos de borda de `SettingsPayload`, falha/fechamento na 2ª abertura de `openInput()` e cancelamento em `copyFileToStream()` cobertos em `M4` (`4/4`); codec mantido interno em `LocalBackupManager.kt`. |
| **RF022** | — | — | — | *Removido* | CT003 | **Removido** | Widget removido na v4. |
| — | RNF006 | — | — | `AppDatabase.MIGRATION_3_4`, `MIGRATION_4_5`, `MIGRATION_5_6`, `runV5ReviewIntervalsBackfill`, `LocalBackupManager` | CT042a, **CT042b (falha)**, CT055, CT056, CT061, `P6PendingSummaryIndexTest`, `P7StreamingBackupTest`, `M4BackupEdgeCasesTest` | **Implementado, mas com validação incompleta** | `MIGRATION_5_6` (`6.json`), `MIGRATION_4_5`, `MIGRATION_1_2`/`2→3→4→6` (`CT042a`), rollback integral `P7` e bordas `M4` aprovados; `CT042b` falha por ausência de `3.json`. |
| — | RNF002, RNF011 | — | — | `AppDatabase.createPartialIndices`, `SessionDao`, `ReviewDao`, `LocalBackupManager` (`P1`, `P4`, `P5`, `P6`, `P7`) | `P1MetricsAndStreakTest`, `P4SessionKeysetPaginationTest`, `P5ReviewOptimizationTest`, `P6PendingSummaryIndexTest`, `P7StreamingBackupTest` | **Implementado e validado** | Room v6 com `idx_review_tasks_unique_pending` + `idx_study_sessions_pending_summary`, agregação SQL, paginação keyset e streaming JSON (`0` OOM em `100k` sob `-Xmx192m`; heap vivo `<= 0,7 MB`). |

---

## 13. Riscos, Limitações e Dívidas Técnicas

- **Ausência de `app/schemas/com.example.data.AppDatabase/3.json`:** única falha em `./gradlew :app:testDebugUnitTest` (`Stage7FeaturesTest.CT042b`). O `identityHash` histórico (`5276a42a1fd729050df655590a6b5458`) foi preservado na Seção 8.1, mas o arquivo físico não está no repositório.
- **Limitações de validação sem emulador/aparelho físico:**
  - Toque/arraste do seletor HSV (`CustomColorPickerDialog`) e abertura completa do `SubjectFormDialog` (o teste `CT060b` isolou `SubjectColorSwatchButton` + `SubjectColorGridDialog` devido a timeout de `waitForIdle()` no Robolectric).
  - Espaçamento das 4 abas `Ciclo | Agenda | Revisão | Livre` no `StartSessionSheet`, grade 4×3 e grade de 24 cores em telas estreitas ou com fonte ampliada.
  - Bloqueio real de apps de terceiros, DoT/DoH, conflito real de VPN/DNS privado e impacto real de bateria/OEMs agressivos.
- **Dívidas técnicas identificadas no código:**
  - Três arquivos permanecem acima do limite interno de `500` linhas (após `M2` e extração de `StartSessionContextHelper.kt` em `M3`): `LocalBackupManager.kt` (**647L**), `MainViewModel.kt` (**537L**) e `PomodoroController.kt` (**525L**).
  - `PomodoroController.toggleBlockerDuringSession()` (`PomodoroController.kt:507-524`, `18L`) permanece sem chamadores em `app/src/main` e `app/src/test`.
  - `DomainNormalizer.parseIntervalsCsv` (`DomainLogic.kt:54-70`, `17L`) e `DomainNormalizer.formatIntervalsCsv` (`DomainLogic.kt:72`, `1L`) permanecem em `DomainLogic.kt` como helpers legados paralelos ao `ReviewSequenceCalculator` (`DomainNormalizer.formatIntervalsCsv` sem chamadores, distinto de `ReviewSequenceCalculator.formatIntervalsCsv` em `L230`; `parseIntervalsCsv` usado apenas em `DomainLogicTest.kt:43-44`).
  - `metadata.json` ainda possui descrição legada citando *"concursos"* e *"revisões híbridas"*.
  - `app/src/main/res/values/colors.xml` ainda contém cores template (`purple_*`, `teal_*`) não usadas pelo Compose.
  - `createComposeRule` gera aviso não bloqueante de depreciação (API `v2`) em **8 arquivos de teste** (`EditalFocoCoverageTest`, `EditalFocoRobolectricTest`, `P2TimerTickIsolationTest`, `P3InstalledAppsLazyLoadTest`, `P5ReviewOptimizationTest`, `ReviewV5Test`, `Stage7FeaturesTest`, `V51AdjustmentsTest`), além de 3 avisos de nome de parâmetro `db` em `ReviewV5Test.kt:307,313,323`.
- **Comportamento de migração e cores:**
  - Migração v3→v4 descarta irreversivelmente tabelas/colunas de provas, pesos e perfis de revisão (backup JSON recomendado antes de atualizar instalações antigas).
  - Migração v4→v5 descarta intervalos globais fora das 12 opções fixas, aplicando fallback `"1,7,28,60"` se restar vazio.
  - Em cores personalizadas extremas (`#FFFFFF`, `#000000`, etc.), o `#RRGGBB` nunca é alterado; a legibilidade depende da adaptação de bordas, ícones e rótulos auxiliares.
  - **Índices parciais fora de `@Entity` / `6.json` (`P6`):** `idx_review_tasks_unique_pending` e `idx_study_sessions_pending_summary` são removidos antes do `onValidateSchema` nas migrações (`MIGRATION_2_3`–`MIGRATION_5_6`) e recriados imediatamente por `Callback.onOpen → createPartialIndices(db)` (e em `LocalBackupManager.importFromStream`). Um cliente SQLite externo que execute `MIGRATION_5_6` sem acionar `onOpen` não verá os índices parciais até a próxima abertura via `AppDatabase.build(...)`.
  - **Validação física pendente (`P6`):** latência real de I/O em flash/ART para `observePendingPostSummary()` e renderização visual do `PostSessionSheet` não foram medidas em aparelho Android real.
  - **Restrições e validação física pendente (`P7`):** (1) a importação em 2 passes invoca `contentResolver.openInputStream(uri)` **duas vezes** — provedores SAF `DocumentsProvider` não reabríveis ou arquivos substituídos entre os passes falharão (com rollback integral se no passe 2); (2) a exportação grava um arquivo temporário em `context.cacheDir` antes de copiar ao destino SAF — exige espaço temporário equivalente ao JSON compacto (`~22,6 MB` p/ `50k`, `~43,4 MB` p/ `100k`), removido em `finally`; (3) `Room` e `SettingsDataStore` não possuem atomicidade conjunta (preferências são lidas uma única vez antes do snapshot Room); (4) `SupportAndroidSQLiteStatement` do Room `2.7.0` adicionou overhead de CPU na exportação sob Robolectric/sonda GC (`5,1–7,1 s` em `50k`, `7,1–12,1 s` em `100k`, sendo `copyMs` apenas `52–454 ms`); (5) comportamento real de GC/ART, `CursorWindow`, `beginTransactionReadOnly()`, I/O em flash, crescimento de WAL em uso intenso e dupla abertura SAF em aparelho Android físico seguem pendentes de validação.

---

## 14. Histórico de Versões e Decisões

### 14.1 Documentos Incorporados e Removidos
- **`docs/ESPECIFICACAO_EDITALFOCO.md` (v4 — 436 linhas):** auditado, teve detalhes históricos exclusivos incorporados neste `README.md` (incluindo o `identityHash` histórico de `3.json`, detalhes da `MIGRATION_3_4` e catálogo consolidado de janelas/modais) e foi **removido** junto com o diretório `docs/`.
- **Documentos removidos em consolidações anteriores (registrados apenas para rastreabilidade):** `implementation_plan.md` (v3 e v4) e o antigo inventário `telas_e_janelas.md`.

### 14.2 Evolução do Aplicativo
- **v1–v2:** base offline Room + DataStore; bloqueador via `VpnService` + `UsageStatsManager`; remoção de `Hoje`, `RF003`, lembretes diários e `WorkManager`; atomicidade/idempotência (`MIGRATION_1_2`) e proteção de `Pular`/deslize (`RN003`).
- **v3:** DNS dinâmico do sistema, detecção de VPN externa, modo `DNS_ONLY`, som/vibração/manter tela ligada/manter bloqueador na pausa, backup SAF (`RF021`), widget (`RF022`), `MIGRATION_2_3` e modularização `< 500` linhas.
- **v4 (refatoração estrutural):** remoção de provas, pesos, perfis de revisão, `defaultPlanningMode`, widget, registro manual e `SubjectDetailScreen`; 4 acordeões independentes em `Estudos`; `Agendar revisão` no `StartSessionSheet` (`pending_review_session_uid`); `autoEnableBlockerOnFocus` centralizado em `Configurações → Bloqueador local`; CRUD de Tipos de atividade com exclusão segura; `Métricas` com 3 KPIs (`Sequência` via `RN016`); `MIGRATION_3_4` e `4.json`. Pós-v4 corrigiu retorno automático entre `Foco`/`Curta`/`Longa` (`programmaticTargetPage` + `settledPage`) e adicionou `DailyGoalDialog` (`96.dp` fixo). *(Resultado histórico: 44/44.)*
- **v5:** revisões individuais por assunto com grade visual 4×3 (`ReviewIntervalsGrid`), filtros *Atrasadas*/*Hoje*/*Todos*, agrupamento por disciplina, `TopicReviewDetailSheet`, `stage_index = 0` na primeira revisão com avanço `+1` automático sobre a data efetiva de conclusão, repetição indefinida do último intervalo, lista vazia preservando pendência/histórico sem erro antes de `L.last()`, novos assuntos iniciando vazios (`""`), `MIGRATION_4_5` (`DROP INDEX IF EXISTS idx_review_tasks_unique_pending`), backfill idempotente seguro (fallback `"1,7,28,60"`, `ReviewMigrationGate` até commit + flag no DataStore), backup JSON v5 e `ReviewV5Test` (`CT047`–`CT056`). *(Resultado histórico: 50/51; falha pré-existente `CT042b`.)*
- **v5.1 (base funcional atual):** início de sessões exclusivamente por `Foco` (nova origem `Revisão` em `StartSessionSheet`, remoção de qualquer ação de iniciar em `Estudos`, preservando `Ignorar` apenas onde já existia) e paleta visual de 24 cores predefinidas + seletor personalizado HSV (`SubjectColorPalette` + `SubjectColorPicker`, sem nomes/HEX/RGB, `#RRGGBB` exato nos temas claro e escuro com adaptação apenas de elementos auxiliares, compatível com os 5 tokens legados sem migração DB). Suíte `V51AdjustmentsTest` (`CT057`–`CT062`). *(Resultado histórico pré-otimização: `58/59`; falha pré-existente `CT042b`.)*
- **v5.1 + Otimizações `P1`–`P5` concluídas:** agregação SQL de métricas + streak keyset progressivo sem `LIMIT` fixo + invalidação reativa (`P1`), tick do temporizador isolado em `PomodoroTick` (`P2`), lista de apps sob demanda com cache (`P3`), histórico de sessões com paginação infinita keyset em SQLite (`P4`) e desacoplamento de revisões + projeção agregada por assunto + `LazyColumn` no detalhe (`P5`). *(Resultado histórico pré-`P6`: `79/80` aprovados; Room `v5`, backup JSON `v5`.)*
- **v5.1 + Otimização `P6` concluída:** Room avançado para **`v6`** com `MIGRATION_5_6`, `6.json` exportado e índice parcial `idx_study_sessions_pending_summary ON study_sessions(ended_at_millis DESC, id DESC) WHERE pending_post_summary = 1` criado junto a `idx_review_tasks_unique_pending` em `createPartialIndices(db)` (sem índices compostos). SQLite bruto `100k`: `18,652 ms → 0,016 ms` (`fullscan=0`, `sort=0`); Room `100k`: `17,062 ms → 1,819 ms`; tamanho `+4.096 B` (`+0,023%` em `100k`) e escrita em lote pareada `100k` `+1,61%`. Backup JSON preservado em **`v5`**. *(Resultado histórico pré-`P7`: `83/84` aprovados.)*
- **v5.1 + Otimização `P7` concluída:** `LocalBackupManager` (`CURRENT_SCHEMA_VERSION = 5`), `MainViewModel` e `SettingsScreen` migrados para **streaming** com `android.util.JsonWriter`/`JsonReader` em 2 passes, buffers de `16 KB`, paginação keyset (`EXPORT_BATCH_SIZE = 500`), JSON compacto (`-32,9%` em `50k`, `-32,8%` em `100k`), `SupportSQLiteStatement` (`INSERT OR ABORT`) e `PRAGMA foreign_key_check` pré-commit. `OutOfMemoryError` em `50k` (`-Xmx192m`/`-Xmx256m`) eliminado; sob `-Xmx192m`/`-Xmx256m`/`-Xmx512m`, **`liveGcPeakDeltaMb` `0,1–0,7 MB`** e **`retainedDeltaMb` `0,0–0,3 MB`** até `100k` sessões. *(Resultado histórico pré-correções: `87/88` aprovados.)*
- **v5.1 + Correções de robustez da `P7`:** removidos `exportToJson()` e `importFromJson()` (sem consumidores externos; testes migrados para streaming); exportação alterada para snapshot consistente único via `useReaderConnection` + `Transactor.SQLiteTransactionType.DEFERRED` + `usePrepared()` gravando em arquivo temporário em `context.cacheDir` antes de copiar ao stream SAF (limpeza garantida em `finally`). WAL validado (`writerMs 0,60–11,21 ms` durante snapshot e `wal_checkpoint(TRUNCATE)` zerando `-wal`). *(Resultado histórico pós-correções da `P7`: `90/91` aprovados; única falha pré-existente: `CT042b`.)*
- **Consolidação documental:** `README.md` reorganizado como fonte única de verdade (15 seções, índice navegável, blocos recolhíveis e roadmap) e remoção de `docs/ESPECIFICACAO_EDITALFOCO.md`.

---

## 15. Roadmap e Acompanhamento de Trabalhos Técnicos

Legenda: `[ ]` Pendente · `[/]` Em andamento · `[x]` Concluído (somente após implementação e validação).

### 15.1 Concluído
- [x] **Consolidação documental em fonte única (`README.md`)** — *Critério de aceitação:* `README.md` reúne todas as 15 seções atualizadas para v5.1, `docs/ESPECIFICACAO_EDITALFOCO.md` foi removido após incorporação do histórico, o snapshot de `M0` registrou **44 diretórios e 113 arquivos** *(112 na rodada pré-`PomodoroControllerTest.kt`, 104 na consolidação original pré-`P6`/`P7`/v5.1; ver contagem vigente na Seção 10)* e nenhum arquivo-fonte/teste/schema foi alterado em `M0`.

### 15.2 Qualidade, Manutenibilidade e Validação (Pendente)
- [ ] **Executar melhorias estruturais e de cobertura do plano de manutenibilidade (ver Seção 15.4)** — *Critério de aceitação:* priorizar coesão, separação clara de responsabilidades, testabilidade e ausência de regressão comportamental (sem exigir redução arbitrária abaixo de 500 linhas quando o arquivo for coeso e de baixo risco), concluindo cada etapa independente com os testes de caracterização prévios e validação verde: **todos os testes preexistentes devem passar (exceto a falha conhecida `Stage7FeaturesTest.CT042b` pela ausência de `3.json`) e todos os novos testes devem passar, sem novas regressões**.
- [ ] **Resolver falha pré-existente de `Stage7FeaturesTest.CT042b`** — *Critério de aceitação:* restaurar o schema histórico `3.json` original (hash `5276a42a1fd729050df655590a6b5458`) ou ajustar a estratégia de teste com aprovação explícita, eliminando a única falha conhecida da suíte `./gradlew :app:testDebugUnitTest` sem regressões.
- [ ] **Validação em dispositivo físico (v5.1 e bloqueador)** — *Critério de aceitação:* checklist executado em aparelho real cobrindo gesto/arraste do seletor HSV, `SubjectFormDialog` completo, espaçamento de `Ciclo | Agenda | Revisão | Livre` em tela estreita, cores extremas em claro/escuro, bloqueio real de apps de terceiros, DoT/DoH, conflito VPN/DNS privado e bateria.
- [ ] **Higienização menor de metadados e resíduos legados** — *Critério de aceitação:* atualizar a descrição de `metadata.json` removendo termos de concursos/revisões híbridas, remover `DomainNormalizer.parseIntervalsCsv`/`formatIntervalsCsv` caso não possuam chamadores em produção/testes e limpar tokens inutilizados de `res/values/colors.xml`, mantendo compilação e testes verdes.
- [ ] **Atualizar `createComposeRule` e avisos menores nos testes** — *Critério de aceitação:* eliminar avisos de depreciação de `createComposeRule` nos **8 arquivos de teste** (`EditalFocoCoverageTest`, `EditalFocoRobolectricTest`, `P2TimerTickIsolationTest`, `P3InstalledAppsLazyLoadTest`, `P5ReviewOptimizationTest`, `ReviewV5Test`, `Stage7FeaturesTest`, `V51AdjustmentsTest`) e os 3 avisos de nome de parâmetro em `ReviewV5Test.kt:307,313,323` (`sqlite` divergindo de `db` no supertipo `Callback`), sem regressão nos testes existentes.

### 15.3 Diagnóstico e Plano de Otimização de Desempenho (`P0`–`P7` Concluídas)

> **Escopo e governança deste plano:** foco exclusivo no custo de execução em tempo de uso (CPU, memória/heap, I/O SQLite, recomposições e bateria), mantendo a arquitetura **offline-first** sobre **Room/SQLite + DataStore**. **Histórico concluído (`P0`–`P7`):** `P0` (baseline) e `P1`–`P7` estão implementadas e preservadas — Room em **`v6`** e backup JSON em **`v5`** exclusivamente em streaming `JsonWriter`/`JsonReader` com snapshot `DEFERRED`. *(Os números de testes e benchmarks registrados nesta subseção — incluindo `90/91` ao encerrar `P7` — são **medições históricas** daquelas entregas, não medições reexecutadas nesta rodada; ver resultado vigente na Seção `11.1`.)*
>
> **Regras obrigatórias de execução:**
> 1. **Portão obrigatório da baseline (`P0`):** `P0` foi executada e concluída em container Linux (Room/Robolectric em disco + SQLite `3.53.4`/`3.40.1`), estabelecendo valores de referência, evidências quantitativas e decisões finais antes de qualquer implementação em `P1`–`P7`. Medições dependentes de aparelho físico permanecem registradas como pendentes específicas, sem dados inventados.
> 2. **Execução sequencial com validação:** `P1`–`P7` foram implementadas e validadas sequencialmente.
> 3. **Eficiência comprovada de paginação e consultas:** a `P0` comprovou na prática que keyset ingênuo com `OR` sem limite superior (`started_at_millis < :cm OR (...)`) regride para `SCAN` (`9,92 ms` no final de `100k` vs. `0,14 ms` com tupla `(started_at_millis, id) < (?, ?)` ou guarda `<=`). Todas as 8 consultas paginadas implementadas em `P4` comprovaram `EXPLAIN QUERY PLAN` e testes nos filtros.
> 4. **Decisões finais aprovadas (`P1`–`P7`):** **`P1` (`Go` — concluída)**, **`P2` (`Go` — concluída; subitem `BOOT_COUNT` descartado por `0,039 ms/chamada`)**, **`P3` (`Go` — concluída)**, **`P4` (`Go` — concluída, keyset SQLite sem novas bibliotecas)**, **`P5` (`Go` — concluída; única subparte descartada: cursor interno no detalhe do assunto)**, **`P6` (`Go` restrito ao índice parcial `WHERE pending_post_summary = 1` — concluída; índices compostos descartados pelo custo de `+41,9%` em escrita e `+25,4%` em disco)** e **`P7` (`Go` — concluída, streaming `JsonReader`/`JsonWriter` em 2 passes, mantendo backup JSON `v5` independente do Room `v6`)**.

#### 15.3.1 Resumo Executivo do Diagnóstico Original (`v5.1` pré-otimização) vs. Estado Atual

> *Nota:* as linhas de código e evidências desta tabela preservam o retrato original da auditoria **`v5.1` pré-`P1`–`P4`** que originou o plano; a coluna **Status atual** indica o que já foi resolvido e o que continua aberto.

| Área | Problema identificado na auditoria (`v5.1`) | Evidência original (`v5.1`) | Status atual |
| :--- | :--- | :--- | :--- |
| **Sessões e cascata reativa** | Carregamento ilimitado de todo o histórico na memória e recálculo em cascata a cada mutação na tabela `study_sessions`. | `SessionDao.observeSessions` (`PlanAndSessionDaos.kt:207-227`) sem `LIMIT`; `MainViewModel.sessions` (`MainViewModel.kt:102-103`) observa o histórico inteiro; `MainViewModel.init` (`140-142`) coleta `sessions` para chamar `refreshMetrics()` a cada insert/edit/delete/`pending_post_summary`; `importBackupJson` (`362-364`) chama `refreshMetrics()` novamente; `MetricsScreen.kt:59, 66-81` refiltra tudo na UI (`todayEpochDay()` sem chave de dia). | **Resolvido (`P1` + `P4`)** |
| **Métricas e Streak (`RN016`)** | Predicado `(:startMillis IS NULL OR ...)` anula busca por faixa no índice; agrega todas as colunas (incl. `notes` e 3 `LEFT JOIN`s) em Kotlin com N+1 por disciplina; streak varre a tabela inteira e instancia `Calendar` por sessão; sem cancelamento de jobs concorrentes. | `SessionDao.getFocusSessionsForMetrics` (`PlanAndSessionDaos.kt:229-248`); `SessionDao.getFocusStartMillisForStreak` (`254-262`); `SessionDao.getSubjectColorToken` (`286-287`); `SessionAndReviewRepositoryHelper.computeMetrics` (`SessionAndReviewRepositoryHelper.kt:177-219`); `StudyStreakCalculator.calculate` (`DomainLogic.kt:282-292`); `MainViewModel.refreshMetrics` (`MainViewModel.kt:318-327`). | **Resolvido (`P1`)** |
| **Resumo pós-sessão** | Consulta observada continuamente sem índice em `pending_post_summary`, gerando scan completo e ordenação temporária a cada mutação de sessão. | `SessionDao.observePendingPostSummary` (`PlanAndSessionDaos.kt:264-281`); `StudySessionEntity` (`Entities.kt:240-249` — 8 índices, nenhum em `pending_post_summary`). | **Resolvido (`P6`)** |
| **Revisões globais e lista sem virtualização** | Todas as revisões (pendentes e histórico completo) são observadas na raiz do app, ordenadas com `CASE WHEN` no SQLite, reagrupadas na aba Revisões apenas para mostrar próxima pendência/total e renderizadas sem reciclagem no detalhe do assunto. | `ReviewDao.observeTasks` (`PlanAndSessionDaos.kt:161-175`); `MainViewModel.reviewTasks` (`MainViewModel.kt:96-97`); `EditalFocoAppUI.kt:98, 162-166, 323`; `SubjectsTab.kt:61, 321`; `ReviewsScreen.kt:62, 65, 80-118`; `TopicReviewDetailSheet.kt:74-83, 97-104, 298`. | **Resolvido (`P5`)** |
| **Timer a 2 Hz no shell raiz** | Loop atualiza `remainingMillis` a cada `500 ms` relendo `BOOT_COUNT` do sistema e recompõe o composable raiz `EditalFocoAppUI` mesmo fora da aba `Foco`. | `PomodoroController.startTickLoop` (`PomodoroController.kt:449-472`); `PomodoroSnapshotHelper.currentBootCount` (`PomodoroSnapshotHelper.kt:13-15`); `EditalFocoAppUI.kt:92, 155, 228`; `FocusScreen.kt:74, 101`. | **Resolvido (`P2`; `BOOT_COUNT` descartado)** |
| **Carga antecipada de apps** | Consulta pacotes instaláveis ao abrir o app mesmo quando o usuário nunca acessa o bloqueador. | `MainViewModel.init` (`MainViewModel.kt:143-145`). | **Resolvido (`P3`)** |
| **Backup JSON em DOM único** | Constrói árvore `JSONObject`/`JSONArray` completa na memória com indentação `toString(2)` e lê o arquivo inteiro em `String` na importação. | `LocalBackupManager.exportToJson` / `importFromJson` (`LocalBackupManager.kt:47-127`); `SettingsScreen.kt:85-115`. | **Resolvido (`P7`)** |

#### 15.3.2 Medições Executadas (`P0`) vs. Pendências de Dispositivo Físico

##### A. Auditoria de planos SQLite (`EXPLAIN QUERY PLAN` e `.stats on` em SQLite `3.40.1` / `3.53.4` sobre o DDL real v5)

Executado sobre o schema exato de `app/schemas/com.example.data.AppDatabase/5.json` acrescido de `idx_review_tasks_unique_pending` (`ON review_tasks(topic_id, due_date_epoch_day) WHERE status = 'PENDING'`), com e sem `ANALYZE`, em bases sintéticas em disco de `1.000` a `100.000` sessões (incluindo disciplina dominante 55% e rara 1%).

| Consulta / Cenário testado | Plano retornado pelo SQLite (`3.40.1` / `3.53.4`) | Conclusão objetiva |
| :--- | :--- | :--- |
| `observeSessions(NULL, NULL)` e `observeSessions(start, end)` atuais (com `:s IS NULL OR`) | `SCAN ss USING INDEX index_study_sessions_started_at_millis` (`99.999` fullscan steps em `100k`) + 3 `LEFT-JOIN` | Mesmo com período informado, o `OR` com `IS NULL` impede seek por faixa e varre o índice inteiro. |
| `observeSessions` reescrita com intervalo direto (sem `IS NULL OR`) | `SEARCH ss USING COVERING/INDEX index_study_sessions_started_at_millis (started_at_millis>? AND started_at_millis<?)` (`0` fullscan steps) | Separar queries com/sem filtro de data habilita `SEARCH` por faixa sem alterar o schema v5. |
| `getFocusSessionsForMetrics(NULL/range)` atual | `SCAN ss USING INDEX index_study_sessions_started_at_millis` | Varre o índice inteiro e traz colunas pesadas (`notes`, `session_uid`) + 3 joins para agregar em Kotlin. |
| `getFocusStartMillisForStreak()` atual | `SCAN study_sessions` (`99.999` fullscan steps em `100k`) | Full table scan lendo até `90.000` timestamps (`63,80 ms` SQL + `292,56 ms` em `Calendar`). |
| `observePendingPostSummary()` atual | `SCAN ss` (`99.999` fullscan steps) + `USE TEMP B-TREE FOR ORDER BY` (`1` sort) | Scan completo contínuo a cada mutação (`16,40 ms` em `100k`); índice parcial elimina para `0,018 ms`. |
| `reviewDao.observeTasks()` atual | `SCAN rt` + `USE TEMP B-TREE FOR ORDER BY` | Full scan + sort em `40k–50k` linhas (`1.121,6 ms` no Room em `100k`); `WHERE status = 'PENDING'` cai para `0,23 ms`. |
| `reviewDao.observePendingCount` / `countPendingForTopic` / `observePomodorosCount` / `observeFocusedSeconds` | `SEARCH ... USING COVERING INDEX` / `SEARCH ... USING INDEX` | **Já eficientes** no schema v5; preservadas como estão. |
| **Keyset sem filtro com `OR` ingênuo** (`started_at_millis < :cm OR (started_at_millis = :cm AND id < :cid)`) | `SCAN ss USING INDEX index_study_sessions_started_at_millis` | **Armadilha comprovada em `P0`:** sem limite superior `<=`, o SQLite faz `SCAN` no índice (`9,92 ms` em `tail95` de `100k`). |
| **Keyset sem filtro com tupla ou guarda `<=`** (`(started_at_millis, id) < (:cm, :cid)` ou `started_at_millis <= :cm AND (...)`) | `SEARCH ss USING INDEX index_study_sessions_started_at_millis (started_at_millis<?)` (`0` fullscan steps) | Mantém **`0,14–0,15 ms`** constantes do início ao fim (`p1`, `mid50`, `tail95`) em `100k`. |
| **Keyset filtrado por disciplina** (`WHERE subject_id = :subj AND (...)`) | Sem `ANALYZE`: `SEARCH ... subject_id` + `USE TEMP B-TREE FOR ORDER BY` (`27,55 ms` em subj1). Com `ANALYZE`: `SEARCH ... started_at_millis` (`0,14 ms` em subj1; `1,17 ms` em subj12 rara 1%). | Custo controlado após `ANALYZE`; índice composto dedicado custa `+41,9%` em inserts em lote e foi descartado. |
| **Pendências de revisão ordenadas** (`WHERE status = 'PENDING' ORDER BY due_date_epoch_day ASC, stage_index ASC`) | `SEARCH rt USING INDEX index_review_tasks_status_due_date_epoch_day (status=?)` + `USE TEMP B-TREE FOR RIGHT PART OF ORDER BY` | Isola apenas linhas `PENDING` (`0,23 ms` em `100k`), ordenando somente empates do mesmo dia. |
| **Histórico por assunto** (`WHERE topic_id = :tid ...`) | `SEARCH rt USING INDEX index_review_tasks_topic_id (topic_id=?)` | Custo restrito ao assunto específico (`0,02 ms` em SQLite); dispensa paginação keyset interna. |

##### B. Baseline executada (`P0`) e limitações registradas

- **Execução realizada (`P0`):** suíte temporária Room + `StudyRepositoryImpl` + `LocalBackupManager` + Compose (`TopicReviewDetailSheet`) em Robolectric (`sdk=36`, DB em disco), probes JVM de OOM sob `-Xmx192m` / `-Xmx256m` e benchmarks SQLite `3.53.4`/`3.40.1` sobre massas sintéticas determinísticas de **`1.000`**, **`10.000`**, **`50.000`** e **`100.000` sessões** (`500` a `50.000` revisões). Os arquivos temporários de benchmark foram removidos após a coleta, mantendo zero alterações no código-fonte. Resultados completos, reconciliação cronológica dos testes unitários, metas e decisões constam em **`15.3.5`**.
- **Limitações explícitas deste ambiente:** ausência de emulador/ADB conectado (`adb devices` vazio) e de Binder IPC real contra `PackageManager` do sistema. Embora o DOM JSON isolado tenha reproduzido OOM em `-Xmx192m`/`-Xmx256m` e a composição `Column` de `TopicReviewDetailSheet` tenha sido medida em Compose (`2,01 s` em `1.000` itens), não foi possível medir recomposições Compose em runtime completo, *frame drops* (JankStats/Macrobenchmark), consumo real de bateria nem OOM combinado com UI/Room residentes no ART; todos permanecem sinalizados como pendentes de dispositivo físico em **`15.3.5`**.

#### 15.3.3 Priorização, Dependências e Ordem Lógica de Implementação

Ordem sequencial recomendada (validar cada etapa antes de iniciar a seguinte):

1. **`P0` (Baseline — `[x] Concluída`):** executada em SQLite + Room/Robolectric/Compose em disco + probes `-Xmx192m`/`-Xmx256m`; quantificou degradação real entre `10k` e `100k` sessões e definiu as decisões finais abaixo.
2. **`P1` (Métricas em SQL + fim do `IS NULL OR` + streak equivalente sem `LIMIT` fixo + remoção de cascata — `[x] Concluída`):** `computeMetrics(ALL)` em `100k` caiu de `4.152,7 ms` para `72,57 ms` (`-98,3%`, realista); `computeStreak()` em `1,04 ms`. Pré-requisito de `P4` atendido.
3. **`P2` e `P3` (Tick fora da raiz e carga de apps sob demanda — `[x] Concluídas`):** implementações preventivas isoladas e validadas funcionalmente. Subitem **`BOOT_COUNT`** de `P2` permanece **descartado** (`0,039 ms/chamada`).
4. **`P4` (Paginação keyset em sessões — `[x] Concluída`):** `observeSessions(null)` (`4.103,5 ms / +62,0 MB` na `P0`) substituído em `MainViewModel`/`MetricsScreen` por páginas keyset de `30` itens (`0,55–0,64 ms` e `0,61–0,63 MB` de heap sem filtro em `100k`).
5. **`P5` (Desacoplamento de revisões + `LazyColumn` no detalhe — `[x] Concluída`, `Go`):** `MainViewModel.reviewTasks` removido; `StartSessionSheet` observa apenas `PENDING` (`1,33 ms` SQLite / `2,68 ms` Room em `100k` realista com `300` pendentes); `ReviewsScreen` usa projeção SQL agregada por assunto (`35,76 ms` SQLite / `37,64 ms` Room em `100k`, meta `<= 60 ms`); `TopicReviewDetailSheet` consulta por `topic_id` e usa `LazyColumn` (`203,9 ms` p/ `1.000` itens vs. `2.008,4 ms` na `P0`). Única subparte descartada: cursor interno no detalhe do assunto.
6. **`P6` (Migração Room `v5 → v6` — `[x] Concluída`, `Go` restrito ao índice parcial):** aplica **exclusivamente** `idx_study_sessions_pending_summary` (`ON study_sessions(ended_at_millis DESC, id DESC) WHERE pending_post_summary = 1`; SQLite bruto `100k`: `18,652 ms → 0,016 ms`, `fullscan=0`, `sort=0`; Room `100k`: `17,062 ms → 1,819 ms`; `+4.096 B` / `+0,023%` em disco; escrita pareada `100k`: `+1,61%`); os índices compostos `(subject_id, started_at_millis, id)` e `(mode, status, started_at_millis)` foram **descartados** (`+41,9%` escrita / `+25,4%` disco). **Backup JSON preservado em `v5`.**
7. **`P7` (Backup JSON em streaming — `[x] Concluída`, `Go` Prioridade Alta):** reescrito com `JsonWriter`/`JsonReader` em 2 passes, `EXPORT_BATCH_SIZE = 500`, `INSERT OR ABORT` e `PRAGMA foreign_key_check` pré-commit, **mantendo `CURRENT_SCHEMA_VERSION = 5` independente do Room `v6`**. `OutOfMemoryError` eliminado em `-Xmx192m`/`-Xmx256m`, tamanho `-32,9%`/`-32,8%` e heap vivo pós-GC `0,1–0,7 MB` até `100k` sessões.

#### 15.3.4 Etapas Planejadas (`P0`–`P7`)

- [x] **P0 · Baseline Reproduzível de Desempenho e Memória (Portão Obrigatório — Concluída)**
  - **Problema:** não existiam medições executadas de latência, memória/heap, paginação ou backup JSON nos volumes de longo prazo do aplicativo.
  - **Evidência no código e execução:** executada sobre `5.json` + `AppDatabase` + `StudyRepositoryImpl` + `LocalBackupManager` (Robolectric `sdk=36`) e SQLite `3.53.4`/`3.40.1` em volumes de `1.000`, `10.000`, `50.000` e `100.000` sessões (`500`–`50.000` revisões), sem alterar código de produção e com remoção dos arquivos temporários após a medição.
  - **Resultado e critério atendido:** todos os resultados quantitativos, limitações do container, reconciliação cronológica dos testes unitários, gargalos comprovados, critérios pós-baseline e decisões finais (`Go`, `Go` preventivo, `Go` restrito e subpartes descartadas) para `P1`–`P7` estão registrados na Seção `15.3.5`.

- [x] **P1 · Agregação SQL de Métricas, Consultas Sem `IS NULL OR`, Fim da Cascata Reativa e Streak Equivalente (`RN016`)** *(Decisão final: **`Go` — Prioridade Crítica** · **Concluída e validada**)*
  - **Problema:** `computeMetrics()` baixa todas as colunas de sessões de foco com 3 `LEFT JOIN`s, agrupa em Kotlin e faz N+1 para cores; `observeSessions` coleta tudo no `ViewModel` e dispara `refreshMetrics()` a cada mutação (duplicado na importação), sem cancelar coroutines anteriores e no dispatcher principal; `getFocusStartMillisForStreak()` lê todos os timestamps históricos para RAM e cria um `Calendar` por registro (`4.152,7 ms` em `computeMetrics(ALL)` e `292,56 ms` em `90k` chamadas a `Calendar` na `P0`).
  - **Evidência no código:** `PlanAndSessionDaos.kt:229-262, 286-287`; `SessionAndReviewRepositoryHelper.kt:177-219`; `MainViewModel.kt:102-103, 139-142, 318-327, 362-364`; `DomainLogic.kt:282-292`; `DateUtils.kt:13-21`.
  - **Arquivos efetivamente alterados:** `Daos.kt` (`SubjectMetricRow`, `SessionTimestampRow`, `SubjectDao.observeChanged()`), `PlanAndSessionDaos.kt` (`observeSessionsAll`/`observeSessionsInRange`, `SessionDao.observeChanged()`, `getSubjectMetricsAll`/`getSubjectMetricsInRange`, `getFocusTimestampsFirstPage`/`getFocusTimestampsAfter`, remoção de `getSubjectColorToken`), `RepositoryContracts.kt` (`observeMetricsInvalidation()`), `SessionAndReviewRepositoryHelper.kt`, `StudyRepositoryImpl.kt`, `MainViewModel.kt` e `Stage7FeaturesTest.kt:226` (adaptação de chamada `observeSessionsAll()`). *(Observação: `DataMappers.kt` não existe no repositório; projeções foram declaradas em `Daos.kt`.)*
  - **Solução implementada:** (1) `IS NULL OR` substituído por métodos DAO específicos (`All` vs. `InRange`); (2) agregação `COALESCE(SUM(...), 0)` por `subject_id` direto no SQL com `LEFT JOIN subjects` trazendo `name` e `color_token` (zero N+1, sem `notes`/`session_uid`); (3) streak (`RN016`) reimplementado via `computeStreak(...)` com lotes progressivos keyset (`STREAK_BATCH_SIZE = 256`, **sem `LIMIT` fixo**), reutilizando uma única instância de `Calendar` e parando apenas ao comprovar quebra de dia civil local ou fim dos registros; (4) `MainViewModel` passou a observar `observeMetricsInvalidation().conflate()` (`study_sessions` + `subjects`), cancela `metricsJob` anterior com token de geração (`metricsGeneration`), executa `computeMetrics` em `Dispatchers.IO` e removeu o recálculo duplicado em `importBackupJson()`.
  - **Alternativas consideradas e justificativa:** um `LIMIT` fixo (como o `LIMIT 2000` usado apenas como sondagem sintética na `P0`) poderia truncar streaks reais de usuários com anos de uso contínuo e muitas sessões/dia; já agregar via `strftime(..., 'localtime')` direto no SQLite arrisca divergência de TZ/DST. A leitura ordenada em lotes progressivos até a primeira quebra comprovada preserva 100% da regra de calendário JVM/Android em fuso local e horário de verão sem teto artificial.
  - **Resultados verificados (`P1` vs. `P0`, Robolectric `sdk=36` em memória, mediana de 5 execuções):**
    - **`100.000` sessões (cenário com streak real de 9 dias antes do gap):** `computeMetrics(ALL)` caiu de **`4.152,7 ms` (`P0`) → `72,57 ms` (`-98,3%`, meta `<= 250 ms` ✅)**; `computeMetrics(DAYS_30)` = **`2,40 ms` (meta `<= 80 ms` ✅)**; SQL puro `getSubjectMetricsAll()` = `68,43 ms` / `InRange(30d)` = `0,97 ms`; `computeStreak()` = **`1,04 ms` (meta `<= 20 ms` ✅)**.
    - **Progressão (`1k` / `10k` / `50k` / `100k`):** `computeMetrics(ALL)` = `4,37` / `8,06` / `34,25` / `72,57 ms`; `computeMetrics(DAYS_30)` = `4,16` / `2,48` / `2,29` / `2,40 ms`; `computeStreak()` = `1,65` / `1,22` / `1,03` / `1,04 ms`.
    - **Pior caso extremo (365 dias contínuos sem gap cobrindo 100% das `100.000` sessões):** `computeMetrics(ALL)` = `263,69 ms` (`-93,7%` vs. `4.152,7 ms` na `P0`), `DAYS_30` = `207,08 ms`, `DAYS_7` = `177,89 ms`, `streak = 365` preservado integralmente sem truncamento (~390 lotes de `256` linhas). *(Limitação conhecida: no caso extremo de décadas/ano inteiro sem gap sobre 100k linhas, o lote de `256` gera múltiplas idas ao SQLite; sem `LIMIT` fixo o resultado permanece 100% exato.)*
    - **`EXPLAIN QUERY PLAN` (`v5` sem novos índices):** `metricsAll` = `SCAN ss USING INDEX index_study_sessions_subject_id | SEARCH s USING INTEGER PRIMARY KEY (rowid=?) LEFT-JOIN | USE TEMP B-TREE FOR ORDER BY`; `metricsRange` = `SEARCH ss USING INDEX index_study_sessions_started_at_millis (started_at_millis>? AND started_at_millis<?) | SEARCH s ... | USE TEMP B-TREE FOR GROUP BY | USE TEMP B-TREE FOR ORDER BY`; `streakFirst` = `SCAN study_sessions USING INDEX index_study_sessions_started_at_millis`; `streakAfter` = `SEARCH study_sessions USING INDEX index_study_sessions_started_at_millis (started_at_millis<?)`. Zero `IS NULL OR`.
  - **Testes executados e status:** `P1MetricsAndStreakTest` (`5/5` aprovados: equivalência de métricas em todos os períodos + `NULL` subject + `MANUAL`/pausas, equivalência do streak em `UTC`/`America/Sao_Paulo`/`America/New_York`/`Pacific/Auckland` com virada de ano, ano bissexto `2024-02-29`, DST 23h/25h, `23:59:59.999` vs. `00:00:00.000`, empates e datas futuras, streak multi-lote de `600` dias com `batchSize = 256` e `7`, invalidação reativa em insert/update/rename-recolor/delete via DAO Room e `EXPLAIN QUERY PLAN`). Benchmark temporário removido após coleta.
  - **Critério de aceitação verificável:** **Atendido** — equivalência de `100%` nos cenários de streak e métricas (incluindo multi-lote sem `LIMIT` fixo), zero N+1 em `SessionDao`, `EXPLAIN QUERY PLAN` com `SEARCH` em métricas por período e streak keyset, e metas da `P0` atendidas no cenário realista (com limitação transparente do pior caso contínuo de 365 dias sobre 100k linhas). *(Dependência `P1 → P4` liberada.)*

- [x] **P2 · Isolamento do Tick do Temporizador Fora da Raiz** *(Decisão final: **`Go` — Implementação Preventiva** · **Concluída e validada**; subitem `BOOT_COUNT` **`Descartado`**)*
  - **Problema:** `PomodoroController` emite `_state` a cada `500 ms` e `EditalFocoAppUI` coleta `pomodoroState` na raiz do grafo Compose, acoplando a observação do tick de alta frequência ao shell superior (`Scaffold`, `NavigationBar`/`NavigationRail`, `NavHost`), mesmo fora da aba `Foco`.
  - **Evidência no código e na `P0`:** `PomodoroController.kt:449-472`; `PomodoroSnapshotHelper.kt:13-15`; `EditalFocoAppUI.kt:92, 155, 228`; `FocusScreen.kt:74, 101`; `FocusTimerSection.kt`. Na `P0`, `1.000` chamadas a `currentBootCount` consumiram apenas **`39,40 ms`** (`~0,039 ms/chamada`), razão pela qual **o subitem `BOOT_COUNT` permanece descartado e inalterado**. Não há medição real de recomposições/jank/bateria em aparelho físico neste ambiente.
  - **Arquivos efetivamente alterados:** `DomainModels.kt` (`PomodoroTick`), `PomodoroController.kt` (`tick: StateFlow<PomodoroTick>`, `updateTick` apenas em transições estruturais e no loop de `500 ms`, sem tocar em `_state` nem `BOOT_COUNT`), `MainViewModel.kt` (`val timerTick`), `EditalFocoAppUI.kt` (encaminha `viewModel.timerTick` sem coletar), `FocusScreen.kt` (encaminha `timerTickFlow` opcional sem coletar), `FocusTimerSection.kt` (coleta `timerTickFlow` somente no escopo da página ativa) e `FocusRedirectActivity.kt` (coleta `controller.tick` e repassa `pomodoroTick` opcional para `RedirectScreen`).
  - **Solução implementada:** separação estrutural entre `PomodoroState` (status, modo, contexto, bloqueador, totais do dia) e `PomodoroTick` (`remainingMillis`, `totalMillis`, `progress`). O loop `startTickLoop()` emite exclusivamente em `_tick`. `EditalFocoAppUI` e `FocusScreen` apenas repassam a referência `StateFlow<PomodoroTick>` sem observá-la. `BOOT_COUNT` permaneceu intacto.
  - **Verificação estrutural e testes:** inspeção via `grep` confirmou zero coleta de `timerTick` e zero leitura de `remainingMillis`/`.progress` em `EditalFocoAppUI.kt` e `FocusScreen.kt`; `P2TimerTickIsolationTest` (`3/3` aprovados: `_state` não reemite durante múltiplos ticks de `500 ms` enquanto `_tick` atualiza; pausa/parada e ativação/desativação do bloqueador preservadas; `FocusScreen` atualiza `timer_display` via `tickFlow` sem alterar `PomodoroState`; `RedirectScreen` exibe tempo de `pomodoroTick`) e `EditalFocoRobolectricTest` (`16/16` aprovados).
  - **Critério de aceitação verificável (estrutural e funcional):** **Atendido** — sem reivindicar ganhos numéricos não medidos de recomposições, jank ou bateria em hardware físico (permanecem pendentes de dispositivo real).

- [x] **P3 · Carga Sob Demanda da Lista de Aplicativos do Bloqueador** *(Decisão final: **`Go` — Implementação Preventiva** · **Concluída e validada**)*
  - **Problema:** `MainViewModel.init` executa `blocker.queryLaunchableApps()` em toda inicialização do aplicativo mesmo quando o usuário nunca abre `Configurações → Bloqueador local → Apps`.
  - **Evidência no código e na `P0`:** `MainViewModel.kt:143-145, 338-342`; `FocusBlockerScreen.kt`; `BlockerRulesTabs.kt`. Na `P0`, `queryLaunchableApps()` levou `24,46 ms` com `count = 0` e **`1,99 ms` com `150` pacotes simulados no `ShadowPackageManager`** — sem medir o custo real de IPC Binder contra `PackageManager` em aparelho físico.
  - **Arquivos efetivamente alterados:** `MainViewModel.kt` (`InstalledAppsUiState`, remoção de `queryLaunchableApps()` do `init`, `ensureInstalledAppsLoaded()` com cache em memória e `refreshInstalledApps()` explícito com cancelamento de job anterior), `FocusBlockerScreen.kt` (chama `ensureInstalledAppsLoaded()` ao abrir o seletor e repassa `isLoading` e `onRefresh`) e `BlockerRulesTabs.kt` (`AppPickerDialog` delega a `AppPickerContent` com estados explícitos carregando / vazio / busca vazia / carregado e botão `"Atualizar"`).
  - **Solução implementada:** a inicialização do `MainViewModel` não consulta mais `PackageManager`. A primeira abertura do seletor dispara a carga em `Dispatchers.IO`; reaberturas reaproveitam o cache em memória (`hasLoaded = true`) sem novas consultas. Somente a ação explícita `"Atualizar"` refaz a leitura.
  - **Testes executados e status:** `P3InstalledAppsLazyLoadTest` (`4/4` aprovados: `0` chamadas em `MainViewModel.init`, `1` chamada na primeira abertura, `0` chamadas redundantes em reaberturas via cache, `2ª` chamada apenas no refresh explícito; `AppPickerContent` testado nos estados carregando, vazio, busca vazia, lista carregada e seleção). *(Limitação de ambiente registrada: `AlertDialog` envolvendo `OutlinedTextField(label, fillMaxWidth)` disparou `AppNotIdleException` no `RobolectricIdlingStrategy` sob `sdk=36`, razão pela qual o teste Compose validou o `AppPickerContent` extraído; a abertura do diálogo em aparelho físico permanece pendente de validação manual.)*
  - **Critério de aceitação verificável (estrutural e funcional):** **Atendido** — sem reivindicar ganhos numéricos não medidos de *cold start* ou IPC Binder em hardware real.

- [x] **P4 · Histórico de Sessões com Rolagem Infinita Keyset em SQLite (Sem Novas Bibliotecas)** *(Decisão final: **`Go` — Prioridade Crítica** · **Concluída**)*
  - **Problema:** `SessionDao.observeSessions()` e `MainViewModel.sessions` mantinham 100% do histórico em RAM e `MetricsScreen` filtrava toda a lista na main thread a cada mudança (`1.239,6 ms / +31,4 MB` em `50k` e `4.103,5 ms / +62,0 MB` em `100k` na `P0`).
  - **Arquivos modificados:** `PlanAndSessionDaos.kt` (8 consultas keyset explícitas: `getSessionsPageAllFirst`/`After`, `getSessionsPageInRangeFirst`/`After`, `getSessionsPageBySubjectFirst`/`After`, `getSessionsPageBySubjectInRangeFirst`/`After`; `observeSessionsAll()`/`observeSessionsInRange()` preservadas para compatibilidade com testes de repositório existentes), `RepositoryContracts.kt`, `SessionAndReviewRepositoryHelper.kt`, `StudyRepositoryImpl.kt` (`getSessionsPage`), `MainViewModel.kt` (`SessionHistoryState`, remoção de `val sessions: StateFlow<List<StudySession>>` ilimitado, `SESSION_PAGE_SIZE = 30` com busca `limit + 1`, deduplicação por `id`, cancelamento por `historyGeneration`, proteção da emissão inicial de `observeMetricsInvalidation()` para não cancelar carregamento/paginação disparado pelo usuário e reconciliação em mutações subsequentes), `MetricsScreen.kt` (remoção de `viewModel.sessions` e do filtro em memória Kotlin; gatilho de rolagem via `LazyListState` + `snapshotFlow` a 5 itens do fim, chips ligados a `selectHistorySubjectFilter`, estados de carregamento inicial/vazio/rodapé).
  - **Solução implementada:** paginação **keyset** pura em Room/SQLite + Compose `LazyColumn` (zero Paging 3, zero `OFFSET`, zero `IS NULL OR`, zero `OR` sem limite superior), com ordenação estável `(started_at_millis DESC, id DESC)` e predicado `started_at_millis <= :cursorMillis AND (started_at_millis < :cursorMillis OR id < :cursorId)`.
  - **Comparação `P4` vs `P0` (Robolectric `sdk=36`, in-memory, mediana de 5, `12` disciplinas com `subj1` = 55% e `subj12` = 1%):**
    - **`1.000` sessões:** `no_analyze` `allFirst = 1,60 ms` · `allMid = 1,46 ms` · `allTail = 1,52 ms` · `range30 = 1,44 ms` · `s1First = 1,71 ms` · `s1Mid = 1,57 ms` · `s12First = 0,93 ms` · `s12Mid = 0,70 ms` · `heapDelta = 0,72 MB`.
    - **`10.000` sessões:** `no_analyze` `allFirst = 1,26 ms` · `allMid = 1,37 ms` · `allTail = 0,98 ms` · `range30 = 1,45 ms` · `s1First = 3,23 ms` · `s1Mid = 2,86 ms` · `s12First = 0,94 ms` · `s12Mid = 0,74 ms` · `heapDelta = 0,71 MB` | `with_analyze`: `allMid = 0,70 ms` · `s1Mid = 0,71 ms` · `s1Range = 0,62 ms` · `s1First = 3,20 ms`.
    - **`50.000` sessões:** `no_analyze` `allFirst = 0,73 ms` · `allMid = 0,58 ms` · `allTail = 0,61 ms` · `range30 = 0,77 ms` · `s1First = 12,99 ms` · `s1Mid = 10,44 ms` · `s12First = 0,89 ms` · `s12Mid = 0,87 ms` · `heapDelta = 0,80 MB` *(P0: `1.239,6 ms / +31,4 MB`)* | `with_analyze`: `s1Mid = 0,53 ms` · `s1Range = 0,53 ms` · `s1First = 13,22 ms`.
    - **`100.000` sessões:** `no_analyze` `allFirst = 0,62 ms` · `allMid = 0,64 ms` · `allTail = 0,57 ms` · `range30 = 0,51 ms` · `s1First = 25,66 ms` · `s1Mid = 20,68 ms` · `s12First = 1,30 ms` · `s12Mid = 1,22 ms` · `s1Range = 15,37 ms` · `s12Range = 1,14 ms` · `heapDelta = 0,61 MB` *(P0: **`4.103,5 ms / +62,0 MB`** → **`-99,98%` latência** e **`-99,0%` heap** sem filtro!)* | `with_analyze`: `allFirst = 0,55 ms` · `allMid = 0,55 ms` · `allTail = 0,52 ms` · `range30 = 0,47 ms` · `s1Mid = 0,60 ms` · `s1Range = 0,50 ms` · `s1First = 25,68 ms` · `s12First = 1,37 ms` · `s12Mid = 1,52 ms` · `s12Range = 1,61 ms` · `heapDelta = 0,63 MB`.
    - **SQLite bruto em `100k` (`allMid`):** `0,184 ms` (`no_analyze`) / `0,167 ms` (`with_analyze`) *(meta `<= 1 ms` ✅)*.
  - **`EXPLAIN QUERY PLAN` (`v5`, sem novos índices, `100k`):**
    - Sem `ANALYZE`: `allFirst` = `SCAN ss USING INDEX index_study_sessions_started_at_millis`; `allAfter` = `SEARCH ss USING INDEX index_study_sessions_started_at_millis (started_at_millis<?)`; `rangeFirst`/`rangeAfter` = `SEARCH ss USING INDEX index_study_sessions_started_at_millis (started_at_millis>? AND started_at_millis<?)`; `subj*` = `SEARCH ss USING INDEX index_study_sessions_subject_id (subject_id=?) | ... | USE TEMP B-TREE FOR ORDER BY`.
    - Com `ANALYZE`: `subj1After`/`subj12After` passam para `SEARCH ss USING INDEX index_study_sessions_started_at_millis (started_at_millis<?)` e `subj1Range`/`subj12Range` passam para `SEARCH ss USING INDEX index_study_sessions_started_at_millis (started_at_millis>? AND started_at_millis<?)` (eliminando `TEMP B-TREE` em paginação e período). `subj1First` e `subj12First` mantêm `SEARCH ss USING INDEX index_study_sessions_subject_id (subject_id=?) | ... | USE TEMP B-TREE FOR ORDER BY` por não terem limite superior de data na página 1 e por os índices compostos terem sido descartados em `P6` (`+41,9%` escrita / `+25,4%` disco).
  - **Limitação e decisão sobre `ANALYZE`:** nenhum disparo automático de `ANALYZE`/`PRAGMA optimize` foi adicionado nesta etapa porque mesmo sem `ANALYZE` todas as variantes permaneceram `<= 30 ms` em `100k` (pior caso `s1First = 25,66 ms`). Reavaliar `PRAGMA optimize` leve apenas se dispositivos físicos com alta concentração (`> 50%` em uma disciplina) mostrarem engasgo. Validação visual de rolagem contínua em aparelho físico permanece pendente.
  - **Testes executados e status:** `P4SessionKeysetPaginationTest` (`4/4` aprovados: empate de timestamps através de fronteiras de página sem duplicação/omissão; 4 combinações de filtro; paginação + mutações insert/edit/delete + troca rápida de filtro/período no `MainViewModel`; `EXPLAIN QUERY PLAN` das 8 consultas).
  - **Critério de aceitação verificável:** **Atendido** — `MainViewModel` não expõe nem carrega mais todas as sessões de uma vez; `EXPLAIN QUERY PLAN` sem `IS NULL OR`, sem `OFFSET` e sem `OR` desprotegido; metas pós-`P0` cumpridas (`allFirst/Mid/Tail <= 30 ms` Room, `<= 1 ms` SQLite, heap `<= 2 MB` em `100k`).

- [x] **P5 · Desacoplamento de Revisões e Virtualização do Histórico por Assunto** *(Decisão final: **`Go` — escopo integral aprovado e concluído**; única subparte descartada: keyset interno em `TopicReviewDetailSheet`)*
  - **Problema:** `EditalFocoAppUI` e `SubjectsTab` observavam todas as revisões (incluindo histórico completo), `ReviewsScreen` agrupava `40k–50k` linhas em Kotlin apenas para exibir próxima pendência/contagem (`315,4 ms` em `50k` e **`1.121,6 ms`** em `100k` na `P0`), e `TopicReviewDetailSheet` renderizava o histórico em `Column + verticalScroll` (`1,70–2,01 s` para `500–1.000` itens).
  - **Arquivos efetivamente modificados:** `Daos.kt` (`TopicReviewSummaryRow`), `DomainModels.kt` (`TopicReviewSummary`), `RepositoryMappers.kt` (`TopicReviewSummaryRow.toDomain()`), `PlanAndSessionDaos.kt` (`ReviewDao.observePendingTasks`, `observePendingDueDaysForTopic`, `observeTopicReviewSummaries`, `observeTasksForTopic`; `observeTasks()` preservada para compatibilidade com testes de repositório existentes), `RepositoryContracts.kt`, `SessionAndReviewRepositoryHelper.kt`, `StudyRepositoryImpl.kt`, `MainViewModel.kt` (remoção de `val reviewTasks: StateFlow<List<ReviewTask>>`, exposição dos 4 fluxos sob demanda), `EditalFocoAppUI.kt` (coleta de `observePendingReviewTasks()` apenas com `StartSessionSheet` aberto), `SubjectsTab.kt` (sem coleta global de revisões), `SimpleReviewSheet.kt` (parâmetro `observePendingDueDays` sob demanda por `topicId`, mantendo `existingTasks` opcional), `ReviewsScreen.kt` (projeção SQL agregada por assunto + `today` atualizado em `ON_RESUME` + `observeReviewTasksForTopic` somente com o detalhe aberto) e `TopicReviewDetailSheet.kt` (`LazyColumn` com chaves estáveis, sem paginação keyset interna).
  - **Itens entregues (`P5.1`–`P5.5`):**
    1. **`P5.1` (`StartSessionSheet`):** observa exclusivamente `status = 'PENDING'`, ordenando por `(due_date_epoch_day ASC, stage_index ASC, t.title ASC)` apenas enquanto o modal está aberto.
    2. **`P5.2` (`SimpleReviewSheet`):** consulta `due_date_epoch_day` pendentes apenas para o `topicId` selecionado; preserva fluxo `PostSessionSheet → SimpleReviewSheet` e detecção de duplicidade em modo automático e manual.
    3. **`P5.3` (`ReviewsScreen`):** projeção SQLite `GROUP BY t.id` trazendo `next_pending_due_day`, `has_overdue`, `has_today` e `completed_count` (preservando inclusive assuntos com pendência atrasada e pendência para hoje simultaneamente) + atualização de `today` via `Lifecycle.Event.ON_RESUME`.
    4. **`P5.4` (`TopicReviewDetailSheet`):** consulta apenas `WHERE rt.topic_id = :topicId` com `LazyColumn` e chaves estáveis; **sem paginação keyset interna** (descartada conforme plano aprovado).
    5. **`P5.5` (Desacoplamento global):** `MainViewModel.reviewTasks` removido; `EditalFocoAppUI` e `SubjectsTab` não observam mais o histórico completo de `review_tasks` (grep: `0` referências restantes a `reviewTasks` em `app/src/main` e `app/src/test`).
  - **Comparação `P5` vs `P0` (Robolectric `sdk=36`, SQLite em disco, **SQLite / Room / Compose separados**):**
    - **SQLite bruto vs Room (`1.000`–`100.000` sessões, massa de estresse `499`–`48.370` revisões, `120`–`300` assuntos, mediana/p95):**
      - `1k` (`499` rev, `98` pend): `oldAll` SQLite `2,96/4,38 ms` / Room `6,58/9,49 ms` · `pending` SQLite `1,01/1,30 ms` / Room `2,45/3,54 ms` · `summary` SQLite `1,27/1,43 ms` / Room `2,69/2,90 ms` · `dueDays` SQLite `0,335 ms` / Room `1,451 ms` · `topicDetail` SQLite `0,356 ms` / Room `1,272 ms`.
      - `10k` (`4.969` rev, `972` pend): `oldAll` SQLite `14,27/16,97 ms` / Room `29,83/32,38 ms` · `pending` SQLite `3,40/3,58 ms` / Room `7,42/7,66 ms` · `summary` SQLite `4,08/4,27 ms` / Room `5,37/6,29 ms` · `dueDays` SQLite `0,234 ms` / Room `1,140 ms` · `topicDetail` SQLite `0,490 ms` / Room `1,355 ms`.
      - `50k` (`24.450` rev, `4.448` pend): `oldAll` SQLite `204,74/205,90 ms` / Room `262,50/268,21 ms` · `pending` SQLite `13,83/14,00 ms` / Room `26,93/29,05 ms` · `summary` SQLite `16,16/16,19 ms` / Room `18,86/19,56 ms` · `dueDays` SQLite `0,236 ms` / Room `1,160 ms` · `topicDetail` SQLite `0,762 ms` / Room `1,874 ms`.
      - `100k` estresse (`48.370` rev, **`8.412` pend ~28/assunto**): `oldAll` SQLite `755,20/777,67 ms` / Room `840,22/843,47 ms` *(P0: `239,0 ms` / `1.121,6 ms`)* · `summary` SQLite **`35,76/35,84 ms`** / Room **`37,64/37,90 ms`** *(meta `<= 60 ms` ✅, `-95,5%` vs `oldAll`)* · `dueDays` SQLite **`0,247 ms`** / Room **`1,136 ms`** · `topicDetail` SQLite **`0,905 ms`** / Room **`2,170 ms`** · `pending` estresse (`8.412` linhas): SQLite **`42,55/42,61 ms`** / Room **`67,55/72,55 ms`** *(`-92,0%` vs `oldAll`, porém acima de `10 ms` porque carrega todas as `8.412` pendentes manuais).*
      - `100k` **realista** (`50.000` rev, **`300` pend = 1/assunto pela regra automática**): `pending` SQLite **`1,33/1,93 ms`** / Room **`2,68/2,76 ms`** *(meta **`<= 10 ms` ✅**).*
    - **Compose `TopicReviewDetailSheet` (`LazyColumn` vs `P0` `Column + verticalScroll`):**
      - `50` itens (1ª composição fria): `1.383,2 ms` *(rodada anterior `299,0 ms`; P0: `2.131,9 ms`)* · `200` itens: **`266,6 ms`** *(P0: `943,8 ms`)* · `500` itens: **`254,9 ms`** *(P0: `1.699,6 ms`)* · **`1.000` itens:** **`203,9 ms`** *(rodada anterior `228,8 ms`; P0: **`2.008,4 ms`** → **`-89,8%`**, meta `<= 250 ms` ✅).*
  - **`EXPLAIN QUERY PLAN` (`v5`, sem novos índices nem migração, `100k`):**
    - `PENDING`: `SEARCH rt USING INDEX index_review_tasks_status_due_date_epoch_day (status=?) | SEARCH t USING INTEGER PRIMARY KEY (rowid=?) | SEARCH s USING INTEGER PRIMARY KEY (rowid=?) | USE TEMP B-TREE FOR RIGHT PART OF ORDER BY`.
    - `SUMMARY`: `SCAN t | SEARCH s USING INTEGER PRIMARY KEY (rowid=?) | SEARCH rt USING INDEX index_review_tasks_topic_id (topic_id=?) LEFT-JOIN | USE TEMP B-TREE FOR ORDER BY`.
    - `DUE_DAYS`: `SEARCH review_tasks USING COVERING INDEX idx_review_tasks_unique_pending (topic_id=?)`.
    - `DETAIL`: `SEARCH t USING INTEGER PRIMARY KEY (rowid=?) | SEARCH rt USING INDEX index_review_tasks_topic_id (topic_id=?) | SEARCH s USING INTEGER PRIMARY KEY (rowid=?) | USE TEMP B-TREE FOR ORDER BY`.
  - **Limitações e riscos remanescentes:** (1) sob agendamento manual extremo (`8.412` `PENDING` simultâneas, ~28 por assunto), `observePendingReviewTasks()` levou `67,55 ms` em Room (sem paginação no `StartSessionSheet`, pois o caso realista automático de 1 pendente/assunto ficou em `2,68 ms`); (2) *frame drops*/jank e fluidez de rolagem real em `TopicReviewDetailSheet` permanecem pendentes de dispositivo físico; (3) `AppDatabase.version` e `LocalBackupManager.CURRENT_SCHEMA_VERSION` permanecem em **`5`**.
  - **Testes executados e status:** `P5ReviewOptimizationTest` (`5/5`), `ReviewV5Test` (`7/7`, `CT047`–`CT056`), `V51AdjustmentsTest` (`8/8`, `CT057`–`CT062`) e suíte completa `./gradlew :app:testDebugUnitTest` com **`79/80` aprovados** (única falha pré-existente: `Stage7FeaturesTest.CT042b` pela ausência de `3.json`).
  - **Critério de aceitação verificável:** **Atendido** — todos os 5 itens (`P5.1`–`P5.5`) implementados e validados, `EXPLAIN QUERY PLAN` usando os índices esperados, metas cumpridas (`summary <= 60 ms`, `pending <= 10 ms` no cenário realista e `LazyColumn <= 250 ms` p/ `1k` itens), sem `P6`/`P7`, sem novas dependências e sem alteração de schema/backup.

- [x] **P6 · Índice Parcial `pending_post_summary` e Migração Room `v5 → v6`** *(Decisão final: **`Go` restrito ao índice parcial aprovado** · **Concluída e validada**; índices compostos **rejeitados/descartados**)*
  - **Problema e evidência da `P0`:**
    1. `observePendingPostSummary()` executava full scan de `99.999` linhas + `TEMP B-TREE` (`16,40 ms` em `100k` na baseline `P0`). Os índices compostos `(subject_id, started_at_millis, id)` e `(mode, status, started_at_millis)` foram **deliberadamente rejeitados/descartados** (`+25,4%` disco / `+41,9%` penalidade de escrita).
  - **Arquivos efetivamente modificados / criados:**
    - `app/src/main/java/com/example/data/AppDatabase.kt` (`version = 6`, `MIGRATION_5_6` registrada em `build()`, e `idx_study_sessions_pending_summary` adicionado em `createPartialIndices(db)`).
    - `app/schemas/com.example.data.AppDatabase/6.json` (exportado via KSP; `identityHash = 523a39ac9945fbf2bae84c10328febe7`, diff apenas `"version": 5 → 6`).
    - `app/src/test/java/com/example/P6PendingSummaryIndexTest.kt` (4 testes cobrindo os cenários funcionais, reatividade, `EXPLAIN QUERY PLAN`, `MIGRATION_5_6` a partir de `5.json` com campos/JOINs preservados, preservação de `idx_review_tasks_unique_pending`, ausência dos compostos, `LocalBackupManager.CURRENT_SCHEMA_VERSION == 5` e round-trip *— originalmente `exportToJson`/`importFromJson`, posteriormente migrado para streaming na `P7`* — mantendo ambos os índices parciais).
    - `app/src/test/java/com/example/Stage7FeaturesTest.kt` e `app/src/test/java/com/example/ReviewV5Test.kt` (inclusão de `AppDatabase.MIGRATION_5_6` em `.addMigrations(...)` para que as migrações históricas alcancem `v6`).
    - `LocalBackupManager.kt` **não foi alterado** (`CURRENT_SCHEMA_VERSION = 5`, exportação `v5` e importação `v1–v5` preservadas).
  - **Definição final do índice e consulta otimizada:**
    - Índice parcial (`createPartialIndices` em `onCreate`/`onOpen`): `CREATE INDEX IF NOT EXISTS idx_study_sessions_pending_summary ON study_sessions(ended_at_millis DESC, id DESC) WHERE pending_post_summary = 1`.
    - Consulta real preservada (`SessionDao.observePendingPostSummary()` em `PlanAndSessionDaos.kt:567-584`): `SELECT ... FROM study_sessions ss LEFT JOIN subjects s ... LEFT JOIN topics t ... LEFT JOIN activity_types a ... WHERE ss.pending_post_summary = 1 ORDER BY ss.ended_at_millis DESC, ss.id DESC LIMIT 1`.
    - **Nota crítica de validação Room (`onValidateSchema`):** uma tentativa inicial de criar `idx_study_sessions_pending_summary` dentro de `MIGRATION_5_6` falhou em `AppDatabase_Impl` (`IllegalStateException: Migration didn't properly handle: study_sessions`), pois o Room `2.7.0` lê `PRAGMA index_list` (`origin = 'c'`) após `migrate()` e compara estritamente com `@Entity` (que não suporta cláusula `WHERE` parcial). Seguindo exatamente o padrão já existente em `MIGRATION_2_3`/`3_4`/`4_5`, `MIGRATION_5_6` executa `DROP INDEX IF EXISTS` para ambos os índices parciais antes da validação, e `Callback.onOpen` recria ambos via fonte única `createPartialIndices(db)` — sem duplicação de DDL e sem contornar a validação do Room.
  - **Evidência do `EXPLAIN QUERY PLAN` e `.stats on` (SQLite `3.40.1` / CLI `3.53.4`):**
    - **Antes (`v5`):** `SCAN ss | SEARCH s USING INTEGER PRIMARY KEY (rowid=?) LEFT-JOIN | SEARCH t USING INTEGER PRIMARY KEY (rowid=?) LEFT-JOIN | SEARCH a USING INTEGER PRIMARY KEY (rowid=?) LEFT-JOIN | USE TEMP B-TREE FOR ORDER BY` (`Fullscan Steps: 99999`, `Sort Operations: 1` em `100k`).
    - **Depois (`v6`):** `SCAN ss USING INDEX idx_study_sessions_pending_summary | SEARCH s USING INTEGER PRIMARY KEY (rowid=?) LEFT-JOIN | SEARCH t USING INTEGER PRIMARY KEY (rowid=?) LEFT-JOIN | SEARCH a USING INTEGER PRIMARY KEY (rowid=?) LEFT-JOIN` (`Fullscan Steps: 0`, `Sort Operations: 0` em `1k`–`100k`, sem `USE TEMP B-TREE FOR ORDER BY`).
  - **Medições pós-implementação (camadas separadas — `v5` vs. `v6`, bancos em disco, modo `WAL`):**
    - **A. SQLite bruto (`Python sqlite3 3.40.1` / CLI `3.53.4`, `15–25` iterações):**
      - `1.000` sessões: `v5` `med = 0,156 ms` / `p95 = 0,954 ms` (`319.488 B`) → `v6` **`med = 0,016 ms`** / `p95 = 0,050 ms` (`323.584 B`, `+4.096 B` / `+1,282%` — 1 página fixa).
      - `10.000` sessões: `v5` `med = 1,364 ms` / `p95 = 2,834 ms` (`1.798.144 B`) → `v6` **`med = 0,015 ms`** / `p95 = 0,033 ms` (`1.802.240 B`, `+4.096 B` / `+0,228%`).
      - `50.000` sessões: `v5` `med = 9,783 ms` / `p95 = 18,880 ms` (`8.724.480 B`) → `v6` **`med = 0,015 ms`** / `p95 = 0,023 ms` (`8.728.576 B`, `+4.096 B` / `+0,047%`).
      - `100.000` sessões: `v5` `med = 18,652 ms` / `p95 = 23,945 ms` (`17.625.088 B`) → `v6` **`med = 0,016 ms`** / `p95 = 0,028 ms` (`17.629.184 B`, **`+4.096 B` / `+0,023%`**, **`~1.165x`** mais rápido, meta `<= 0,1 ms` ✅ e disco `<= +1%` ✅).
      - **Escrita em lote `100k` (5 rodadas alternadas pareadas):** `v5` `med = 1.697,8 ms` (`[1620.2, 1556.9, 1697.8, 1859.1, 1729.8]`) → `v6` `med = 1.725,1 ms` (`[1631.7, 1609.1, 1725.1, 1786.3, 1805.8]`), delta **`+27,3 ms` (`+1,61%`, meta `< 2%` ✅)**. *(Variação de execução única no container explica a diferença frente a `+0,4%` da `P0`.)*
    - **B. Room (`StudyRepositoryImpl.observePendingPostSummarySession().first()`, Robolectric `sdk=36`, DB em disco, `10–20` iterações):**
      - `1.000` sessões: `v5` `med = 2,897 ms` / `p95 = 8,642 ms` (`327.680 B`) → `v6` `med = 2,124 ms` / `p95 = 8,997 ms` (`331.776 B`, `+4.096 B` / `+1,250%`).
      - `10.000` sessões: `v5` `med = 2,747 ms` / `p95 = 3,637 ms` (`1.802.240 B`) → `v6` `med = 1,463 ms` / `p95 = 2,642 ms` (`1.806.336 B`, `+4.096 B` / `+0,227%`).
      - `50.000` sessões: `v5` `med = 12,102 ms` / `p95 = 13,027 ms` (`8.773.632 B`) → `v6` `med = 1,687 ms` / `p95 = 2,144 ms` (`8.777.728 B`, `+4.096 B` / `+0,047%`, `-86,1%`).
      - `100.000` sessões: `v5` `med = 17,062 ms` / `p95 = 20,992 ms` (`17.661.952 B`) → `v6` **`med = 1,819 ms`** / `p95 = 2,982 ms` (`17.666.048 B`, **`+4.096 B` / `+0,023%`**, **`-89,3%` / `~9,4x`**, overhead fixo residual de `Flow`/InvalidationTracker/mapeamento do Room).
  - **Testes executados e status:** `P6PendingSummaryIndexTest` (`4/4`), `ReviewV5Test`, `Stage7FeaturesTest` (`CT042b` continua única falha pré-existente) e suíte completa `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --console=plain` com **`83/84` aprovados** + `compile_applet` aprovado. Benchmark temporário `P6BenchmarkTempTest.kt` removido após a coleta.
  - **Limitações remanescentes:** (1) o índice parcial existe em runtime após `Callback.onCreate`/`onOpen` (não em `@Entity` / `6.json`) — se um cliente externo abrir o arquivo SQLite diretamente logo após `migrate()` sem acionar `onOpen`, o índice só será criado na próxima abertura via `AppDatabase.build(...)`; (2) `N = 1.000` mostra `+1,25%`/`+1,28%` em disco porque 1 única página SQLite (`4.096 B`) representa fração maior de um banco pequeno (`~320 KB`), convergindo para `+0,023%` em `100k`; (3) sem medição em hardware Android físico.
  - **Critério de aceitação verificável:** **Atendido** — `MIGRATION_5_6` e `6.json` validados; `idx_review_tasks_unique_pending` preservado; `EXPLAIN QUERY PLAN` usando `idx_study_sessions_pending_summary` sem `SCAN ss` nem `TEMP B-TREE` (`0,016 ms <= 0,1 ms` em SQLite bruto `100k`); penalidade de escrita pareada `+1,61%` (`< 2%`) e tamanho `+0,023%` (`<= +1%` em `100k`); índices compostos ausentes; backup JSON mantido em `v5`.

- [x] **P7 · Backup e Restauração JSON em Streaming (`JsonWriter` / `JsonReader`)** *(Concluída e validada — Decisão final: **`Go`**)*
  - **Diagnóstico e baseline reproduzida antes da alteração (`org.json` DOM + `String`/`readText()`/`toByteArray()`):** mesma massa sintética determinística (`50k` sessões / `25k` revisões e `100k` sessões / `40k` revisões, `12` disciplinas, `300` assuntos, `11` tipos, Robolectric `sdk=36`, DB Room `v6` em disco, `4` vCPUs):
    - **`-Xmx192m` e `-Xmx256m`:** **`OutOfMemoryError: Java heap space`** já durante a **exportação `50k`**.
    - **`-Xmx512m`:** `50k` export `35,00 MB` (`1.618,4 ms`, `peakDelta +296,9 MB`, `retained +70,0 MB`) / import (`3.656,2 ms`, `peakDelta +336,6 MB`, `retained +0,3 MB`); `100k` export `66,89 MB` (`4.042,3 ms`, `peakDelta +421,4 MB`, `retained +123,3 MB`) / import (`5.877,8 ms`, `peakDelta +303,5 MB`, `retained +0,0 MB`).
  - **Arquivos alterados e criados:**
    - `app/src/main/java/com/example/data/LocalBackupManager.kt` (`586L`): `exportToStream(OutputStream)` com `JsonWriter` compacto + buffer `16 KB` + paginação keyset (`WHERE id > ? ORDER BY id ASC LIMIT 500`, sem fechar stream do chamador); `importFromStream(openInput: () -> InputStream)` em 2 passes com `JsonReader` (`readMetadataPass` validando `schemaVersion in 1..5`, presença de `"tables"` e `END_DOCUMENT` antes de tocar no DB; `importTablesPass` em `withTransaction` com `PRAGMA defer_foreign_keys = ON`, `AppDatabase.createPartialIndices(db)`, `SupportSQLiteStatement` compilado com **`INSERT OR ABORT`**, compatibilidade `v1–v4` e `PRAGMA foreign_key_check` explícito **antes** do `COMMIT`). `exportToJson()` / `importFromJson()` preservados como *delegates* finos. **`CURRENT_SCHEMA_VERSION = 5` inalterado** (separado do Room `v6`).
    - `app/src/main/java/com/example/ui/viewmodel/MainViewModel.kt` (`537L`): `exportBackupToStream` / `importBackupFromStream` substituindo os wrappers em `String`.
    - `app/src/main/java/com/example/ui/screens/SettingsScreen.kt` (`387L`): launchers SAF conectam `ContentResolver.openOutputStream` / `openInputStream` diretamente em streaming (sem `toByteArray()` nem `readText()`).
    - `app/src/test/java/com/example/P7StreamingBackupTest.kt` (`301L`, `4` `@Test`): round-trip completo (nulos, Unicode, settings, JSON compacto e ambos os índices parciais), chaves raiz reordenadas e tabelas filhas antes das pais, compatibilidade `v1–v5` e rollback integral em JSON corrompido/truncado/lixo final/FK quebrada/duplicidade parcial (`dupPendingReview`).
  - **Bugs reais encontrados e corrigidos na validação:**
    1. `PRAGMA defer_foreign_keys = ON` falhando no `COMMIT` deixava a conexão SQLite nativa presa em transação aberta (`cannot start a transaction within a transaction`); corrigido executando `PRAGMA foreign_key_check` explícito **antes** de sair de `withTransaction`, garantindo `ROLLBACK` limpo.
    2. `INSERT OR REPLACE` sobrescrevia silenciosamente linhas duplicadas (`idx_review_tasks_unique_pending` / PK); trocado para **`INSERT OR ABORT`** (seguro pois as tabelas são limpas na mesma transação), garantindo erro e rollback total.
  - **Comparação antes vs. depois (mesma massa, JVM e DB em disco; tempo limpo sem sonda GC vs. sonda `System.gc()` ~`150 ms` para heap vivo):**

| Cenário (`50k` / `100k`) | Heap | Antes (`org.json` DOM) | Depois — sem sonda GC (`tempo` / `raw peakDelta` / `retido`) | Depois — com sonda GC (`tempo` / `raw` / **`liveGc`** / `retido`) | Arquivo JSON |
| :--- | :---: | :--- | :---: | :---: | :---: |
| Export `50k` | `-Xmx192m` | **`OOM`** | `2.233,1 ms` / `66,7 MB` / `0,1 MB` | `2.565,6 ms` / `83,6 MB` / **`0,6 MB`** / `0,1 MB` | `35,00 → 23,47 MB` (`-32,9%`) |
| Import `50k` | `-Xmx192m` | — *(não alcançou)* | `3.478,2 ms` / `67,0 MB` / `0,2 MB` | `3.709,1 ms` / `7,0 MB` / **`0,7 MB`** / `0,3 MB` | — |
| Export `100k` | `-Xmx192m` | — *(não alcançou)* | `3.530,8 ms` / `67,1 MB` / `0,0 MB` | `4.110,1 ms` / `95,5 MB` / **`0,5 MB`** / `0,0 MB` | `66,89 → 44,97 MB` (`-32,8%`) |
| Import `100k` | `-Xmx192m` | — *(não alcançou)* | `5.255,3 ms` / `66,0 MB` / `0,0 MB` | `6.082,8 ms` / `7,0 MB` / **`0,6 MB`** / `0,0 MB` | — |
| Export `50k` | `-Xmx256m` | **`OOM`** | `2.168,6 ms` / `72,2 MB` / `0,1 MB` | `2.592,7 ms` / `114,1 MB` / **`0,6 MB`** / `0,1 MB` | `23,47 MB` |
| Import `50k` | `-Xmx256m` | — *(não alcançou)* | `3.637,6 ms` / `69,4 MB` / `0,2 MB` | `3.723,4 ms` / `10,1 MB` / **`0,7 MB`** / `0,2 MB` | — |
| Export `100k` | `-Xmx256m` | — *(não alcançou)* | `3.244,1 ms` / `72,1 MB` / `0,0 MB` | `4.705,4 ms` / `150,0 MB` / **`0,5 MB`** / `0,0 MB` | `44,97 MB` |
| Import `100k` | `-Xmx256m` | — *(não alcançou)* | `4.852,2 ms` / `72,0 MB` / `0,0 MB` | `4.628,0 ms` / `8,5 MB` / **`0,1 MB`** / `0,0 MB` | — |
| Export `50k` | `-Xmx512m` | `1.618,4 ms` / `296,9 MB` / `ret 70,0 MB` | `2.078,7 ms` / `91,7 MB` / `0,1 MB` | `3.007,0 ms` / `172,1 MB` / **`0,6 MB`** / `0,0 MB` | `23,47 MB` |
| Import `50k` | `-Xmx512m` | `3.656,2 ms` / `336,6 MB` / `ret 0,3 MB` | `3.111,0 ms` / `59,7 MB` / `0,0 MB` | `3.593,6 ms` / `6,1 MB` / **`0,6 MB`** / `0,0 MB` | — |
| Export `100k` | `-Xmx512m` | `4.042,3 ms` / `421,4 MB` / `ret 123,3 MB` | `3.480,5 ms` / `167,1 MB` / `0,0 MB` | `4.208,6 ms` / `174,1 MB` / **`0,6 MB`** / `0,0 MB` | `44,97 MB` |
| Import `100k` | `-Xmx512m` | `5.877,8 ms` / `303,5 MB` / `ret 0,0 MB` | `5.290,5 ms` / `111,8 MB` / `0,0 MB` | `5.678,2 ms` / `8,5 MB` / **`0,3 MB`** / `0,0 MB` | — |

  - **Nota metodológica honesta (Eden vs. heap vivo):** sem GC forçado, a métrica bruta `peakDeltaMb` cresce até o gatilho de geração jovem do G1GC (Temurin 21), ficando completamente plana entre `50k` (`66,7 MB`) e `100k` (`67,1 MB`) em `-Xmx192m`. Ao acionar a sonda periódica `System.gc()`, o **heap vivo alcançável (`liveGcPeakDeltaMb`)** permanece em **`0,1–0,7 MB`** em todos os cenários e tetos (`<= 24 MB` ✅) e o retido pós-operação em **`0,0–0,3 MB`** (contra `70,0–123,3 MB` retidos na exportação DOM em `-Xmx512m`). A execução sem GC forçado é anterior apenas à troca `INSERT OR REPLACE → INSERT OR ABORT` (mesmo padrão de alocação).
  - **Testes executados e status (entrega inicial da `P7`):** `P7StreamingBackupTest` (`4/4`) e suíte completa `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --console=plain` com **`87/88` aprovados** (única falha pré-existente: `Stage7FeaturesTest.CT042b`, ausência de `3.json`) + `compile_applet` aprovado. Benchmark temporário e init script (`/tmp/heap192.gradle`) removidos após a coleta.
  - **Correções pontuais de robustez da `P7` (pós-auditoria, sem criar `P8`):**
    1. **Remoção das APIs que materializam o JSON inteiro (`exportToJson()` e `importFromJson()`):** o módulo `:app` é `com.android.application` (sem publicação como biblioteca nem consumidores externos). Inventário completo das referências antes da remoção: zero chamadores em produção (`MainViewModel` e `SettingsScreen` já usavam streaming); em testes, migrados `ReviewV5Test.kt:369`, `Stage7FeaturesTest.kt:355,356,358,367`, `P6PendingSummaryIndexTest.kt:337,339` e `P7StreamingBackupTest.kt:214,243,292` para `importFromStream` / `exportToStream` (com arquivo temporário nos testes de exportação/round-trip). Import `ByteArrayOutputStream` removido; busca global confirmou **zero referências** restantes no código.
    2. **Exportação em snapshot único consistente (`useReaderConnection` + `DEFERRED` + arquivo temporário):** Room **`2.7.0`** (`room-runtime-android:2.7.0`, `sqlite-android:2.5.0`) sem `SQLiteDriver` customizado usa `SupportSQLiteConnectionPool` / `SupportSQLitePooledConnection`, onde `transactor.withTransaction(Transactor.SQLiteTransactionType.DEFERRED)` invoca `db.beginTransactionReadOnly()` e `usePrepared()` prepara sobre a mesma conexão transacional (modo efetivo **`PRAGMA journal_mode = wal`**). O snapshot é estabelecido pela primeira consulta real (`subjects`) e mantém todas as 10 tabelas e páginas keyset (`EXPORT_BATCH_SIZE = 500`) na mesma transação e thread (hooks síncronos evitam perda da `ThreadLocal<SQLiteSession>`). O JSON é gravado em arquivo temporário em `context.cacheDir`, a conexão de leitura é liberada **antes** da cópia para o `OutputStream` SAF (blocos `16 KB` + `ensureActive()`), e `finally { tempFile.delete() }` impede órfãos em sucesso, erro de I/O ou cancelamento. *Nota:* `settings` do `SettingsDataStore` é lido uma única vez antes do snapshot Room (não há atomicidade conjunta entre Room e DataStore).
    3. **Evidências de concorrência, disponibilidade de escrita e WAL (DB em arquivo real, Robolectric `sdk=36`):**
       - `export_snapshot_excludes_concurrent_subject_and_topic_writes_on_file_db`: com snapshot estabelecido após ler `subjects`, uma escrita concorrente (`Subject("Concorrente")` + `Topic("Assunto Concorrente")`) confirmou em **`11,21 ms`** enquanto o leitor aguardava (`walBefore = 193.672 B → walDuring = 218.392 B`); após fechar a leitura, `PRAGMA wal_checkpoint(TRUNCATE)` retornou **`0,0,0`** e **`walAfterCkpt = 0 B`**. Restaurando em DB limpo, apenas `"Inicial"`/`"Tópico Inicial"` apareceram; no DB original, ambos os pares permaneceram.
       - `export_snapshot_excludes_concurrent_insert_between_keyset_pages`: em `550` sessões (2 páginas keyset), inserção de `id = 999` entre a página 1 e a página 2 não apareceu no backup restaurado (`550` sessões) e permaneceu no DB original (`551`).
       - `export_cleans_temp_file_on_output_failure_and_cancellation`: arquivo temporário existia não vazio antes da cópia e foi removido após `IOException` simulada no `OutputStream` e após `CancellationException` mid-snapshot (diretório temporário vazio).
    4. **Revalidação de desempenho e memória pós-correções (`50k`/`100k`, DB Room `v6` em arquivo, `System.gc()` ~`150 ms`):**

| Cenário | Heap | Arquivo JSON | `totalMs` (`snapMs` / `copyMs`) | `rawPeakMb` | **`liveGcMb`** | `retMb` | Escrita conc. (`WAL` antes → pós-exp → pós-ckpt) |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| Export `50k` | `-Xmx192m` | `22,62 MB` | `7.139,0` (`6.979,7` / `159,3`) | `67,1 MB` | **`0,6 MB`** | `0,1 MB` | `0,95 ms` (`0 → 12.392 → 0 B`) |
| Import `50k` | `-Xmx192m` | — | `8.240,0 ms` | `3,4 MB` | **`0,5 MB`** | `0,3 MB` | — |
| Export `100k` | `-Xmx192m` | `43,38 MB` | `12.107,9` (`11.653,9` / `454,0`) | `66,0 MB` | **`0,5 MB`** | `0,0 MB` | `0,82 ms` (`0 → 12.392 → 0 B`) |
| Import `100k` | `-Xmx192m` | — | `11.938,4 ms` | `8,7 MB` | **`0,5 MB`** | `-0,1 MB` | — |
| Export `50k` | `-Xmx256m` | `22,62 MB` | `5.911,0` (`5.858,7` / `52,3`) | `81,1 MB` | **`0,6 MB`** | `0,1 MB` | `1,36 ms` (`0 → 12.392 → 0 B`) |
| Import `50k` | `-Xmx256m` | — | `7.248,4 ms` | `5,0 MB` | **`0,7 MB`** | `0,3 MB` | — |
| Export `100k` | `-Xmx256m` | `43,38 MB` | `8.628,4` (`8.452,5` / `175,9`) | `87,0 MB` | **`0,5 MB`** | `0,0 MB` | `0,60 ms` (`0 → 12.392 → 0 B`) |
| Import `100k` | `-Xmx256m` | — | `8.648,6 ms` | `8,0 MB` | **`0,6 MB`** | `0,0 MB` | — |
| Export `50k` | `-Xmx512m` | `22,62 MB` | `5.069,6` (`4.933,9` / `135,6`) | `78,5 MB` | **`0,0 MB`** | `-0,5 MB` | `1,24 ms` (`0 → 12.392 → 0 B`) |
| Import `50k` | `-Xmx512m` | — | `6.837,6 ms` | `5,1 MB` | **`0,6 MB`** | `0,3 MB` | — |
| Export `100k` | `-Xmx512m` | `43,38 MB` | `7.102,1` (`6.830,7` / `271,5`) | `115,0 MB` | **`0,5 MB`** | `0,0 MB` | `0,66 ms` (`0 → 12.392 → 0 B`) |
| Import `100k` | `-Xmx512m` | — | `8.962,1 ms` | `5,4 MB` | **`0,5 MB`** | `0,0 MB` | — |

    - *Observação de tempo:* `SupportAndroidSQLiteStatement` (wrapper do Room `2.7.0` sobre `Cursor`) somado à sonda `System.gc()` elevou o tempo de CPU no container (`5,1–7,1 s` em `50k` / `7,1–12,1 s` em `100k` na exportação; a cópia do arquivo temporário respondeu por apenas `52–454 ms`), enquanto **pico bruto em `-Xmx256m`/`-Xmx512m` caiu** (`174,1 → 115,0 MB` em `100k` export) e **`liveGcMb` permaneceu `0,0–0,7 MB`**.
    - **Suíte final pós-correções:** **`90/91` aprovados** (única falha pré-existente: `Stage7FeaturesTest.CT042b` na linha `497`, ausência de `3.json`) + `compile_applet` aprovado; arquivos temporários de benchmark removidos.
  - **Limitações remanescentes:** (1) importação em 2 passes exige `Uri` SAF reabrível; (2) exportação exige espaço temporário em `context.cacheDir` proporcional ao JSON compacto (`~22,6–43,4 MB` em `50k–100k`); (3) `Room` e `SettingsDataStore` não compartilham atomicidade conjunta; (4) `LocalBackupManager.kt` está com `647L` (acima do limite interno de `500L`); (5) validação em aparelho Android físico (ART/GC, `CursorWindow`, `beginTransactionReadOnly()`, I/O em flash, WAL sob carga real e SAF real) segue pendente.
  - **Critério de aceitação verificável:** **Atendido** — APIs materializantes removidas com zero referências em código; exportação em snapshot único `DEFERRED` + temp file comprovada concorrentemente entre tabelas e entre páginas keyset; escrita concorrente livre (`0,60–11,21 ms`) e checkpoint WAL completo; `50k`/`100k` sem OOM em `-Xmx192m`/`-Xmx256m`/`-Xmx512m` com `liveGcMb <= 0,7 MB`; compatibilidade `v1–v5`, ambos os índices parciais e rollback integral preservados; backup mantido em `v5` (Room inalterado em `v6`).

#### 15.3.5 Registro da Baseline (`P0`), Metas Pós-Baseline, Pendências Físicas e Decisões

##### A. Ambiente inspecionado e metodologia de simulação (`P0`)
- **Hardware e sistema do ambiente de medição:** container `Linux-4.19.0-gvisor-x86_64-with-glibc2.36`, **`4` vCPUs** `x86_64`, **`12 GiB` RAM** (`8,2 GiB` disponíveis, swap `0 B`, Gradle JVM `-Xmx4g`), **`377 GiB` em disco** disponíveis.
- **Toolchain disponível:** OpenJDK Temurin **`21.0.13.1+2-LTS`**, Gradle **`9.3.1`**, Android SDK `/opt/android/sdk`, SQLite CLI **`3.53.4`** (`platform-tools/sqlite3`) + Python `sqlite3` **`3.40.1`**, Robolectric **`4.16.1`** (`sdk=36`).
- **Dispositivos e emuladores:** `adb devices` = **0 dispositivos**; **nenhum emulador** disponível.
- **Geração sintética determinística (schema exato `5.json` + `idx_review_tasks_unique_pending`, modo `WAL`, bancos em disco):**
  - Volumes progressivos: **`1.000`** (`500` revisões), **`10.000`** (`5.000` revisões), **`50.000`** (`25.000` revisões) e **`100.000` sessões** (`50.000` revisões; até `40.060` inseridas em `review_tasks` pela unicidade `PENDING` por assunto).
  - Distribuição realista e assimétrica: 12 disciplinas (`55%` concentrados na Disciplina 1, `44%` nas Disciplinas 2–11, `1%` rara na Disciplina 12); `120`–`300` assuntos; `20%` nos últimos `30` dias e `80%` distribuídos em ~`3` anos; mix `7%` pausas + `3%` `MANUAL` legadas + `10%` `INTERRUPTED` + `80%` `COMPLETED`; `40%` com anotações; revisões distribuídas entre `PENDING` (`20%` antes da restrição por assunto), `COMPLETED` (`75%`) e `SKIPPED` (`5%`).
  - Repetições: no Robolectric/Room, 1 warmup + `10` iterações (`1k`–`10k`) ou `5` (`50k`–`100k`) com delta de heap pós-`System.gc()`; no SQLite bruto, `1` leitura em conexão limpa (`cold`) + `25` (`1k`–`10k`) ou `10`–`15` (`50k`–`100k`) iterações em cache aquecido (`med`, `p95`, `p99`), além de `.stats on` e `EXPLAIN QUERY PLAN` no SQLite `3.53.4`.

##### B. Medições reais no container: Room (`StudyRepositoryImpl`) + `LocalBackupManager` + Microbenchmarks (`Robolectric`)

| Volume sintético | `observeSessions(null)` (`med` / `p95` / `heap`) | `computeMetrics(30d)` (`med` / `p95`) | `computeMetrics(ALL)` (`med` / `p95`) | `observeReviewTasks` (`med` / `p95`) | `Backup export` (`tempo` / `JSON` / `heap`) | `Backup import` (`tempo` / `heap` / `status JVM`) |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| **1.000 sessões** | `15,3 ms` / `18,4 ms` / `+1,2 MB` | `8,3 ms` / `11,1 ms` | `19,3 ms` / `21,5 ms` | `4,8 ms` / `5,8 ms` | `69,9 ms` / `0,72 MB` / `+7,1 MB` | `420,4 ms` / `+18,6 MB` / `OK` |
| **10.000 sessões** | `98,6 ms` / `110,5 ms` / `+6,3 MB` | `30,1 ms` / `32,5 ms` | `115,0 ms` / `131,7 ms` | `32,7 ms` / `33,7 ms` | `219,3 ms` / `6,89 MB` / `+51,0 MB` | `656,1 ms` / `+69,0 MB` / `OK` |
| **50.000 sessões** | **`1.239,6 ms`** / `1.263,3 ms` / **`+31,4 MB`** | `213,3 ms` / `229,9 ms` | **`1.156,8 ms`** / `1.177,7 ms` | **`315,4 ms`** / `316,8 ms` | `1.062,2 ms` / `34,52 MB` / **`+217,1 MB`** | `2.885,6 ms` / **`+204,9 MB`** / `OK*` |
| **100.000 sessões** | **`4.103,5 ms`** / `4.126,2 ms` / **`+62,0 MB`** | **`597,4 ms`** / `612,5 ms` | **`4.152,7 ms`** / `4.225,1 ms` | **`1.121,6 ms`** / `1.124,5 ms` | `2.340,6 ms` / `68,98 MB` / **`+313,9 MB`** | `6.240,1 ms` / **`+293,2 MB`** / `OK*` |

*\*Nota sobre OOM em `-Xmx4g` vs. heap restrito (`-Xmx192m` / `-Xmx256m`):* a suíte Robolectric principal roda em `-Xmx4g`, ocultando o `OutOfMemoryError` no container; porém, ao isolar o DOM `org.json.JSONObject`/`JSONArray` do Android em JVMs com teto realista de processo Android, a exportação (`toString(2)`) **reproduziu `OutOfMemoryError: Java heap space` real** em **`50.000` sessões sob `-Xmx192m`** (`10k`: OK com `7,19 MB` saída; `50k` e `100k`: OOM) e em **`100.000` sessões sob `-Xmx256m`** (`10k`/`50k` isolados: OK; `100k`: OOM). Somando `review_tasks` + estado residente da UI/Room (`+204,9` a `+293,2 MB` na importação e `+217,1` a `+313,9 MB` na exportação), `P7` fica comprovada como obrigatória a partir de `50k` sessões.

- **Microbenchmarks JVM / UI / Compose complementares (`Robolectric`):**
  - `DateUtils.todayEpochDay` (`Calendar`) + `StudyStreakCalculator` sobre `90.000` timestamps (`100k`): **`292,56 ms`** de CPU apenas no loop `Calendar`.
  - `PomodoroSnapshotHelper.currentBootCount` × `1.000` chamadas: **`39,40 ms`** (`~0,039 ms/chamada`).
  - `AndroidBlockerCoordinator.queryLaunchableApps()`: **`24,46 ms`** com `count = 0` apps padrão e **`1,99 ms`** sobre `150` pacotes simulados via `ShadowPackageManager` (mede o processamento Kotlin em memória; IPC Binder real contra `PackageManager` segue pendente em aparelho físico).
  - **Custo Kotlin de filtragem/agrupamento na UI (`MetricsScreen` / `ReviewsScreen`):**
    - `MetricsScreen` (`30d` + disciplina `1` em memória): `1k = 0,21 ms` · `10k = 1,33 ms` · `50k = 7,08 ms` · `100k =` **`14,08 ms`** por emissão/troca de filtro (~1 frame de 16,6 ms bloqueado apenas no filtro).
    - `ReviewsScreen` (`groupBy` + contadores): `1k (500 tarefas) = 0,38 ms` · `10k (5k) = 2,22 ms` · `50k (40.060) =` **`21,45 ms`** (frio) / `2,18 ms` (após JIT).
  - **Composição real Jetpack Compose de `TopicReviewDetailSheet` (`Column + verticalScroll`, não virtualizada):**
    - `50` itens históricos (primeira composição): `2.131,9 ms` · `200` itens (aquecido): `943,8 ms` · `500` itens: **`1.699,6 ms`** · `1.000` itens: **`2.008,4 ms`** — confirma travamento da thread principal acima de poucas centenas de revisões e valida a troca para `LazyColumn` em `P5`.

##### C. Medições SQLite bruto (`v5` atual vs. estratégias candidatas `P1` / `P4` / `P5` / `P6`)

| Consulta / Estratégia | `1.000` (`med`) | `10.000` (`med`) | `50.000` (`cold` / `med` / `p95`) | `100.000` (`cold` / `med` / `p95`) | `EQP` / `.stats` em `100k` |
| :--- | :---: | :---: | :---: | :---: | :--- |
| **`v5_observeSessions_ALL`** (atual) | `4,35 ms` | `49,66 ms` | `354,3 / 353,8 / 371,2 ms` | `725,5 / 738,0 / 755,1 ms` | `SCAN ss USING INDEX started_at` (`fullscan=99.999`) |
| **`v5_observeSessions_30d_ISNULL`** (atual) | — | — | `86,4 / 88,1 / 94,6 ms` | `183,9 / 192,7 / 195,9 ms` | `SCAN ss USING COVERING INDEX` (`fullscan=99.999`) |
| **`cand_observeSessions_30d_clean`** (sem `IS NULL OR`) | — | — | `83,9 / 87,0 / 97,8 ms` | `191,9 / 187,4 / 192,0 ms` | `SEARCH ss USING COVERING INDEX` (`fullscan=0`) |
| **`v5_metrics_ALL`** (atual sem agregação) | `3,79 ms` | `41,50 ms` | `278,8 / 270,0 / 277,7 ms` | `547,8 / 557,7 / 572,8 ms` | Traz `90.000` linhas + 3 joins + `notes` |
| **`cand_metrics_SQL_ALL`** (`P1` `SUM/GROUP BY`) | `0,53 ms` | `4,69 ms` | `63,4 / 57,7 / 66,9 ms` | `118,9 / 119,6 / 122,1 ms` | Retorna **`12` linhas** (**`-78,5%`** no SQL + zero N+1) |
| **`v5_metrics_30d`** vs. **`cand_metrics_SQL_30d`** | `0,86` → `0,19 ms` | `9,52` → `1,86 ms` | `61,79` → `30,63 ms` | `130,77` → `63,30 ms` | Retorna **`3` linhas** (zero `OR` + zero N+1) |
| **`v5_streak_timestamps`** vs. **`cand_streak_recent`** (`LIMIT 2000`, *apenas sonda `P0`*) | `0,48 ms` | `5,04 ms` | `31,16` → `5,51 ms` | `63,80` → **`7,00 ms`** | *Sonda sintética apenas; na `P1` é proibido `LIMIT` fixo (`RN016`)* |
| **`v5_pendingPostSummary`** vs. **índice parcial `P6`** | `0,12 ms` | `1,04` → **`0,017 ms`** | `8,36 ms` (v5) | `16,40` → **`0,018 ms`** | Elimina `fullscan=99.999` + `sort=1` (**`~910x`**) |
| **`v5_review_observeTasks`** (`P5` atual) | `1,51 ms` | `16,03 ms` | `88,2 / 95,6 / 101,1 ms` | `232,6 / 239,0 / 262,2 ms` | `SCAN rt` + `TEMP B-TREE` |
| **`cand_review_pendingOnly`** / **`topic_summary`** / **`topic1_detail`** | `0,09 ms` (pend.) | `0,09 ms` (pend.) | `0,24` / `14,49` / `0,02 ms` | **`0,23`** / **`33,61`** / **`0,02 ms`** | `SEARCH status` / `GROUP BY topic_id` / `SEARCH topic_id` |
| **Keyset `ALL` com tupla ou `<=`** (`p1` / `mid50` / `tail95`) | `0,10 / 0,10 / 0,10 ms` | `0,10 / 0,10 / 0,10 ms` | `0,14 / — / — ms` | **`0,14 / 0,15 / 0,14 ms`** | **`SEARCH ... (started_at_millis<?)`** (`fullscan=0`, `sort=0`) |
| **Keyset `ALL` com `OR` ingênuo** (`mid50` / `tail95`) | `0,14 / 0,18 ms` | `0,54 / 0,93 ms` | — | **`5,45 / 9,92 ms`** | **`SCAN ss USING INDEX`** (degradação `O(N)`!) |
| **Keyset por disciplina (tupla/`<=` em `100k`)** (`subj1` 55% / `subj12` 1%) | — | — | `14,7 / 2,2 ms` *(sem/com `ANALYZE`)* | Sem `ANALYZE`: `27,55 / 3,96 ms` · Com `ANALYZE`: **`0,14 / 1,17 ms`** | Sem `ANALYZE`: `TEMP B-TREE`; com `ANALYZE`: `SEARCH started_at` |

- **Custo de armazenamento e escrita em lote (`P6` vs. `v5`):**
  - **Base `v5`:** `1k = 0,33 MB` (`18,1 ms` seed) · `10k = 1,98 MB` (`193,1 ms`) · `50k = 10,50 MB` (`1.080,4 ms`) · `100k = 21,26 MB` (`2.376,4 ms` seed).
  - **Somente índice parcial `WHERE pending_post_summary = 1`:** `10k = 2,14 MB` (`182,1 ms`) · `100k = 21,27 MB` (**`+0,05%` tamanho**), `2.386,6 ms` (**`+0,4%` escrita**).
  - **Todos os 3 índices `P6` (parcial + 2 compostos):** `10k = 2,67 MB` (`223,8 ms`) · `100k = 26,65 MB` (**`+25,4%` tamanho**), `3.371,1 ms` (**`+41,9%` penalidade de escrita!**).

##### D. Distinção explícita de evidências, histórico dos testes unitários e pendências físicas

A interpretação dos resultados abaixo separa estritamente **quatro categorias de evidência** (números de container/Robolectric não representam hardware Android real):

1. **Medições reais no container:** tempos e estatísticas VM/fullscan/planos no SQLite `3.53.4`/`3.40.1` em disco, reprodução real de `OutOfMemoryError` no DOM `org.json` sob `-Xmx192m`/`-Xmx256m` e microbenchmarks JVM (`DateUtils.todayEpochDay` / filtros Kotlin).
2. **Simulações com dados sintéticos:** massas determinísticas de `1k`–`100k` sessões, `500`–`50k` revisões (`40.060` inseridas em `review_tasks` pela restrição de unicidade `PENDING` por `(topic_id, due_date_epoch_day)`) e `150` pacotes simulados em `ShadowPackageManager`.
3. **Testes com Robolectric (`4.16.1`, `sdk=36`):** medições Room (`StudyRepositoryImpl`), `LocalBackupManager` em `-Xmx4g`, `currentBootCount`, `queryLaunchableApps()` em `ShadowPackageManager`, composição `Column` de `TopicReviewDetailSheet` e suíte `./gradlew :app:testDebugUnitTest`.
   - **Reconciliação cronológica da suíte unitária:**
     - *Rodada inicial da `P0`:* executou apenas os benchmarks temporários SQLite e Robolectric (removidos ao final); `./gradlew :app:testDebugUnitTest` **não** foi executado nesse turno inicial.
     - *Verificação posterior (rodada complementar da `P0`):* após sondagens adicionais (`-Xmx192m`/`-Xmx256m` OOM, Compose `TopicReviewDetailSheet`, filtros Kotlin e `ShadowPackageManager` com `150` apps) e limpeza dos arquivos temporários, `compile_applet` concluiu com sucesso e `./gradlew :app:testDebugUnitTest --console=plain` foi executado retornando **`58/59` testes aprovados**, com a única falha pré-existente `Stage7FeaturesTest.CT042b` (`java.util.NoSuchElementException` em `Stage7FeaturesTest.kt:490`, pela ausência do schema histórico `app/schemas/com.example.data.AppDatabase/3.json`).
4. **Testes dependentes de dispositivo Android físico (pendentes específicas — não estimadas nem inventadas):**

| Medição dependente de dispositivo físico | Motivo da impossibilidade em JVM/container | Status |
| :--- | :--- | :--- |
| Contagem de recomposições reais em runtime (`EditalFocoAppUI` / `FocusTimerSection`) | Ausência de emulador/ADB conectado (`adb devices` = 0) e Layout Inspector | **Pendente (dispositivo físico)** |
| *Frame drops* e fluidez de rolagem (JankStats / Macrobenchmark) | Ausência de pipeline real de GPU/Choreographer e SurfaceFlinger | **Pendente (dispositivo físico)** |
| IPC Binder real de `queryLaunchableApps()` em cold start | `ShadowPackageManager` usa mapa em memória (`1,99 ms` p/ 150 apps), sem Binder real | **Pendente (dispositivo físico)** |
| Consumo real de bateria, IPC `BOOT_COUNT` e CPU em segundo plano | Requer execução contínua em hardware real e `Settings.Global` via Binder | **Pendente (dispositivo físico)** |
| OOM combinado (app + Compose + Room + backup) em ART Android real | Probe isolou DOM JSON em `-Xmx192m`/`-Xmx256m`, sem o heap residente do app completo | **Pendente (dispositivo físico)** |

##### E. Consolidação de critérios pós-baseline (`P1`–`P7`) e decisões finais

| Etapa | Baseline medida (`50k` / `100k`) | Critério de aceitação / meta | Decisão final e status |
| :--- | :--- | :--- | :--- |
| **P1** (Métricas, `IS NULL OR`, cascata, streak) | `computeMetrics(ALL)` Room: `1.156,8` / `4.152,7 ms`; `Calendar 90k`: `292,6 ms` | `computeMetrics(ALL)` Room `<= 250 ms` em `100k`; `computeMetrics(30d)` `<= 80 ms`; streak `<= 20 ms` (100% equivalente `RN016`, **sem `LIMIT` fixo**); zero `fullscan` por `IS NULL OR`. | **`Go` — Concluída (`[x]`)** |
| **P2** (Tick fora da raiz; `BOOT_COUNT` descartado) | `currentBootCount` × `1k`: `39,40 ms` (`0,039 ms/chamada`); recomposição não mensurável no container | **Estrutural/funcional:** `EditalFocoAppUI` não observa o tick de alta frequência; comportamento de timer, pausa, alarme, recuperação e bloqueador preservados; `BOOT_COUNT` mantido. *(Sem metas numéricas inventadas de jank/bateria/recomposições.)* | **`Go` — Concluída (`[x]`; `BOOT_COUNT` descartado)** |
| **P3** (Carga de apps sob demanda) | `1,99 ms` com `150` apps no `ShadowPackageManager` (`24,46 ms` c/ `0` apps) | **Estrutural/funcional:** `MainViewModel.init` não consulta `PackageManager`; carga sob demanda com cache sem chamadas redundantes e estados carregando/vazio/carregado tratados. *(Sem ganhos numéricos não medidos de startup/IPC.)* | **`Go` — Concluída (`[x]`)** |
| **P4** (Paginação keyset em sessões) | `observeSessions(null)` Room: `1.239,6` / `4.103,5 ms` (`+31,4` / `+62,0 MB` heap); filtro UI: `14,08 ms` | Primeira página (`30` itens) e rolagem em Room `<= 30 ms` (`<= 1 ms` SQLite sem filtro) e heap retido por página `<= 2 MB` em `100k`; zero `SCAN` com `OR`/`IS NULL`; compatível com `P1`. | **`Go` — Concluída (`[x]`)** |
| **P5** (Revisões + `LazyColumn`) | `observeReviewTasks()` Room: `315,4` / `1.121,6 ms`; `TopicReviewDetailSheet` Compose (`1k` itens): `2.008,4 ms` | Todos os 5 itens entregues (`StartSessionSheet` `<= 10 ms` realista; `SimpleReviewSheet` por `topicId`; `ReviewsScreen` `<= 60 ms`; `TopicReviewDetailSheet` por `topicId` + `LazyColumn` `<= 250 ms` p/ `1k`; desacoplamento global). | **`Go` — Concluída (`[x]`)** *(keyset interno descartado)* |
| **P6** (Índice parcial e migração Room `v5 → v6`) | `pending_post_summary`: `16,40 ms` (`fullscan=99.999`); 3 índices somados: `+41,9%` escrita / `+25,4%` disco | Aplicar **apenas** `idx_study_sessions_pending_summary` (`<= 0,1 ms` leitura, penalidade escrita `< 2%`, `DB size` dentro de `+1%` da `v5`); `6.json` validado e `idx_review_tasks_unique_pending` preservado; **sem alterar versão do backup JSON (`v5`)**. | **`Go` restrito — Concluída (`[x]`)** *(SQLite `0,016 ms`, Room `1,82 ms`, escrita `+1,61%`, disco `+0,023%` em `100k`; compostos descartados)* |
| **P7** (Backup JSON em streaming) | Export `50k`/`100k`: `+217,1` / `+313,9 MB` heap (`P0`); **OOM real** em `50k` (`-Xmx192m`/`-Xmx256m`) | Exportação e importação até `100k` com heap vivo `<= 24 MB`, zero OOM em `-Xmx192m`, atomicidade/rollback em JSON corrompido e compatibilidade `v1–v5` (**mantendo backup `v5`**, independente de Room `v6`). | **`Go` — Concluída (`[x]`)** *(0 OOM em `192m`/`256m`/`512m`; `liveGc` `0,1–0,7 MB`, `retido` `0,0–0,3 MB`, JSON `-32,9%`/`-32,8%`; Eden bruto sem GC `66–174 MB` documentado)* |

### 15.4 Plano de Manutenibilidade Orientado por Testes e Evidências

> **Escopo e governança:** **`M0`**, **bugfixes de `PomodoroController`**, **`M1`**, **`M2`**, **`M3`** e **`M4`** concluídas (parada obrigatória atingida após `M4`). **`M5`, `M6`, `P8`, `CT042b`/`3.json` e validação em dispositivo físico não foram iniciadas.** A Seção `15.3` (`P0`–`P7`) permanece preservada integralmente.

#### 15.4.1 Estado Inicial e Baseline Verificados *(Retrato Histórico da `M0`)*

- **Commit HEAD / Git:** o workspace importado originalmente **não possuía diretório `.git`**. No histórico de uma sessão anterior foi criado o commit base `eff30f1` (`chore: baseline import from symon0750/EditalFoco`), que **não pertence ao histórico do repositório `.git` atualmente recriado** neste container. O repositório local atual contém apenas 3 commits: `41facdf` (`chore: snapshot after PomodoroController fixes and M1 (104/105 tests)`), `cb1d54e` (`test(timer): raise awaitCondition timeout in PomodoroControllerTest`) e **`HEAD 89fdd1c`** (`refactor(data): split cycle schedule review and session DAOs`), com as alterações de `M3`, `M4` e reconciliação documental pendentes no working tree *(não commitadas)*. *(Artefatos `.build-outputs/`, `debug.keystore.base64` e `.aistudio/` permanecem excluídos do controle de versão.)*
- **SHA-256 baseline de `app/schemas/com.example.data.AppDatabase/6.json`:** `a9b03351ad23ee8dc7a21b10251b77bf1451e06c5a6a911b33d81cd104a3b520` (`29.160 B`).
- **Retrato histórico da baseline `M0` (`wc -l`, *não representa o inventário atual da Seção `10`*):**
  - Na baseline `M0`: **`44` diretórios** e **`113` arquivos** (corrigido `112 → 113` à época pela presença de `PomodoroControllerTest.kt` no código importado).
  - `app/src/main/java` (retrato `M0`): **54 arquivos Kotlin, `15.273` linhas** (`wc -l`).
  - `app/src/test/java` (retrato `M0`): **16 arquivos Kotlin, `5.498` linhas, `101` `@Test`** (inclui `PomodoroControllerTest.kt`: `644L`, `10` `@Test`).
- **Nota sobre IDs `CT0xx` legados:** rótulos como `CT001`, `CT008`, `CT009`, `CT011`, `CT013`, `CT016`, `CT017`, `CT020`–`CT031` e `CT035` representam casos históricos conceituais cobertos parcialmente por métodos descritivos em `EditalFocoRobolectricTest`, `DomainLogicTest` e `Stage7FeaturesTest` (sem corresponder necessariamente a nomes literais de `@Test`).
- **Baseline de compilação e testes executada (`M0`):**
  - `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --console=plain` → `:app:compileDebugKotlin` `UP-TO-DATE` (verde), mas `:app:compileDebugUnitTestKotlin` **FALHOU** em `app/src/test/java/com/example/PomodoroControllerTest.kt:548:144` (`Unresolved reference 'targetWallEnd'`).
  - Por esse motivo, **nenhum teste unitário foi executado na baseline `M0`**; o resultado **`90/91`** permanece apenas como **baseline histórica pré-`PomodoroControllerTest.kt`** (falha conhecida: `Stage7FeaturesTest.CT042b` pela ausência de `app/schemas/com.example.data.AppDatabase/3.json`; o stack trace JVM/Kotlinc reporta a linha sintética `:497`, enquanto no fonte de `494L` o helper `schemaFile(3)` está em `Stage7FeaturesTest.kt:84-87`, linha `87`).
  - Inspeção de `ReviewV5Test.kt:304-326` confirmou parâmetro já nomeado `sqlite` (não `db`). Avisos de `createComposeRule` confirmados em **8 arquivos**.
- **Resíduos sem chamadores encontrados na auditoria (apenas registrados, não removidos):**
  - `PomodoroController.toggleBlockerDuringSession()` (posição original `M0`: `L500-517`; **posição atual pós-`M1`: `PomodoroController.kt:507-524`**, `18L`): **zero chamadores** em `app/src/main` e `app/src/test` (resquício do atalho de bloqueador removido da UI de `Foco`).
  - `DomainNormalizer.formatIntervalsCsv` (`DomainLogic.kt:72`, `1L`): **zero chamadores** em `app/src/main` e `app/src/test` *(distinto de `ReviewSequenceCalculator.formatIntervalsCsv` em `L230`, usado em produção)*; `DomainNormalizer.parseIntervalsCsv` (`DomainLogic.kt:54-70`, `17L`) é referenciado apenas em `DomainLogicTest.kt:43-44`.

#### 15.4.2 Diagnóstico e Decisão Individual por Arquivo (Critério: Coesão, Acoplamento e Risco — não Contagem de Linhas)

| Arquivo (`wc -l`) | Decisão | Diagnóstico baseado em evidência real do código | Justificativa da decisão |
| :--- | :---: | :--- | :--- |
| **`PlanAndSessionDaos.kt`** (`626L` *— removido em `M2`*) | **Concluído em `M2`** *(dividido em 4 DAOs)* | *Diagnóstico anterior à `M2`:* agrupava **4 DAOs Room de domínios distintos**, hoje separados em `CycleDao` (`82L`), `ScheduleDao` (`80L`), `ReviewDao` (`119L`) e `SessionDao` (`365L`). `SessionDao` concentra 10 `SELECT`s explícitos (20 colunas + 3 `LEFT JOIN`s), agregações SQL (`P1`), keyset de streak (`P1`), 8 queries keyset (`P4`), `observePendingPostSummary` (`P6`) e mutações. Únicos chamadores em produção: `AppDatabase.kt:38-41` e os repositórios no mesmo pacote `com.example.data`. | Fronteira natural e limpa entre DAOs no mesmo pacote. Divisão aplicada sem alterar SQL, contratos ou schema (`6.json`). **Não** trocar as 8 queries keyset por `@RawQuery` (perderia validação SQL em compilação e garantias de `EXPLAIN QUERY PLAN`). |
| **`StartSessionSheet.kt`** (`597L` → **`483L` em `M3`**) | **Concluído em `M3`** *(lógica pura extraída; UI mantida coesa)* | *Diagnóstico anterior à `M3`:* misturava **regras puras de resolução/transição de `SessionContext`** com **4 fluxos de UI** (`Ciclo`, `Agenda`, `Revisão`, `isLockedReview`) e seções comuns. Lógica pura extraída para `StartSessionContextHelper.kt` (`254L`, Kotlin puro sem Compose), mantendo a UI coesa, o fallback silencioso para `FREE` (`CYCLE`/`WEEKLY_SCHEDULE` sem item/bloco) e `DateUtils.todayEpochDay()` sem `remember` (virada do dia). | Extrair apenas a lógica de `SessionContext` permitiu testes JUnit puros rápidos sem fragmentar a UI nem gerar churn de `testTag`s. Caracterização `6/6` aprovada antes e depois da extração. |
| **`MainViewModel.kt`** (`537L`) | **Adiar** *(manter único por ora)* | Embora reúna vários domínios, a maior parte dos métodos (`L194–210`, `247–354`, `472–518`, `521–528`) são **delegações finas de 1–3 linhas** via `runSafe(...)`. Apenas paginação/invalidação de histórico (`L145–180`, `357–470`) e carga lazy de apps (`L157–164`, `481–503`) têm estado concorrente real. É acoplado diretamente a 10+ telas/abas e 3 arquivos de teste. | Fragmentar em múltiplos `ViewModel`s agora geraria alto churn de assinatura/injeção sem ganho real de coesão. Primeiro fechar lacunas de teste (`postSummary`, `reviewMigrationState`, `runSafe`). Reavaliar extração *interna* apenas se o fluxo de histórico/métricas voltar a crescer. |
| **`LocalBackupManager.kt`** (`647L`) | **Mantido intacto (`M4` concluída)** *(codec mantido interno; sem extração futura pendente)* | Alta coesão em um único caso de uso crítico (`RF021`). O núcleo de exportação (`exportToStream` → `exportSnapshotToFile` → `exportTable` → `copyFileToStream`, `L105–165`, `427–478`) e importação (`importFromStream` → `readMetadataPass` → `importTablesPass` → `importTableRows`, `L167–425`) carrega invariantes estritas de afinidade `ThreadLocal<SQLiteSession>`, liberação da conexão antes da cópia SAF, `INSERT OR ABORT`, `PRAGMA foreign_key_check` e limpeza de `tempFile`. O bloco de `SettingsPayload` (`L80–96`, `491–640`) compartilha `readIntOrDefault`/`readLongOrDefault` com `readMetadataPass`. | Refatorar o núcleo de streaming/transação traria risco desproporcional. Em `M4`, foram adicionados testes de borda (`4/4`) e decidiu-se **manter o codec internamente**, **sem nenhuma extração futura pendente** (sem outros chamadores; extrair adicionaria acoplamento sem benefício concreto). |
| **`PomodoroController.kt`** (`525L`) | **Manter** *(não refatorar estrutura)* | Excede `500L` por apenas `25L`, já tendo extraído 4 colaboradores no pacote `com.example.timer` (`PomodoroSessionRecorder`, `PomodoroSnapshotHelper`, `FocusNotificationDispatcher`, `TimerFeedbackPlayer`). Representa **uma única máquina de estados concorrente** protegida por `persistenceMutex`, sincronizando `currentSnapshot`, `_state` e `_tick`. Contém `toggleBlockerDuringSession()` (`L507-524`, `18L`) sem chamadores. | Dividir transições que compartilham `persistenceMutex` e invariantes de alarme/bloqueador aumentaria risco de *race condition* sem melhorar clareza. O ganho real aqui foi a **cobertura de testes** (`M1` + regressões) e eventual remoção isolada do método órfão `18L` (`M6`). |

#### 15.4.3 Mapa de Cobertura de Testes Atual e Lacunas Reais

| Fluxo crítico | Cobertura existente (verificada) | Lacunas reais identificadas |
| :--- | :--- | :--- |
| **Transições e recuperação do temporizador (`PomodoroController`)** | `PomodoroControllerTest` (`10/10`: `M1.1`–`M1.5`), `PomodoroNaturalCompletionRegressionTest` (`4/4`: regressão de `cancelTickLoop = false`, sync de `completedFocusInRound`, continuidade de ticks e fim natural da pausa), `EditalFocoCoverageTest` (`CT037`/`CT044`), `P2TimerTickIsolationTest` (`3/3`), `DomainLogicTest` (`TimerRecoveryCalculator`). | **Nenhuma lacuna unitária pendente em `M1`.** Validação de alarmes exatos/bateria/bloqueador real em aparelho físico segue na Seção `15.2`. |
| **Criação e seleção de `SessionContext` (`StartSessionSheet`)** | `StartSessionSheetCharacterizationTest` (`6/6`: 4 origens, fallback `FREE`, limpeza de chips/atividade, múltiplas revisões, `isLockedReview` sem catálogo e seleção incompleta), `StartSessionContextHelperTest` (`2/2`, JUnit puro), `EditalFocoCoverageTest` (`CT010`/`CT032`/`CT034`) e `V51AdjustmentsTest` (`CT058`/`CT058b`). | **Nenhuma lacuna unitária pendente em `M3`.** Eventual endurecimento do fallback silencioso `FREE` (proposta UX separada) e conferência visual em tela estreita permanecem abertos. |
| **Progressão de ciclo e revisão (`CycleDao`, `ScheduleDao`, `ReviewDao`)** | `M2DaoCharacterizationTest` (`4/4`: CRUD/ordenação/ativação/cascade de `ScheduleDao` e `CycleDao`, mais lacunas diretas de `ReviewDao`); `DomainLogicTest`; `EditalFocoRobolectricTest`; `ReviewV5Test`; `V51AdjustmentsTest`; `P5ReviewOptimizationTest`. | **Nenhuma lacuna unitária pendente em `M2`.** |
| **Paginação e filtros do histórico (`SessionDao`, `MainViewModel`)** | `P1MetricsAndStreakTest` (agregação SQL, streak multi-lote em múltiplos TZ/DST/ano bissexto, invalidação reativa, `EQP`); `P4SessionKeysetPaginationTest` (timestamps empatados, 4 combinações de filtro, paginação/mutações/troca rápida no `MainViewModel`, `EQP` das 8 queries); `P6PendingSummaryIndexTest` (índice parcial `pending_post_summary`). | Corrida explícita entre `loadNextSessionsPage()` em andamento e uma invalidação externa concorrente (`observeMetricsInvalidation()`) ou troca de `MetricsPeriod`; comportamento de `MetricsScreen` quando `hasMore = false` ou lista vazia com filtro de disciplina ativo. |
| **Backup: concorrência, transação, snapshot, rollback e `v1–v5` (`LocalBackupManager`)** | `P7StreamingBackupTest` (`7/7`), `M4BackupEdgeCasesTest` (`4/4`: coerção/tipos inválidos/`null` vs. `{}` em `SettingsPayload`, rejeição de `schemaVersion` 0/6 e `"tables"`/colunas malformadas, dupla abertura/fechamento/falha na 2ª passagem de `openInput()` e cancelamento cooperativo em `copyFileToStream()`), `P6PendingSummaryIndexTest`, `ReviewV5Test`, `Stage7FeaturesTest.CT043`. | **Nenhuma lacuna unitária pendente em `M4`.** Validação real de provedores SAF não reabríveis, espaço em `cacheDir` e ART/WAL em dispositivo físico segue na Seção `13`. |
| **Atualização e emissão dos estados observáveis (`MainViewModel`, `PomodoroController`)** | `P2TimerTickIsolationTest` (`_state` silencioso durante ticks de `_tick`); `P3InstalledAppsLazyLoadTest` (0 chamadas em `init`, cache e refresh); `P1MetricsAndStreakTest` (`observeMetricsInvalidation`); `P4SessionKeysetPaginationTest` (`sessionHistory`); `P6PendingSummaryIndexTest` (`observePendingPostSummary`). | (1) Ciclo de vida no `MainViewModel` de `pendingPostSummarySession` + `_dismissedTempPostSummaryIds` (`suppressPostSummaryTemporarily`, `concludePostSummary`, `dismissPostSummaryPermanently`, `clearPendingReviewRequest`); (2) transições de `reviewMigrationState` (`PENDING`/`COMPLETED`/`FAILED`) e `retryReviewIntervalsMigration()`; (3) emissões em `messages` / `DomainValidationException` em `runSafe` (incl. `deleteSubject(..., onInUse)` e `saveSelectedReviews` retornando `0`). |

#### 15.4.4 Sequência Priorizada de Etapas (`M1`–`M4` Concluídas · `M5`–`M6` Pendentes)

> **Ordem recomendada (baixo risco e alto retorno de proteção primeiro):** `M1` → `M2` → `M3` → `M4` → `M5` → `M6` *(etapas tecnicamente independentes entre si; `M1`–`M4` já estão concluídas e `M5`–`M6` permanecem pendentes)*.

- [x] **M1 · Testes de Caracterização do Temporizador (`PomodoroController`) + Correções Autorizadas** *(Prioridade 1 — **CONCLUÍDA**)*
  - **Bugfixes autorizados aplicados em `PomodoroController.kt`:** (1) parâmetro `cancelTickLoop: Boolean = true` em `completeCurrentSessionLocked()` com `false` apenas na autochamada em `startTickLoop()` (sem limpeza extra de `tickJob`, sem `NonCancellable` e sem corrotinas extras); (2) `completedFocusInRound = completedFocusInRound` no `_state.update` de `startNewSegmentLocked()` para manter estado e snapshot sincronizados em `autoStartBreak = true`.
  - **Evidência:** `PomodoroNaturalCompletionRegressionTest` (`4/4`, zero avisos), `PomodoroControllerTest` (`10/10`, com `tearDown()` aguardando `IDLE`), `P2TimerTickIsolationTest` (`3/3`), `EditalFocoCoverageTest` (`6/6`), `EditalFocoRobolectricTest` (`16/16`) e suíte completa `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --console=plain` com **`104/105` aprovados** (única falha conhecida: `Stage7FeaturesTest.CT042b` pela ausência de `3.json`).

- [x] **M2 · Separar `PlanAndSessionDaos.kt` por Domínio (e Cobrir `ScheduleDao`/`CycleDao`)** *(Prioridade 2 — **CONCLUÍDA**)*
  - **Testes criados antes da divisão:** `M2DaoCharacterizationTest` (`304L`, `4/4` aprovados sobre `PlanAndSessionDaos.kt` original em 19s) cobrindo `ScheduleDao`, `CycleDao` e lacunas diretas de `ReviewDao`/`SessionDao`.
  - **Divisão estrutural aplicada (`com.example.data`, SQL literal e assinaturas intactos):** `PlanAndSessionDaos.kt` removido e substituído por `CycleDao.kt` (`82L`), `ScheduleDao.kt` (`80L`), `ReviewDao.kt` (`119L`) e `SessionDao.kt` (`365L`).
  - **Evidência:** `git diff app/schemas/com.example.data.AppDatabase/6.json` vazio (SHA-256 `a9b03351ad23ee8dc7a21b10251b77bf1451e06c5a6a911b33d81cd104a3b520`), suíte completa **`108/109` aprovados** (única falha conhecida: `Stage7FeaturesTest.CT042b`) e `compile_applet` aprovado.

- [x] **M3 · Extrair Regras Puras de `SessionContext` de `StartSessionSheet.kt`** *(Prioridade 3 — **CONCLUÍDA**)*
  - **Diagnóstico e decisão:** `StartSessionSheet.kt` (`597L`) concentrava transições e construção de `SessionContext` dentro do composable. Extraída apenas a lógica pura em `StartSessionContextHelper.kt` (`254L`, Kotlin puro sem Compose), mantendo a UI coesa no próprio `StartSessionSheet.kt` (`483L`) sem dividir sub-seções visuais desnecessariamente e preservando todos os `Modifier.testTag(...)`, textos, alvos `>= 48.dp` e `DateUtils.todayEpochDay()` sem `remember` (correto para virada do dia).
  - **Evidência sobre o fallback silencioso para `FREE`:** em `CYCLE`/`WEEKLY_SCHEDULE` sem item/bloco selecionado, o texto vazio da UI orienta *"escolha Livre"* e `buildContext()` converte silenciosamente `effectiveSource` para `FREE` (diferente de `REVIEW`, que desabilita confirmação). Regra preservada intacta nesta refatoração; eventual endurecimento (desabilitar confirmação ou exibir aviso explícito) é proposta separada para revisão.
  - **Testes e validação:** `StartSessionSheetCharacterizationTest` (`6/6`, zero avisos; aprovado antes e depois da extração), `StartSessionContextHelperTest` (`2/2`, JUnit puro, zero avisos), `EditalFocoCoverageTest` (`CT010`/`CT032`/`CT034`), `V51AdjustmentsTest` (`CT058`/`CT058b`) e suíte completa `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --console=plain` com **`116/117` aprovados** (única falha conhecida: `Stage7FeaturesTest.CT042b`).

- [x] **M4 · Testes de Borda de `LocalBackupManager` (Codec Mantido Interno)** *(Prioridade 4 — **CONCLUÍDA**)*
  - **Versões confirmadas no código:** Room **`v6`** (`AppDatabase.kt:30`) e backup JSON **`v5`** (`LocalBackupManager.CURRENT_SCHEMA_VERSION = 5`). Núcleo de streaming, snapshot `DEFERRED`, importação em 2 passes, `INSERT OR ABORT`, `PRAGMA defer_foreign_keys`/`foreign_key_check` e limpeza de `tempFile` preservados **sem nenhuma alteração** em `LocalBackupManager.kt`.
  - **Decisão fundamentada sobre o codec de `SettingsPayload`:** **não extraído**. O bloco de settings (`L80–96`, `L491–640`) compartilha `readIntOrDefault`/`readLongOrDefault` com `readMetadataPass`, não possui outros chamadores além do próprio `LocalBackupManager` e já é totalmente exercitado pelos testes de streaming. Extraí-lo apenas para reduzir o arquivo de `647L` para `~480L` adicionaria acoplamento entre arquivos e risco sem benefício concreto de manutenção.
  - **Testes adicionados e evidência:** `M4BackupEdgeCasesTest.kt` (`346L`, **`4/4` aprovados**, zero avisos) cobrindo `M4.1` (`SettingsPayload`: `coerceIn`, tipos inválidos, strings numéricas/booleanas, chaves desconhecidas, `settings: null` vs. `{}`, `schemaVersion` 0/6 e `"tables"`/colunas malformadas com rollback), `M4.2` (`openInput()`: 2 aberturas com fechamento de ambos os streams, falha na 2ª abertura e falha mid-read preservando DB e DataStore) e `M4.3` (cancelamento cooperativo durante `copyFileToStream()` com payload `> 16 KB`: propagação de `CancellationException`, remoção do `tempFile`, preservação do `OutputStream` do chamador e integridade do DB). Suíte completa: **`120/121` aprovados** (única falha conhecida: `Stage7FeaturesTest.CT042b`).

- [ ] **M5 · Testes de Caracterização de Estados Observáveis no `MainViewModel`** *(Prioridade 5 — `Sem dividir MainViewModel`)*
  - **Problema:** `pendingPostSummarySession`/`_dismissedTempPostSummaryIds`, `reviewMigrationState`/`retryReviewIntervalsMigration()`, emissões `messages`/`runSafe` (incl. `onInUse` e `count == 0`) e corrida entre `loadNextSessionsPage()` e invalidação externa não possuem teste unitário direto no `MainViewModel`.
  - **Evidência no código:** `MainViewModel.kt:130-137`, `154-155`, `182-192`, `213-244`, `255-272`, `337-350`, `379-458`.
  - **Benefício esperado:** aumenta a segurança de manutenção da camada de estado central sem introduzir múltiplos `ViewModel`s nem quebrar contratos das 10+ telas que dependem de `MainViewModel`.
  - **Arquivos provavelmente afetados:** `app/src/test/java/com/example/P4SessionKeysetPaginationTest.kt` (ou novo teste focado em `MainViewModel`); **nenhum arquivo em `app/src/main`**.
  - **Testes de caracterização necessários antes da alteração:** não aplicável (etapa exclusivamente de testes).
  - **Testes obrigatórios após a alteração:** nova suíte + `P1`, `P3`, `P4` e `EditalFocoCoverageTest`.
  - **Riscos e cuidados:** manter isolamento de `SettingsDataStore` e `AppDatabase` entre testes no Robolectric (`sdk=36`), evitando compartilhamento residual entre casos.
  - **Critério de aceitação:** todos os 4 subcenários do `MainViewModel` validados com asserts determinísticos e sem alterar código de produção.

- [ ] **M6 · Higiene Pontual de Código Sem Chamadores (Separada das Refatorações)** *(Prioridade 6 — `Baixo risco, apenas após M1–M5`)*
  - **Problema:** `PomodoroController.toggleBlockerDuringSession()` (`18L`), `DomainNormalizer.formatIntervalsCsv` (`1L`, distinto de `ReviewSequenceCalculator.formatIntervalsCsv` em `L230`) e `DomainNormalizer.parseIntervalsCsv` (`17L`, usado apenas em `DomainLogicTest.kt:43-44`), além de `metadata.json`/`res/values/colors.xml` já listados em `15.2`, são resíduos sem uso em produção.
  - **Evidência no código:** `PomodoroController.kt:507-524`; `DomainLogic.kt:54-70, 72`; `DomainLogicTest.kt:43-44`; `metadata.json:3`; `app/src/main/res/values/colors.xml:1-10`.
  - **Benefício esperado:** remove caminhos mortos que podem confundir leituras futuras (e, no caso de `toggleBlockerDuringSession()`, reduz `PomodoroController.kt` de `525L` para `~507L` sem alterar lógica ativa).
  - **Arquivos provavelmente afetados:** `PomodoroController.kt`, `DomainLogic.kt`, `DomainLogicTest.kt`, `metadata.json`, `app/src/main/res/values/colors.xml` (em commits pequenos e independentes).
  - **Testes de caracterização necessários antes da alteração:** confirmar via `grep` global ausência de novos chamadores antes de remover; `M1` concluída antes de editar `PomodoroController.kt`.
  - **Testes obrigatórios após a alteração:** `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --console=plain` e `compile_applet`.
  - **Riscos e cuidados:** confirmar que nenhuma string de `colors.xml` é referenciada em XML/themes (`themes.xml` usa `Theme.DeviceDefault.NoActionBar`) e preservar `majorCapabilities` em `metadata.json`.
  - **Critério de aceitação:** zero referências quebradas, build verde e todos os testes preexistentes passando (exceto `Stage7FeaturesTest.CT042b` por ausência de `3.json`), sem novas regressões.

#### 15.4.5 Riscos Globais e Dependências

- **Dependências e decisões consolidadas:** `M1`–`M4` já cumpriram suas validações prévias (`M2` e `M3` com testes de caracterização aprovados antes da extração; `M4` encerrada apenas com testes de borda e **codec mantido internamente, sem extração futura pendente**). As etapas pendentes (`M5` e `M6`) são independentes entre si (`M5` é exclusivamente de testes; `M6` exige confirmar ausência de chamadores via `grep` antes de remover resíduos, com `M1` já concluída antes de eventual edição em `PomodoroController.kt`).
- **Riscos evitados deliberadamente:** (1) não dividir `PomodoroController` (risco de *race condition* no `persistenceMutex`); (2) não reescrever o núcleo de streaming/snapshot de `LocalBackupManager` (risco de quebrar afinidade `ThreadLocal<SQLiteSession>` e atomicidade WAL); (3) não fragmentar `MainViewModel` em múltiplos `ViewModel`s (alto churn em 10+ telas sem ganho proporcional); (4) não substituir as 8 queries explícitas de `SessionDao` por `@RawQuery` (perda de verificação em compilação).
- **Fora de escopo desta seção:** `Stage7FeaturesTest.CT042b` / `3.json`, validação em dispositivo físico (recomposições, jank, IPC, bateria, SAF real) e novas rodadas de otimização de desempenho (`P8`).

