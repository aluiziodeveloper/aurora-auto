# INC-13: The shop that read every claim

- **Date:** 2026-12-04
- **Module:** 13, security I: authorization
- **Status:** Resolved; every server of the Aurora answers only a token issued for it, with the
  scope of the call and the ownership of the data (ADR 0012)
- **Reproduction:** lesson 13-01, `dev-env/capturas/13-01`, a probe outside the repository on
  the Aurora of tag `aula-12-09`; measured again in lesson 13-11, `dev-env/capturas/13-11`, on
  the Aurora of tag `aula-13-10`

## Summary

The Aurora gave the Oficina Centro, a partner shop, the address of its inspection server, so the
shop could follow the inspections of the cars it repairs. The audit found reads of the
inspections of claims of other shops, and repair estimates authorized on the claims server,
which nobody had given the shop. No server of the Aurora asked who was calling: the name in the
`clientInfo` of a request is a label the client writes.

## Impact

Reproduced on 2026-12-04 on the three servers of the Aurora, with a client that wrote
`oficina-centro` in its `clientInfo` and sent no `Authorization`, three times with the same
result:

- `inspectionStatus` of the claim of the shop and of a claim of another shop: both `SCHEDULED`.
- `resources/read` of `aurora://policies/AUR-2026-000100` to `000199`: the five policies that
  exist, with the period and the coverages; the other 95 answered "Resource not found", which
  told which numbers exist.
- `authorizeRepair` of the estimate of the Oficina Centro (R$ 3.200,00) and of the Auto Mecânica
  Sul (R$ 4.100,00): both `AUTHORIZED`, below the approval limit of RN02, with no person asked.

## Cause

- **Nobody authenticated the caller.** The servers were built in module 11 for the assistant, in
  a network only it reached; giving an address to another company made them public.
- **Every capability went with the address.** A server had no notion of a scope: who reached it
  could read, list and write.
- **The data had no owner on the servers.** RN03 held in the search of the corpus (09-07), not in
  the tools: an id or a sequential number was enough.
- **The errors told what exists.** "Resource not found" for the numbers with no policy turned a
  read into an enumeration.

## Fix

- One authorization server with the four clients registered beforehand, dynamic registration
  off, and a scope per resource and action (ADR 0012, decision 2).
- The servers are resource servers: no token, 401; a token for another server or signed by
  another key, 401 (decision 3).
- The scope of each tool and resource is checked before it runs, with the 403 of the spec
  (decision 4).
- A policyholder reads only their policy and its inspections; the clients of the Aurora read all;
  any other client reads nothing that has an owner; what is not yours is answered as what does
  not exist (decision 5).
- `authorizeRepair` exists only on a claims server started with the profile `writes` (decision
  6), and the assistant sends each server a token for it alone (decision 7).

At the end of the module (2026-12-04) the requests of the incident were made again, on each
server as its application declares it, protected, with the data of 13-01 and with tokens asked
of the real authorization server with the credentials of the shop:

- With no token, 401 on the three servers.
- The shop asking for `policy.summary.read` or `claim.repair.authorize`: `invalid_scope`.
- The 100 policy numbers: 100 × 401 with no token or with its token for the inspection server,
  and 100 × 403 with its token for the policy server; no answer tells which numbers exist.
- `authorizeRepair` with its token for the claims server: 403 `scope="claim.repair.authorize"`,
  and both estimates still open.
- `inspectionStatus` with its token: "ainda não tem vistoria" for both claims, its own too.

## Regression check

- `McpResourceServerTest`: no token, a token for another server, a forged one.
- `McpScopesTest` and `ClaimsServerTest`: the scope of each name, the 403.
- `McpCallersTest`, `PolicyServerTest` and `InspectionServerTest`: the owner of each read.
- `ClaimsServerWithoutWritesTest`: no tool that writes outside the profile `writes`.
- `AuthorizationServerTest`: no dynamic registration, the scopes of each client.
- `ServerTokensTest`: the assistant sends each server a token for it, and the partners none.

## Lessons

- An address is not a permission. A server that another company reaches needs to know who calls,
  what it may do and over what, three questions with three answers.
- A token must say for whom it was issued, and the server must check it against its own
  configured name, not the one the request carries.
- The shop now reads less than it needs: the inspection of its own cars waits for the Aurora to
  know which claims are its work (module 15). Closing on the safe side has a cost, and the cost
  has an owner.
- What reaches a server from the model is still unchecked text; the attacks that go through the
  model are module 14.
