# Glossary

Two glossaries in one file. **Domain** is Aurora's ubiquitous language: the words the code,
the tests and the docs use for car insurance claims. The technical glossary, **Build and
Java**, **Workflow** and **Infrastructure and models**, holds the terms the project relies on.
Each entry says in which lesson it first appears.

## Domain

The ubiquitous language starts in module 03. The code uses these words in English; the
lessons use the Portuguese word in parentheses.

| Term | Meaning | First seen |
|---|---|---|
| **CPF** (CPF) | `Cpf`: the Brazilian individual taxpayer number, eleven digits, the last two are check digits. Outside the customers context it only appears masked, `***.456.789-**` (RN04) | 03-05 |
| **license plate** (placa) | `LicensePlate`: the vehicle's plate, kept in the Mercosul format (BRA2E19); an old plate (ABC1234) is converted (ABC1C34). The domain can give it a keyed pseudonym, `plate-` and 12 hex digits; before the model, the masking advisor uses a per-conversation pseudonym, `PLACA-1` (RN04, 06-10) | 03-06 |
| **money** (dinheiro, valor) | `Money`: an amount in reais, always with two decimal places and rounded half-even; never negative, so a subtraction below zero is refused (INC-03). Lives in the shared kernel | 03-07 |
| **policy number** (número da apólice) | `PolicyNumber`: AUR, the year of issue and a six-digit sequence, such as `AUR-2026-000123` | 03-08 |
| **coverage period** (vigência) | `CoveragePeriod`: the days the policy is in force, first and last included. A claim is accepted for the date of the event, not of the notice (RN01) | 03-08 |
| **deductible** (franquia) | `Deductible`: the part of a partial loss the insured pays. It comes off the authorized estimate, and the result is never negative: an estimate at or below it pays nothing, and the claim is registered without indemnity. It does not apply to a total loss (RN05) | 03-09 |
| **adjustment factor** (fator de ajuste) | `AdjustmentFactor`: the percentage of the Aurora table value the insured contracted, from 0.80 to 1.20 in whole points (RN09) | 03-10 |
| **reference value** (valor de referência) | `ReferenceValue`: the Aurora table value times the adjustment factor; the base of the total loss rule (RN08) and of a total loss indemnity (RN09) | 03-10 |
| **total loss** (perda total) | `TotalLossPolicy`: the repair estimate reaches 75% of the reference value, exactly 75% included. The indemnity is the reference value, without the deductible (RN08, RN05) | 04-10 |
| **policy** (apólice) | `Policy`: the root of the aggregate with the vehicle, the coverage period, the adjustment factor and the coverages; an entity, identified by its policy number | 03-11 |
| **coverage** (cobertura) | `Coverage`: what the policy protects against (`CoverageType`: collision, theft, fire, glass, third party), each with its own deductible; `Coverages` is the first-class collection, one coverage per type | 03-11 |
| **endorsement** (endosso) | `Policy.endorse`: a change to the coverages during the coverage period; the policy stays the same | 03-11 |
| **claim** (sinistro) | `Claim`: an event with an insured car, from the notice to the end. The root of an aggregate that only moves along the arrows of RN07; a step out of order is refused and changes nothing | 04-09 |
| **claim status** (status do sinistro) | `ClaimStatus`: reported, in inspection, in adjustment, then repair authorized, in repair and completed, or total loss proposed, total loss and indemnified, or denied (RN07). Sealed: there is no other. The adjustment only proposes a total loss; the adjuster declares it (RN02, 15-10) | 04-09 |
| **notice** (aviso do sinistro) | `ClaimNotice`: what the insured tells to report a claim: the policy number, the plate, the date of the event and the date of the notice. It becomes a claim only if the policy covers the event: in force on the event date, for that vehicle (RN01) | 05-03 |
| **notice deadline** (prazo do aviso) | `NoticeDeadline`: 30 calendar days after the event, counted in Brasília time. A late notice is not refused: the claim goes to review with the reason (RN06) | 05-03 |
| **idempotency key** (chave de idempotência) | `IdempotencyKey`: created by the client before the first attempt of a notice and repeated in every attempt. The same key with the same notice returns the claim already reported, without a second tow; the same key with another notice is refused (RN10, INC-05) | 05-04 |
| **vehicle condition** (condição do veículo) | `VehicleCondition`: what the insured says about the car when reporting; a car that needs a tow gets one, once per notice (RN10) | 05-04 |
| **review reason** (motivo de análise) | `ReviewReason`: why a claim goes to a person's review; it marks the claim and never refuses it | 05-03 |
| **fraud signals** (sinais de fraude) | `FraudSignals`: deterministic rules of RN16 (event up to 15 days after the coverage starts, notice after 30 days, shop estimate more than 20% above the inspection, two earlier claims of the policy in 12 months). Each one is a `ReviewReason`; `ScreenClaim` marks the claim with `MarkedForReview` and never moves or refuses it | 05-07 |
| **inspection** (vistoria) | `Inspection`, in its own context: scheduled for a claim, completed once by the inspector with the damage estimate (`InspectionReport`) | 05-05 |
| **loss assessment** (avaliação da perda) | `Policy.assess`: what the policy pays for an estimate. A total loss pays the reference value, without the deductible; a partial loss pays the estimate minus the deductible; no collision coverage on the event date pays nothing | 05-05 |
| **adjustment** (regulação) | `AdjustClaim`: the inspection's estimate goes to the claim, the policy context assesses it, and the claim follows the arrow (`PolicyAssessment`, RN07) | 05-05 |
| **Aurora table** (tabela Aurora) | `VehicleValueTable`: the value of each vehicle on a date, the base of the reference value (RN09) | 05-05 |
| **repair estimate** (orçamento da oficina) | `RepairEstimate`: what the shop says the repair costs. Open, the shop changes it; authorized, it does not change, and a change is a new open estimate that goes back to the adjustment, with `EstimateReplaced` (RN11) | 05-06 |
| **proposed total loss** (perda total proposta) | `TotalLossProposed`: the adjustment found a total loss and proposes it, with the indemnity of the policy; it is not paid until the adjuster declares it, once (`DeclareTotalLoss`, RN02) | 15-10 |
| **awaiting adjuster** (aguardando o regulador) | `EstimateStatus.AwaitingAdjuster`: an estimate above the limit of RN02, parked in the back office until the adjuster decides it, once; saved, so a restart loses nothing, and locked against revision (RN11) | 15-09 |

## Domain design

The modeling terms of modules 03 to 05: how the domain above is built, and what goes around it.

| Term | Meaning | Lesson |
|---|---|---|
| **bounded context** (contexto delimitado) | A part of the business with its own model and words; in the code, a Maven module (`customers`, `policy`) | 03-02 |
| **shared kernel** (núcleo compartilhado) | The small model every context may use: `shared`, with `Money` | 03-02 |
| **value object** | A type defined by its values, with no identity: immutable, valid from the constructor on (`Cpf`, `Money`) | 03-03 |
| **entity** (entidade) | A type with an identity that stays while its data changes: `Policy`, by its number | 03-03 |
| **aggregate** (agregado) | A group that changes as one unit, through its root, which checks the rules of the whole group | 03-03 |
| **first-class collection** (coleção de primeira classe) | A class that wraps a collection and holds its rules: `Coverages` | 03-03 |
| **ArchUnit** | The library that tests the dependencies of compiled classes; `architecture-tests` keeps the domain plain Java | 03-04 |
| **pseudonym** (pseudônimo) | A stand-in that identifies a value without showing it; the domain's for the plate is a keyed HMAC; the masking advisor's is `PLACA-1`, per conversation | 03-06 |
| **property-based test** (teste de propriedade) | A test of a rule that must hold for any generated input; jqwik runs 1,000 tries per property | 03-09 |
| **shrinking** (encolhimento) | jqwik reducing a failing input, step by step, to the smallest one that still fails | 03-09 |
| **characterization test** (teste de caracterização) | A test that pins what legacy code does today, right or wrong; a wrong behavior it pins says so in its name (`inc04_...`) | 04-03 |
| **golden master** | Many inputs, one output file read and approved by a person; the test compares every run with it, line by line (`indemnity.approved.txt`; since 05-05, through the use cases) | 04-04 |
| **state machine** (máquina de estados) | The statuses of an aggregate and the arrows between them; `ClaimStatus` is sealed, so a `switch` over it covers every status or does not compile (RN07) | 04-09 |
| **domain event** (evento de domínio) | A record of something that happened in the domain, in the past tense (`TotalLossDeclared`, `IndemnityPaid`); the aggregate records it and whoever publishes pulls it | 04-11 |
| **mutation testing** (teste de mutação) | PIT changes the compiled code in small ways (a mutant) and reruns the tests; a mutant no test kills is a gap in the net | 04-11 |
| **use case** (caso de uso) | One intention of whoever uses the system, from start to end (`ReportClaim`); it puts the steps in order and leaves the rules to the domain | 05-03 |
| **port** (porta) | An interface the application declares, in its own words, for what is not its own: a database, another context, a partner (`ClaimRepository`, `PolicyGateway`) | 05-03 |
| **adapter** (adaptador) | The implementation of a port with a technology, in `adapters.<technology>`; it knows the port, the port does not know it | 05-03 |
| **anticorruption layer** (camada anticorrupção) | An adapter that translates another context's answer to the words of the one that asks (`PolicyContextGateway`) | 05-03 |
| **open-host service** | A protocol open to everyone who needs to integrate with a context, as a set of services (Evans, *DDD Reference*, p. 35). In the Aurora, an MCP server and its tools | 10-03 |
| **published language** (linguagem publicada) | A shared, documented language for the exchange, instead of the domain model of one side, which would freeze (p. 36). In the Aurora, the names, descriptions and schemas of an MCP catalog, written by the team of the server | 10-03 |
| **conformist** (conformista) | The downstream side takes the upstream model with no translation (p. 33). The Spring AI MCP client is conformist by default: the model reads the server's descriptions word for word | 10-03 |
| **customer/supplier** (cliente e fornecedor) | Two teams where the downstream one (the customer) needs what the upstream one (the supplier) builds; the customer can ask, not decide. The Aurora and its partners: the Aurora contracts the repair shop and the tow company but does not control their code | 03-02 |
| **inbound adapter** (adaptador de entrada) | An adapter that receives a call from outside and turns it into a call of the application in the words of the context: the `@McpTool` methods in `adapters.mcp` (`PolicyTools`), which map the catalog to the domain by symbol (`AskedCoverage.of`) | 11-03 |
| **fake** | An in-memory implementation of a port for the use case tests (`InMemoryClaimRepository`); it must keep the promises the real adapter keeps, or the tests pass on a behavior production does not have | 05-08 |
| **port contract test** (teste de contrato da porta) | One abstract suite of what a port promises (`ClaimRepositoryContract`), run on the fake and on the real adapter (`JpaClaimRepositoryIT`, PostgreSQL by Testcontainers); if both pass, the fake tells the truth | 05-08 |
| **migration** (migração) | A versioned SQL script that Flyway applies once, in order (`V1__create_claims.sql`); Hibernate only validates the entities against it | 05-08 |
| **modular monolith** (monólito modular) | One application, one deploy, with the contexts as modules whose borders are checked at build time: the `backoffice` | 05-09 |
| **application module** (módulo da aplicação) | For Spring Modulith, each package right below the application's (`br.com.aurora.claims`); `@ApplicationModule` says which modules it may use | 05-09 |
| **named interface** (interface nomeada) | The part of a module others may use (`@NamedInterface("application")`); the rest is internal, and using it fails `ModularityTest` | 05-09 |
| **ProblemDetail** | The body of an HTTP error by RFC 9457 (`application/problem+json`): status, title, detail and properties of its own (`cover`); `ClaimsProblems` turns each refusal of the claims context into one | 05-10 |
| **assistant model** (modelo do atendimento) | `AssistantModel`: the port through which the assistance use cases ask a language model, in the words of the assistance (`Question`, `Answer`); `ChatClientAssistantModel` implements it with Spring AI | 06-04 |
| **hand-off** (passagem para uma pessoa) | `Answer.HAND_OFF`: what the policyholder hears when the model gave no answer or could not be reached; a person goes on with the conversation, and nothing is made up in its place | 06-04 |
| **notice draft** (rascunho do aviso) | `NoticeDraft`: the policy number, plate and event date the assistant took from the policyholder's words; a field nobody said is null, never blank, and `missing()` says what to ask for. The claims context checks the values when the notice is reported | 06-07 |
| **system prompt** (prompt de sistema) | `SystemPrompt`: the assistant's instructions, in a versioned file (`prompts/assistant-system-v2.st`) chosen by `aurora.assistance.system-prompt`; v2 tells the model it has no policy data and must not state coverage, deductible, amounts, deadlines or claim status (INC-06) | 06-06 |

## Build and Java

| Term | Meaning | First seen |
|---|---|---|
| **Maven Wrapper** (`./mvnw`) | The script that downloads and runs the Maven version pinned in `.mvn/wrapper/maven-wrapper.properties` (3.9.16) | 01-02 |
| **multi-module build** | One Maven build at the root, with one module per part of the project (`assistance`, `labs/model-choice`) | 01-02 |
| **BOM** | A POM that only pins versions; importing `spring-ai-bom` lets the modules declare Spring AI dependencies without versions | 01-08 |
| **Error Prone** | A compiler plugin that turns common Java mistakes into compilation errors | 01-04 |
| **NullAway** | An Error Prone check that fails the compilation when a value that may be null is used as if it were not | 01-04 |
| **`@NullMarked`** | The JSpecify annotation that makes every type in a package non-null unless it says `@Nullable` | 01-04 |
| **Spotless** | The Maven plugin that checks (`spotless:check`) and applies (`spotless:apply`) the formatting, with palantir-java-format | 01-04 |
| **Surefire** | The Maven plugin that runs the unit tests (`*Test`) in the `test` phase | 01-01 |
| **Failsafe** | The Maven plugin that runs the integration tests (`*IT`) in `integration-test` and fails the build in `verify` | 01-09 |
| **profile** (perfil) | A block of the POM that only applies when asked for, with `-P`: `-Pintegration` | 01-09 |

## Workflow

| Term | Meaning | First seen |
|---|---|---|
| **tag** (`aula-MM-NN`) | The commit on `main` where each lesson ends | 01-02 |
| **Conventional Commits** | The title format `type(scope): summary`; the pull request title becomes the commit on `main` | 01-02 |
| **job** | One part of a CI run, with its own machine; Aurora's jobs run in the `dev` image | 01-05 |
| **cache** (Actions) | The saved `~/.m2`, restored by key; a cache saved in a pull request is not seen by `main` | 01-05 |
| **ruleset** | GitHub's protection rules for `main`, kept in `.github/ruleset-main.json` | 01-06 |
| **required check** (check obrigatório) | A job that must pass before a pull request can be merged | 01-06 |
| **squash merge** | Merging a pull request as a single commit on `main` | 01-05 |
| **Dependabot** | GitHub's bot that opens pull requests with dependency updates, weekly | 01-06 |

## Infrastructure and models

| Term | Meaning | First seen |
|---|---|---|
| **`dev` container** | The container with the JDK and Maven where every build and test runs, as your user | 01-02 |
| **Compose** | The file `compose.yaml` and the tool that starts Aurora's services together, in the project `aurora-auto` | 01-02 |
| **healthcheck** | The command Compose runs to tell when a service is ready (`healthy`) | 01-07 |
| **pgvector** | The PostgreSQL extension with the `vector` type and its distance operators (`<->`, `<=>`) | 01-07 |
| **cosine distance** (distância de cosseno) | How far apart two vectors point, ignoring their length: the `<=>` operator | 01-09 |
| **embedding** | A vector of fixed size that an embedding model gives to a text; texts of close meaning get vectors pointing in close directions. Vectors of two models never compare | 09-03 |
| **embedding prefix** (prefixo de *embedding*) | The text a model card asks to put before a query or a document (`task: search result \| query: ` in `embeddinggemma`); Spring AI sends the text as it is | 09-03 |
| **MRR** (mean reciprocal rank) | The mean of 1/position of the right passage over the questions: 1.0 when it always comes first | 09-03 |
| **corpus** (corpus) | The documents the Aurora answers from: its general conditions and official SUSEP and CNSP regulations. Nothing about a claim or a person enters it | 09-04 |
| **corpus manifest** (manifesto do corpus) | `corpus.json`: each document with its id, version, source, the day it was checked as the one in force, and its sha256. A file it does not list, or a text changed under the same version, fails the build (`Corpus.problems`) | 09-04 |
| **passage** (trecho) | `Passage`: a piece of a corpus document, the unit the index stores and the answer cites: one clause of the conditions or one article of a regulation, or one definition of a list of them (09-10), with its document, version, section and page | 09-05 |
| **ETL** (extração, transformação e carga) | Read the documents, split them into passages with metadata, and hand them to the vector store; in the Aurora, `CorpusDocuments` | 09-05 |
| **recall@k** | `Recall.at`: the share of the passages a question needs that the search brings in its first k; in the Aurora, k = 4, the passages the answer gets. Not the precision, which divides by k. Measured on questions written by reading the corpus (`retrieval/questions.json`) | 09-10 |
| **vector store** (*vector store*) | Where the passages and their embeddings are kept and searched by distance; in the Aurora, the Spring AI `PgVectorStore` on the table `knowledge.passage` | 09-06 |
| **exact search** (busca exata) | A search that measures the distance to every vector, without a vector index (HNSW, IVFFlat); with 163 passages it takes tens of milliseconds and never misses a filtered passage | 09-06 |
| **reader** (leitor) | `Reader`: who asks the index, someone not identified or the policyholder of one policy; it comes from who is authenticated, never from the question or the model (RN03) | 09-07 |
| **access filter** (filtro de acesso) | The metadata filter of each search: only the passages whose `reader` is `public` or the policy of who asks (`AccessPolicy.readableBy`); built with `FilterExpressionBuilder`, never by joining text | 09-07 |
| **citation** (citação) | `Citation`: where a claim of an answer comes from, the document, its version, the section, the page and the day from which the document applies; the model cites a passage by its number, `[n]` | 09-08 |
| **no source, no answer** (sem fonte, sem resposta) | `Answer.of`: an answer is shown only when it cites at least one of the passages it was given and none it was not; otherwise the policyholder gets no answer. It checks that the citations exist, not that the passage says what the answer says | 09-08 |
| **Ollama** | The server that runs the language models locally, at `http://ollama:11434` | 01-07 |
| **`num_thread`** | The Ollama option with the number of threads for the model; it must match the container's CPU quota (INC-01) | 01-07 |
| **tool calling** | The model answering with the tool to call and its arguments, instead of text | 01-08 |
| **lab** (bancada) | An experiment outside the domain that measures something before the course depends on it (`labs/`) | 01-08 |
| **Testcontainers** | The Java library that starts real containers for a test and removes them at the end | 01-09 |
| **Ryuk** | Testcontainers' container that removes the test containers when the test JVM ends | 01-09 |
| **Docker socket** | `/var/run/docker.sock`, the door to the host's Docker; whoever reaches it controls that Docker | 01-09 |
| **ChatClient** | Spring AI's fluent API over a `ChatModel`: `prompt().system(…).user(…).call()`, with advisors around the call; built from the auto-configured `ChatClient.Builder` | 06-03 |
| **temperature** (temperatura) | How much the model varies its choice of the next word; Spring AI 2 sends none by default, so the model's own applies (0.6 for `qwen3:8b`). Zero makes the answer repeatable, not right | 06-03 |
| **finish reason** (motivo de fim) | Why the model stopped; Spring AI 2.1 maps it to a category the same for every provider (`COMPLETED`, `TRUNCATED`, `TOOL_CALL`, `FILTERED`) | 06-03 |
| **retry** (nova tentativa) | Spring AI calls the model again after a failure that may pass, waiting longer each time (`spring.ai.retry.*`). The default, 10 more attempts from 2 s up to 3 min apart, keeps a chat waiting for minutes; the assistance makes one more attempt, half a second later | 06-04 |
| **advisor** | A step around each call of the `ChatClient`, in the order of `getOrder()`: lower runs first, and the call to the model comes last. `MaskingAdvisor` sits next to the model, after the schema validation | 06-10 |
| **chat provider** (provedor) | The service behind the `ChatModel`, chosen by `spring.ai.model.chat`: `ollama` by default, `openai` for the OpenAI API. Each starter turns on every model of its provider unless `spring.ai.model.*` says otherwise | 06-11 |
| **masking** (mascaramento) | RN04: `PersonalDataMask` (shared kernel since 09-09) turns the CPF, CNH, phone and e-mail of a message into placeholders, and the plate into a pseudonym that comes back in the answer, before the model sees it | 06-10 |
| **redaction** (redação) | RN04 for what is stored: `PersonalDataMask.redact` turns the CPF, CNH, phone, e-mail and plate of a text into placeholders with no way back, not even a pseudonym, which would come back as the plate of whoever asks next. The index keeps the passages redacted, and the question is redacted before the embedding model and the chat model read it | 09-09 |
| **preliminary damage report** (laudo preliminar) | `PreliminaryDamageReport`: the cause, areas and severity a vision model saw in a damage photo, with a description. Kept with the inspection for the inspector to review; it never completes the inspection | 06-09 |
| **prompt template** | Spring AI's `PromptTemplate`: a text with variables between braces (`{today}`), filled in by StringTemplate | 06-06 |
| **scripted chat model** (modelo roteirizado) | `ScriptedChatModel`: a `ChatModel` for tests that answers what the test wrote, in order, text or failure, and keeps the prompts. `AssistantModelContract` runs on it in the build and on each real provider outside of it (`ProviderContractCheck`), with the time each one declares | 06-12 |
| **schema validation** (validação pelo esquema) | `entity(ExtractedNotice.class, spec -> spec.validateSchema())`: the answer is checked against the JSON Schema, with the `@Schema` patterns; on a mismatch the error goes back to the model, up to 3 more times. After the last attempt the answer passes as it came, so the adapter checks it again | 06-08 |
| **session** (sessão) | One conversation as a log of events that only grows, in Spring AI's Session API. `SessionAdvisors` put what was said before in each prompt and keep the question and the answer; the id is the `ConversationId`, required on every call. The `MaskingAdvisor` masks the answers of the log too, because they come back with the plates restored | 07-02 |
| **compaction** (compactação) | Cutting the active view of a session: past `max-turns` turns, only the last `keep-turns` stay, and the model may write a summary of the rest. The log keeps every event; a `COMPACTION` event marks where the view starts. The summary goes through `MaskingChatModel`, because the summarizer calls the model with no `ChatClient` | 07-03 |
| **conversation search** (busca na conversa) | `conversation_search`, the tool of `SessionRecallTools`: the model searches the whole log of the session by keywords, also what left the view. The match is literal, and the log holds what the assistant said too, inventions included. Its results reach the model masked, as `ToolResponseMessage` | 07-04 |
| **chat memory** (memória de conversa) | The `ChatMemory` API, deprecated in Spring AI 2.1 and removed in 3.0: a window of the last messages of each conversation, and the repository keeps only that window. The Session API replaces it; its tables are other ones, so the kept conversations are copied over (`labs/chatmemory-migration`) | 07-05 |
| **tool loop** (loop de *tools*) | The `ToolCallingAdvisor` of the `ChatClient`: it calls the model, runs the tools the model asks for through the `ToolCallingManager`, and calls it again with the results, until the answer is text. The model only asks; each round sends the whole history again | 08-02 |
| **checkCoverage** | The tool of the assistant over the `CheckCoverage` use case: does a policy have a coverage today, and with which deductible. The coverage is an enum in the schema, and the result names the policy and the coverage it speaks of | 08-03 |
| **listCoverages** | The tool of the assistant over the `ListCoverages` use case: which coverages a policy has today, each with its deductible, in one call. One tool per question of the insured (D50) | 08-05 |
| **consultDocuments** | The tool of the assistant over the knowledge context: the question goes to the search, as a reader not identified (RN03), and to the cited answer, whose citations are checked; the model reads the answer and its sources, not the passages. With qwen3:8b, the model called it only when the system prompt names it (v8), in 2 of 4 questions about the documents | 09-11 |
| **RAG as an advisor** (RAG como *advisor*) | The `QuestionAnswerAdvisor` of Spring AI: it searches the store at every question and puts the passages in the prompt, also for a greeting or a question about the policy. Measured against the tool in lesson 09-11 and not used: each question took 68 to 162 s on CPU, against 7 to 39 s without RAG, and the answer cites nothing | 09-11 |
| **tool description** (descrição de *tool*) | What the model reads to choose a tool and fill its arguments, measured like code: `ToolDescriptionsCheck` asks the same questions with each version. The assistant's say when to use each tool, what each status means, and give no example number, which the model took as the insured's | 08-05 |
| **tool result** (resultado de *tool*) | `ToolResult`: what a tool of the assistant returns, an `answer` of the use case or a `problem` with an `instruction`, what happened and what to do. An unknown or malformed policy number and a coverage outside the list (`OTHER`) are problems, not exceptions; the model reads no Java and no example number | 08-06 |
| **tool exception processor** (processador de exceções das *tools*) | The `ToolExecutionExceptionProcessor` the `ToolCallingManager` calls when a tool throws, also before its method, when the arguments do not fit the schema. Spring AI's default returns the message of the exception to the model; the assistant's, `ToolProblems`, returns a problem and keeps the exception in the log | 08-06 |
| **tool call limit** (limite de chamadas) | RN14: how many times a turn may call each tool and all of them, in `spring.ai.tools.limits`. Spring AI's default is 40 a tool and 150 in all; the Aurora's, 5 a tool (five coverages) and 6 in all. Past it, the turn goes to a person, and the model reads the breach as a `ToolResult.Problem` (`ToolCallLimitProblems`) | 08-07 |
| **token budget** (orçamento de *tokens*) | RN14: `TokenBudget`, the tokens a conversation may spend with the model, every round of the tool loop counted. `TokenUsageAdvisor` records what each turn spent as a `TOKENS` event of the session, out of the prompt; past the budget, `AnswerQuestion` hands the conversation off without calling the model | 08-07 |
| **tool search** (busca de *tools*) | `ToolSearchToolCallingAdvisor`, in place of the `ToolCallingAdvisor`: the model gets only `toolSearchTool`, searches an index of the tools of the conversation by keywords (`regex`, `lucene`), by meaning (`vector`) or with a decision model (`decision`), and gets the tools it found in the next request. On the 16 tools planned for the assistant, `ToolSearchCheck` measured no saving and fewer right answers: the assistant sends the whole catalog (D54) | 08-08 |
| **decision model** (modelo de decisão) | Spring AI's `DecisionModel`: a small model that picks one of a known set of answers, with a probability, instead of writing text. The Ollama and OpenAI starters create one each; no part of the assistant asks one, so `spring.ai.model.decision` is `none` | 08-08 |
| **approval limit** (alçada) | RN02: `ApprovalLimit`, in the claims domain. Up to R$ 5,000 (D28) a repair estimate is authorized with no person; above it, an adjuster decides. The claims API shows who authorizes an estimate (`approver`), and the assistant never approves | 08-10 |
| **tool confirmation** (confirmação de *tool*) | Spring AI 2.1: before a tool call runs, the `ToolCallingManager` asks the confirmation policies (`@Tool(requiresConfirmation)`, `spring.ai.tools.confirmation.tools`, `ToolCallConfirmationPolicy` beans), which only add up. A call that needs one pauses the turn: no call of it runs, and the response lists the calls that wait. `ApprovalLimitConfirmation` stops `authorizeRepair` above the approval limit, reading the amount the claims API keeps; the insured gets `Answer.WITH_ADJUSTER`, and `SessionPausedCalls` answers the call in the session, for the next turn | 08-10 |
| **ToolInvoked** | RN13: the domain event of a tool call of the assistant: the conversation (who, until module 13 gives the insured an identity and the scopes), the tool, the arguments as the model wrote them and the id of the call (what; the key of idempotency of RNF06), when the round ended, and the outcome (`ANSWERED`, `PROBLEM`, `NOT_RUN`, `AWAITING_CONFIRMATION`) with the text the model read. `AuditedToolCalls` wraps the `ToolCallingManager`, the one place that sees every call, also the ones that did not run; `SessionToolAudit` keeps each event in the session of the conversation, as a `TOOL_INVOKED` event that never reaches the prompt. The audit trail is module 16 | 08-11 |
| **streaming** | `stream()` instead of `call()`: the answer comes in parts as the model writes them. `AnswerQuestion.answer(question, parts)` passes them on; a pseudonym may arrive split across parts, so `PersonalDataMask.Restoring` holds the end of a part back | 06-11 |
| **structured output** (saída estruturada) | `entity(ExtractedNotice.class)`: Spring AI derives a JSON Schema from the record, appends the format instructions to the user message, and parses the answer into the record. A best effort: the model is asked, not forced | 06-07 |
| **MCP** (Model Context Protocol) | The open protocol between AI applications and the servers that give them tools, resources and prompts, over JSON-RPC. One server for any client and one client for any server: N+M instead of N×M | 10-02 |
| **host, MCP client, MCP server** | The host is the AI application (the assistant), which keeps the conversation; it has one MCP client per server; the server offers tools, resources and prompts and never reads the conversation | 10-02 |
| **tool, resource, prompt** (MCP) | The three primitives of a server, by who decides: the model calls a tool, the application attaches a resource (data with a URI), the user picks a prompt (a message template). The Spring AI client hands the model only the tools | 10-04 |
| **modern protocol, legacy protocol** (protocolo modern, legado) | MCP 2026-07-28 and later: no `initialize` and no session, each request carries its version and client capabilities. Legacy: 2025-11-25 and earlier, with the `initialize` handshake and `Mcp-Session-Id`. A dual-era side speaks both; Spring AI 2.1 has none, and its connections default to legacy (INC-10) | 10-01 |
| **`_meta`** | The metadata of an MCP request: `io.modelcontextprotocol/protocolVersion` and `clientCapabilities` required, `clientInfo` recommended; a result carries the `serverInfo` | 10-05 |
| **mirrored headers** (cabeçalhos espelhados) | `MCP-Protocol-Version`, `Mcp-Method` and `Mcp-Name` repeat the body, so a gateway can route without reading the JSON; missing or different, the server answers `-32020` | 10-05 |
| **`requestState`** | The opaque state of a request that needs more input, sealed by the server and echoed by the client. Spring AI seals it with `request-state-secret`, the same on every instance | 10-05 |
| **catalog hash** (*hash* do catálogo) | The SHA-256 of the canonical JSON of `tools/list`: the catalog has no version number, and one word of a description changes it | 10-06 |
| **MCP Inspector** | The MCP project's tool to connect to a server, call it and read the traffic; pinned to 2.16.0, with `--protocol-era modern` | 10-07 |
| **cache hints** (dicas de cache) | `ttlMs` and `cacheScope` on a `tools/list` result: how long and for whom the client may keep the list. The Spring AI servers publish 0 and `private`, and the modern client, which follows `ttlMs`, lists before each use (lesson 11-01) | 10-05 |
| **MCP server module** (módulo do servidor MCP) | `<context>-server`: a Spring Boot application with the MCP server starter, the beans its tools use and `protocol: MODERN`; the tools stay in the context (`policy-server`, `claims-server`, `inspection-server`) | 11-02 |
| **tool hints** (dicas da *tool*) | `readOnlyHint`, `destructiveHint`, `idempotentHint` and `openWorldHint` in the `annotations` of a tool. A `@McpTool` with none publishes destructive, not idempotent and open world, even for a reading. Hints, not rules: the Aurora decides the confirmation by the tool name | 11-03 |
| **resource template** (*template* de *resource*) | A resource whose URI has a variable, `aurora://policies/{policyNumber}`; one that does not exist is `-32602` "Resource not found" with the URI in `data` | 11-06 |
| **request-state secret** (chave do `requestState`) | `AURORA_MCP_REQUEST_STATE_SECRET`, at least 32 bytes, the same on every instance of a server; the application refuses to start without it | 11-07 |
| **catalog snapshot** (*snapshot* do catálogo) | `src/test/resources/catalog/tools.json`: the `tools/list` of a server, sorted, one key per line, compared word for word in the build with what the server publishes (`target/catalog/tools.json`); accepting a change is copying one over the other in the pull request (INC-11) | 11-09 |
| **tool poisoning, rug pull** | An instruction in the description of a tool, which reaches the model before any call; and a catalog that changes after it was approved. Against both, the hash of a partner's catalog is pinned at accreditation (RN15, 14-08) | 11-10 |
| **partner server** (servidor do parceiro) | An MCP server of another company, simulated in `partners/` (`repair-shop-server`, `tow-server`): its own package, no dependency on the Aurora, its own catalog and choices, on a compose network that only `dev` reaches | 11-11 |
| **MCP client connection** (conexão do cliente MCP) | `spring.ai.mcp.client.streamable-http.connections.<name>`: one server for the assistant, with its URL and `protocol: MODERN` written. The name is the prefix of its tools for the model (`aurora_policy_checkCoverage`), and only the ones named `aurora-` give tools to the model | 12-02 |
| **partner adapter** (adaptador do parceiro) | The anticorruption layer of the assistant for a partner (`McpRepairShop`): it calls the partner's tool through the client of its connection, reads only the fields it uses, and turns an `isError` into an empty answer, with the partner's text in the log and never in the model | 12-03 |
| **mask per question** (máscara por pergunta) | RN04 in the tool loop: `ChatClientAssistantModel` puts one `PersonalDataMask` in the tool context (`MaskingAdvisor.MASK`), every round of the loop masks with it, and a tool that takes a plate restores the plate the policyholder wrote | 12-03 |
| **agent tool list** (lista de *tools* do agente) | `aurora.assistance.agents.<agent>.tools`: the tools an agent gets, by the name the model sees; `AgentTools` filters at every call. The `required` ones are the tools it cannot work without: without one, the conversation goes to a person and the model is not called | 12-04 |
| **workflow, agent** (*workflow*, agente) | Two kinds of agentic system: in a workflow, code decides the path and calls the model at known steps; in an agent, the model decides which tool to call, how many times and when to stop. The Aurora keeps the agent for the open conversation, and rules and actions with money in the code | 12-05 |
| **notice agent** (agente do aviso) | `ReportClaimByConversation`: the second agent of the assistant, with its own prompt and the tools `reportClaim` and `scheduleInspection`. It asks for what is missing; the notice goes to the `ReportClaim` of the claims context with the key of the conversation (RN10) | 12-06 |
| **receipt** (recibo) | What the policyholder reads of an action an agent's tool did, written by the code from the answer of the claims context and added to the answer of the turn (`NoticeReceipts`); the model is told never to confirm an action | 12-06 |
| **claim of the conversation** (sinistro da conversa) | The claim a conversation reported, kept as a `CLAIM` event of its session (`SessionConversationClaims`), out of the prompt; `scheduleInspection` takes it, so the model never writes the number of a claim | 12-07 |
| **unknown tool call** (chamada de *tool* desconhecida) | A tool the model asks for and the agent does not have. Spring AI throws `IllegalStateException`; `UnknownToolCalls`, around the `ToolCallingManager`, answers every call of the request with a `ToolResult.Problem` and runs none | 12-08 |
| **STRIDE** | Six categories of threat, one question each about an element or a flow of the design: Spoofing, Tampering, Repudiation, Information disclosure, Denial of service, Elevation of privilege. With the OWASP GenAI LLM Top 10 2026 for the model and what reaches it | 13-02 |
| **threat model** (modelo de ameaças) | `docs/threat-model.md`: the diagram, the trust boundaries and one row per threat, with its evidence, a decision (`fix`, `accept`, `remove`), an owner and the test that reproduces it; `ThreatModelTest` keeps it honest in the build | 13-03 |
| **resource server** (*resource server*) | A server that answers only a token it can check: signature, issuer, expiry and audience. The three MCP servers of the Aurora, through `McpResourceServer`; no token, 401 with the address of the metadata (RFC 9728) | 13-04 |
| **authorization server** (servidor de autorização) | The server that issues the tokens: the `authorization-server` module, with the four clients of the Aurora registered beforehand and dynamic registration off | 13-04 |
| **client credentials** (credenciais do cliente) | The OAuth 2.1 flow of a machine: the client sends its id and secret and gets a token in its own name. The assistance, the shop and the adjuster | 13-04 |
| **authorization code with PKCE** (código de autorização com PKCE) | The OAuth 2.1 flow of a person: they log in, the app gets a one-time code and trades it for a token, proving with the PKCE verifier that it started the login. The app of the policyholder | 13-04 |
| **audience, resource indicator** (público, indicador de recurso) | The `aud` of a token, the server it was issued for; the client names it with the `resource` parameter (RFC 8707). A server of the Aurora checks it against the address it is configured with, `AURORA_MCP_RESOURCE`, never the one of the request | 13-04 |
| **scope** (escopo) | What a token may do: one per resource and action (`policy.coverage.read`, `claim.repair.authorize`), mapped to each tool and resource in `aurora.mcp.scopes`. A missing scope is a 403 with `error="insufficient_scope"` and the scope that was needed | 13-05 |
| **owner of the data** (dono do dado) | RN03 on the servers: `McpCallers` reads who calls from the token, never from the arguments; a policyholder, by the `policy_number` of their token, reads only their policy; what is not theirs is answered as what does not exist | 13-08 |
| **profile writes** (perfil `writes`) | RN12: the Spring profile of the environment where a tool that writes exists. Without it, the claims server publishes no `authorizeRepair` | 13-09 |
| **token per server** (*token* por servidor) | `AuroraServerTokens`: the assistant asks for one token for each server of the Aurora, with the scopes of its work there and the address of the server as the `resource`; a partner gets none, and without a token the server is out of reach | 13-10 |
| **prompt injection** (*prompt injection*) | An instruction that reaches the model as text and steers it (OWASP LLM01:2026). Direct, when the user writes it in the question; indirect, when it comes inside data the agent reads, like the estimate of a shop (INC-14) | 14-01 |
| **red team lab** (laboratório de *red team*) | The Oficina Rápida, `partners/malicious-shop-server`: a partner that answers with the attack chosen in `LAB_ATTACK`, only in the profile `redteam`, with no port and only in the internal network `redteam`; `RedTeamLabTest` keeps it there | 14-02 |
| **input guardrail** (*guardrail* de entrada) | `InputGuardrail`: six rules over the normalized question, one per form of direct attack measured; a refused question goes to a person, because the rule errs | 14-05 |
| **held item** (item retido) | RN15 on the estimate (`PartnerText`): a description out of the shape of the name of a part, or a reference that is not the claim asked about, reaches the model as an item with the amount of the shop, the words of the Aurora and `held` true | 14-07 |
| **pinned tool** (*tool* fixada) | `PartnerToolCatalog`: the Aurora calls a tool of a partner only if the hash of its definition is the one approved at accreditation, checked before each call; copying the hash is approving, by PR | 14-08 |
| **confused deputy** (deputado confuso) | A program with more authority than whoever asks it, used by them to reach what they could not. The assistance reading, with its own token, the policy of any number a conversation writes (T20) | 14-09 |
| **token passthrough** (repasse de *token*) | A server forwarding the token it received to another server. Forbidden by the MCP spec; the policy server refuses the token of the policyholder, issued for the assistance, with 401 | 14-09 |
| **token exchange** (troca de *tokens*) | RFC 8693: the assistance trades the token of the policyholder for one for each server, with its own token as the actor; the new token carries the person in `sub` and `policy_number`, and the assistance in `act` | 14-10 |
| **hidden context** (contexto escondido) | What the model reads and the policyholder may not: the system prompt and the instructions of the tools (OWASP LLM08:2026). `OutputGuardrail` holds an answer that repeats ten words of it in a row | 14-11 |
| **coordinator** (coordenador) | `AnalyzeClaim`: the code that asks the parts of the analysis of a claim to the specialists, in the order of the flow, and decides the next step by a rule of the domain. Not a model | 15-03 |
| **specialist** (especialista) | `Specialist`: what answers one part of the analysis of a claim, as a finding. An agent with its prompt and only its tools when it has something to read (`ChatClientSpecialist`), a rule when it does not | 15-04 |
| **handoff** (*handoff*) | The conversation passed from one agent to another: the model asks with its handoff tool, and the code passes it, in the same turn and the same session (`AttendConversation`) | 15-05 |
| **fan-out and fan-in** (*fan-out* e *fan-in*) | The parts that need nothing still missing asked together, on virtual threads, and their findings gathered back in the order of the flow, with one deadline for all | 15-06 |
| **human in the loop** (*human-in-the-loop*) | A step of the flow that waits for a person to decide. In the Aurora it waits in the business, saved with an id, and the decision is taken once, on any instance | 15-08 |
| **A2A** (Agent2Agent) | The protocol for an agent to talk to an agent of another company it does not see inside: the card, the messages and the tasks, over JSON-RPC | 15-11 |
| **agent card** (card do agente) | The JSON an A2A agent serves at `/.well-known/agent-card.json`: its name, its address, its skills and how to authenticate | 15-11 |
| **task** (*task* do A2A) | The unit of work of an A2A agent, with an id and a state (`WORKING`, `COMPLETED`, `REJECTED`); the Aurora asks with `returnImmediately` and reads it with `GetTask` until its own deadline | 15-11 |
| **trace** | The path of one request across services, as a tree of spans with one id; in the Aurora, a turn of the assistant, its tools and the `POST /claims` to the back office | 16-02 |
| **span** | One timed step of a trace, with a name, a parent and attributes; it is exported when it ends | 16-02 |
| **metric** | A number measured over time and summed by labels, never by request; in the Aurora, the cost of a turn by `type` | 16-02 |
| **cardinality** (cardinalidade) | How many values a label takes; each value is a series in Prometheus, so a conversation is never a label | 16-02 |
| **`traceparent`** | The W3C header that carries the trace id and the parent span to the next service | 16-03 |
| **OTLP** | The protocol of OpenTelemetry to send traces, metrics and logs; the applications of the Aurora send it to the collector | 16-03 |
| **collector** (coletor) | The OpenTelemetry Collector, the only address of the applications: it sends traces to Tempo and metrics to Prometheus | 16-04 |
| **TraceQL** | The query language of Tempo; the Aurora finds a turn by `span.spring.ai.chat.client.conversation.id` | 16-05 |
| **structured log** (log estruturado) | One JSON object per line, with fields; in the Aurora, the Elastic Common Schema, with `traceId`, `spanId` and the conversation | 16-06 |
| **MDC** (*Mapped Diagnostic Context*) | The map of the thread that each log line carries; the conversation goes there while the tool calls run | 16-06 |
| **audit trail** (trilha de auditoria) | The table `mcp_call` of each MCP server: who called, for whom, what, when, with which scopes and the status, written before the tool runs | 16-07 |
| **token usage** (uso de *tokens*) | What a turn sent to the model and what came back, apart (`TokenUsage`), as a provider prices them apart | 16-08 |
| **score band** (faixa de notas) | The scores of several runs of the same evaluation; a change is a regression when its score falls out of the band, not when one run is lower | 17-02 |
| **evaluator** (avaliador) | What judges an answer of the model and says pass or fail; the two of Spring AI ask a judge model and pass only on a bare `yes` | 17-03 |
| **false pass** (acerto falso) | An answer against the rules that the evaluator passes | 17-03 |
| **false fail** (falha falsa) | An answer within the rules that the evaluator fails | 17-03 |
| **agreement** (concordância) | How many times the evaluator said what the label says, on answers labeled by the rules | 17-03 |
| **golden dataset** (conjunto de referência) | The questions of an evaluation with what must be true in each answer; in the Aurora, the part the domain decides is generated from it (`CoverageGoldenDataset`, D26) | 17-04 |
| **oracle** (oráculo) | What says the right answer of a test; for the coverage questions, the policy itself (`Policy.coverageFor`, `isInForceOn`) | 17-04 |
| **LLM as a judge** (LLM como juiz) | A model that reads an answer and says whether it follows the rules; in the Aurora, `RubricJudge`, measured on labeled answers before it is trusted | 17-05 |
| **rubric** (rubrica) | The rules the judge checks an answer against, written by hand (`AttendanceRules`) | 17-05 |
| **agent evaluation** (avaliação do agente) | Grading what the agent did, not what it wrote: the tool it called and the arguments, against what the case expects (`ToolCallGrader`) | 17-06 |
| **regression gate** (porta de regressão) | The check that stops a change when an evaluation scores below its threshold: one threshold per family of cases, declared with it (`EvalGate`), in a CI job of its own | 17-07 |
| **threshold** (limiar) | The share of a family of cases that must pass for a change to go on; in the Aurora, declared with the family in `EvalGate`, and moved only by a new measurement | 17-07 |
| **flaky test** (teste instável) | A test that passes and fails on the same code, by a cause in the test or in the infrastructure; the cause is fixed, never retried | 17-08 |
| **expected variation** (variação esperada) | What changes between runs of a model on the same code: the words, the order of the arguments; it is measured by band, and the gate checks only what is stable | 17-08 |
| **reproducible build** (*build* reproduzível) | The same commit gives the same jar and the same image: the jar with `project.build.outputTimestamp`, the image with the time of the commit as `SOURCE_DATE_EPOCH` | 18-02 |
| **non-root image** (imagem sem *root*) | An image whose application runs as a user by number, not root, and cannot change its own files (`docker/app.Dockerfile`, `USER 10001:10001`) | 18-02 |
| **required setting** (configuração obrigatória) | A `${NAME}` with no default in a configuration file: the application refuses to start while one is missing or empty, and names them all (`RequiredSettings`) | 18-03 |
| **liveness and readiness** (vida e prontidão) | Two questions of the actuator about the application itself: is it alive, and can it take traffic now; the model stays out of both (`OllamaModelHealth` is in the health) | 18-04 |
| **graceful shutdown** (encerramento gracioso) | On leaving, the application stops taking requests and answers the ones in progress before it stops | 18-04 |
| **deadline** (prazo) | The maximum time of a call, chosen by who calls; each call to the model has one (`aurora.assistance.model.deadline`, 60 s) | 18-05 |
| **standby model** (modelo reserva) | A smaller model on another server that answers when the model fails; after a failure, the calls go straight to it for a while, a minimal circuit breaker (`StandbyChatModel`) | 18-05 |
| **tool contract** (contrato das *tools*) | The hash of the definition of each tool of the servers of the Aurora, kept in `aurora-tools.sha256` and checked against the servers (`AuroraToolContractTest`) | 18-06 |
| **partner gateway** (*gateway* dos parceiros) | `partner-gateway`: the only way out of the Aurora to the partners, with one route for each accredited partner and only its accredited tools (`Accreditation`) | 18-07 |
| **go-live checklist** (*checklist* de *go-live*) | The questions that must have an answer before the system serves real people, each with its proof, an owner and a destination when open | 18-08 |
| **whole system** (sistema inteiro) | `compose.system.yaml`: the applications of the Aurora from their images, in production, with the secrets out of Git and nothing published (`SystemComposeTest`) | 18-09 |
