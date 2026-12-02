# Lab: which local embedding model finds the right clause?

Embeds 11 clauses of fictional Aurora general conditions and 12 questions of policyholders, in
their own words (`src/main/resources/cases.json`), with each model given as an argument. For each
question it ranks the clauses by cosine similarity (`Similarity`, `Ranking`) and records where the
right clause came: first, among the first three, and the mean of 1/position (`Score`, MRR). Three
sentence pairs of lesson 09-02 show what the similarity does not see: the negation scores higher
than the paraphrase in every model.

## Running it

With `ollama` up and the models pulled, inside the `dev` container:

```bash
./mvnw -q -ntp -pl labs/embeddings spring-boot:run -Dspring-boot.run.arguments="qwen3-embedding:0.6b bge-m3 embeddinggemma nomic-embed-text"
./mvnw -q -ntp -pl labs/embeddings spring-boot:run -Dspring-boot.run.arguments="qwen3-embedding:0.6b bge-m3 embeddinggemma nomic-embed-text --prefixes"
```

Without `--prefixes`, the texts go as they are, as Spring AI's `OllamaEmbeddingModel` sends them.
With it, each question and each clause gets the prefix its model card asks for (`prefixes` in
`cases.json`); `bge-m3` needs none. A warm-up call loads each model and stays out of the timing.

## Results (2026-12-02)

Ollama 0.40.16 with 4 CPUs (`num_thread` 4). Two runs of each, with the same positions and
similarities; the times are of the first run.

| Model | Size | Dimensions | First (no prefix) | First (prefixes) | First three (prefixes) | MRR (prefixes) | 11 clauses |
|---|---|---|---|---|---|---|---|
| `qwen3-embedding:0.6b` | 639 MB | 1,024 | 5/12 | 7/12 | 9/12 | 0.69 | 1.9 s |
| `bge-m3` | 1.2 GB | 1,024 | 9/12 | 9/12 (none) | 10/12 | 0.82 | 1.4 s |
| `embeddinggemma` | 621 MB | 768 | 8/12 | **11/12** | 11/12 | **0.93** | 0.6 s |
| `nomic-embed-text` | 274 MB | 768 | 6/12 | 5/12 | 6/12 | 0.52 | 0.7 s |

- Every model returns vectors of length 1.000: the dot product and the cosine give the same order.
- No model put "Bati de frente num poste. A Aurora conserta?" on the collision clause (positions 5
  to 11): the clause says "colisão", the policyholder says "bati". Asked with the word of the
  clause, `embeddinggemma` and `bge-m3` put it first.
- `nomic-embed-text` pulls most questions to the rental-car clause, and scores the English sentence
  at 0.42 against its Portuguese paraphrase (0.82 in `bge-m3`).
- Negation (`"Meu para-brisa não trincou…"`) against the sentence it denies: 0.78 to 0.99, higher
  than the true paraphrase in all four.

`embeddinggemma`, with its prefixes, is the embedding model of the course (decision D57). Twelve
questions on eleven clauses only rank the candidates: the retrieval on the real corpus is measured
in lesson 09-10.
