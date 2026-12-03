/**
 * The policy context as an MCP server: its tools, the catalog other applications read, and the resource and the prompt
 * the code of the assistant asks for (ADR 0009). An inbound adapter: it asks the application of the context
 * ({@code PolicyQueries}) and translates the answer to the catalog's words, and a refusal to an error of the protocol.
 */
@NullMarked
package br.com.aurora.policy.adapters.mcp;

import org.jspecify.annotations.NullMarked;
