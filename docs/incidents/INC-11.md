# INC-11: The catalog that changed without notice

- **Date:** 2026-12-02
- **Module:** 11, MCP servers
- **Status:** Resolved; the catalog of each MCP server of the Aurora is a snapshot checked in the
  build (lesson 11-09), and the catalog is translated to the domain by symbol, not mirrored from it
  (lesson 11-03)
- **Reproduction:** lesson 11-01, `dev-env/capturas/11-01` on the prototype server and client
  (Spring AI 2.1.0, MCP Java SDK 2.2.0) in their own compose; again at the end of the module,
  `dev-env/capturas/11-12`. On the policy server of the Aurora: lessons 11-09 and 11-12

## Summary

The policy team cleaned up its MCP server. The parameter `coverage` of `checkCoverage` became
`coverageType`, the name of the type in the domain, and its description, which listed the values,
became "O CoverageType da cobertura consultada". Nothing failed in the tests of the team, and it
published without telling anyone. From then on, a policyholder who asked about a windshield heard
that the policy did not cover it. Every request was answered 200, and nobody at the Aurora knew.

## Impact

Reproduced on 2026-12-02 with the prototype server (fixed data) and a client of the assistant on
the modern protocol, `qwen3:8b` at temperature 0:

- With the old catalog, the model sent `coverage=GLASS`, and the answer was "A sua apólice
  AUR-2026-000123 cobre a troca de para-brisa, e a franquia é de R$ 2.500,00."
- The server was replaced by the new catalog with the assistant running. The model sent
  `coverageType=troca de para-brisa`, the server found no coverage by that text and answered
  `covered: false`, and the policyholder heard "A apólice AUR-2026-000123 não cobre a troca de
  para-brisa." An assistant started after the change answered the same.
- Every MCP request had status 200, and there was no exception on either side.
- The counter-test, only the parameter renamed and the old description kept, got `GLASS` and the
  right answer: the shape of the catalog changed and nothing broke.

## Cause

- **The domain leaked into the catalog.** `CoverageType` is a word of the code of the server. The
  model does not read that code; it reads the description, which no longer said which values
  exist.
- **A description is part of the contract.** No field changed type, so no schema check could
  fail; the change was in meaning (lesson 08-05 measured that the description changes what the
  model does).
- **The client saw the change, and that did not help.** The modern client follows the `ttlMs` of
  `tools/list`, and with 0 it lists before each use: the new schema reached the model at the next
  question, word for word, as decision 3 of ADR 0009 expects from the servers of the Aurora.
- **Nothing in the build of the server compared the catalog it published with the one before.**

## Fix

- The catalog of each MCP server of the Aurora is a snapshot in the repository, compared word for
  word in the build; accepting a change is copying the published catalog over the snapshot in the
  same pull request, where the diff is reviewed (ADR 0010, decision 8).
- The `@McpTool` is an inbound adapter that translates the catalog to the domain by symbol: a
  rename in the domain does not reach the catalog (ADR 0010, decision 2).
- The policy server publishes `coverage` with the list of values in the description and in an
  `enum`, as module 08 decided.

At the end of the module (2026-12-03 21:54 UTC) the reproduction gave the same results: `GLASS`
and the right answer with the old catalog; `troca de para-brisa` and "não cobre" with the new one,
in the running assistant and in a new one; every request 200; the same hashes. The change of the
incident applied to the policy server of the Aurora fails 1 of the 152 tests of `shared`, `policy`
and `policy-server`, the snapshot, with the line in the diff.

## Regression check

- `theCatalogIsTheOneInTheSnapshot` in `PolicyServerTest`, `ClaimsServerTest` and
  `InspectionServerTest`, in every build.
- `dev-env/capturas/11-01/rodar.sh`, outside the build, for the behavior of the model.

## Lessons

- The worst break of a contract is the one that passes as success: valid requests, valid answers,
  a wrong reply to the policyholder.
- A hash says that the catalog changed; only a person with the diff decides whether the change is
  acceptable.
- Telling the other teams depends on someone remembering; a failing test does not.
- The integration test with a real client did not catch it: the call still worked. What catches a
  change of meaning is the catalog compared word for word.
