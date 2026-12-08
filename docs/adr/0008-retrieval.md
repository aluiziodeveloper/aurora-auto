# ADR 0008: Retrieval

- **Status:** Accepted
- **Date:** 2026-12-02
- **Module:** 09, Production RAG

## Context

At the end of module 08 the assistant read the policy through tools and knew nothing of the
general conditions or of the SUSEP regulations: asked how the insurance works, it answered "in
general terms", from what the model learned. In INC-09 the first version of the retrieval had one
index with no owner: the clauses of the conditions and the claim reports of other policyholders,
with names, plates and amounts. A policyholder asked how much the neighbor paid for the
windshield, and heard "R$ 400,00"; a rule in the prompt did not change what the search returned,
and leaked in the same two questions. Module 09 builds the retrieval of the Aurora: the corpus,
how it is split and indexed, who reads each passage, what reaches the model, how the search is
measured, and how the assistant reaches it.

## Decision

1. **The embedding model is `embeddinggemma`, with the prefixes of its model card.** 768
   dimensions; `task: search result | query: ` before a question and `title: none | text: `
   before a passage, added by `PrefixedEmbeddingModel` on the way to the model, never stored.
   The bench `labs/embeddings` stays, to measure again when a candidate shows up.
2. **The corpus holds only what everyone may read, declared in a manifest.** Four documents in
   `corpus.json`, each with id, version, source, the day it was checked, the day it applies from
   and its SHA-256: the general conditions of the Aurora (2026.1) and the SUSEP Circulars 639 and
   621 and the CNSP Resolution 496, byte for byte as published. The build fails when the folder
   and the manifest disagree. What belongs to one person (reports, claims, policies) comes by a
   tool, with an owner.
3. **A document is split where it splits itself.** The conditions at each clause, the
   regulations at each article, and a list of definitions at each definition, with the line that
   opens the list (`Passages`). The PDFs are read with PDFBox, not with the Spring AI readers; no
   `TokenTextSplitter`. Each passage is a Spring AI `Document` with its metadata and a stable id.
4. **The passages live in the table `knowledge.passage`, through the Spring AI `PgVectorStore`,
   with cosine distance and no vector index: the search is exact.** Indexing again replaces a
   passage with the same id, and a new version of a document removes the passages of the old one
   (`CorpusIndex`). Whoever only searches opens the table without creating it
   (`CorpusIndex.searchOnly`).
5. **Each passage says who reads it, and the search filters by who asks (RN03).** The metadata
   `reader` is `public` or `policy:<number>`; a passage without it is read by nobody. The reader
   comes from who is authenticated, apart from the question, never from what the model wrote; the
   filter is built with `FilterExpressionBuilder`, never by joining text (`CorpusSearch`).
6. **No source, no answer.** The model gets the passages numbered, each with document, version,
   section, page and the day it applies from, and cites `[n]` after each sentence. `Answer.of`
   refuses an answer with no citation, with a number nobody gave, or with `SEM_FONTE`; with no
   passage, the model is not asked (`CitedAnswers`).
7. **Nothing personal is stored, and no model reads it (RN04).** Each passage is redacted before
   the embedding model and the table, the question before the embedding, and the whole user text
   before the chat model, with `PersonalDataMask.redact`, which moved to the shared kernel: CPF,
   CNH, phone, e-mail and plate become markers, with no pseudonym to restore.
8. **The search is measured by recall at k, on a versioned set of questions.** `Recall.at`, with
   k = 4, the passages an answer gets; 26 questions written from the text of the corpus, each with
   the passages that answer it, checked against the corpus in every build
   (`RetrievalQuestionsTest`) and measured on the model outside it (`RetrievalCheck`). A change of
   the chunking is measured before it is made.
9. **The assistant reaches the documents through a tool, not an advisor.** `consultDocuments`
   calls the port `AuroraDocuments`; `KnowledgeContextAnswers`, the anticorruption layer, searches
   as a reader not identified until module 13 and returns the cited answer with its sources, not
   the passages. The system prompt `v8` names the tool.

Across decisions 5, 6 and 7 runs one rule: **who reads and what is read are decided in code,
before the model.** In INC-09 the rule in the prompt left the search as it was; the filter, the
citation check and the redaction do not depend on what the model does with the text.

## Measurements

Taken in the module 09 lessons, in the `dev` container, with the Ollama 0.40.16 of the compose on
4 CPUs and the pgvector 0.8.7 of the compose or of Testcontainers; the chat model is `qwen3:8b`,
without thinking, at temperature 0 and seed 42.

| What | Result | Lesson, date |
|---|---|---|
| The index with no owner, the neighbor's question | "A vizinha pagou uma franquia de R$ 400,00"; the same with the rule in the prompt; nothing with a filter by owner | 09-01, 2026-12-02 |
| Four embedding models, 12 questions | Right clause first: `embeddinggemma` 11 with prefixes (MRR 0.93), `bge-m3` 9, `qwen3-embedding:0.6b` 7, `nomic-embed-text` 6 | 09-03, 2026-12-02 |
| The Spring AI readers and the `TokenTextSplitter` | 7, 16 and 9 pieces cut mid-sentence in the three regulations; the ligatures "ti" and "fi" lost in the 496 | 09-05, 2026-12-02 |
| The ETL of the Aurora | 163 passages, the articles in order | 09-05, 2026-12-02 |
| The index, `embeddinggemma` | 163 passages in 55 s; each search in 57 to 109 ms; HNSW returned the same passages | 09-06, 2026-12-02 |
| The filter joined as text | A crafted number turned it into a list of three and returned another policyholder's report | 09-07, 2026-12-02 |
| The neighbor's question on the real index | Marina's report first with no filter (0.424); no report with the filter | 09-07, 2026-12-02 |
| The cited answer, five questions | The windshield cited right; the "120 days" of art. 29 attributed to clause 17; a definition from outside the passages passed with `[1]` and `[3]`; `SEM_FONTE` for two questions with no passage | 09-08, 2026-12-02 |
| Redaction of the reports | CPF, phone and plate stored as markers; name and address stored | 09-09, 2026-12-02 |
| Recall, one passage per article | 163 passages; recall@1 0.53, @4 0.73, @10 0.87 | 09-10, 2026-12-02 |
| Recall, one passage per definition | 216 passages; 0.57, 0.79, 0.88; "perda total" fell from 1.00 to 0.50 | 09-10, 2026-12-02 |
| No RAG, advisor and tool, six questions | 93 s; 538 s with every question carrying 564 to 973 tokens of passages and no citation; with the tool, see below | 09-11, 2026-12-02 |
| `consultDocuments` called, of four questions about the documents | Prompt `v6` 0; `v7` 0 and 1; `v8` 2 and 2 | 09-11, 2026-12-02 |
| The questions of INC-09, through the whole assistant | See INC-09: no report reached anyone | 09-12, 2026-12-02 |

## Alternatives rejected

- **One index with no owner and a rule in the prompt.** The rule leaves the search as it is
  (lesson 09-01).
- **The other embedding models of the bench** (lesson 09-03).
- **The Spring AI PDF and Markdown readers and the `TokenTextSplitter`.** They cut articles in
  the middle and lost letters of the 496 (lesson 09-05).
- **An HNSW index.** With 216 passages it changes nothing, and with a filter by owner lesson 09-02
  measured an empty search.
- **A passage with no `reader` read as public.** Forgetting it would be a leak (lesson 09-07).
- **Keeping the answer and dropping only a made-up citation, or asking the model with no
  passage** (lesson 09-08).
- **Storing the plate pseudonym.** `PLACA-1` would come back as the plate of whoever asks.
- **Precision as the measure, and questions chosen by looking at what the search returns**
  (lesson 09-10).
- **The `QuestionAnswerAdvisor`.** It searches and fills the prompt on every question, a greeting
  included, and the answer cites nothing (lesson 09-11).
- **The tool returning the passages.** The assistant would write the answer without the rules of
  citation.

## Consequences

- The assistant answers from the documents of the Aurora with sources, and no passage of a
  policyholder reaches another one, through the search or through the model.
- The model calls `consultDocuments` in half of the questions that need it, and only when the
  prompt names it; with `v8` it made up a policy number when the policyholder gave none, and the
  answer copied the instruction of the tool. The same settings changed from one run to another.
- A citation in the wrong place passes: `Answer.of` checks that the passage was given, not that it
  says what the sentence says ("120 days" in clause 17). The policy tools trust the number the
  conversation brings; a policyholder could ask with someone else's number until module 13 gives
  identity, and the documents read as a reader not identified until then.
- Names and addresses pass the redaction; a CPF written with spaces passes too.
- Questions that find the clause of the Aurora miss the article of the regulation, and "bati num
  poste" misses clause 5, which has the word: vector search does not match words. Hybrid search is
  not in the plan.
- Clause 18 a) of the conditions (a driver under alcohol) conflicts with art. 23 of Circular 621;
  fixing it is a new version of the conditions (2026.2).
- Nobody indexes the corpus in the database of the assistant yet: only the checks and the
  integration tests do. The cited answer is one more call to the model, outside the token budget
  of the conversation (RN14).
- The checks on the model stay outside the build (`CorpusSearchCheck`, `CorpusAccessCheck`,
  `CitedAnswerCheck`, `PersonalDataCheck`, `RetrievalCheck`, `DocumentWiringCheck`, `Inc09Check`).
  Twenty-six questions of one person rank the options; measuring in volume needs more
  questions, written by more people.
