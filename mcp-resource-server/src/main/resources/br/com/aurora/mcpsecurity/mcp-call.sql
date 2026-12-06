-- The audit trail of an MCP server of the Aurora (RN13, T07, lesson 16-07): one line for each call it serves. The
-- status stays empty while the call runs; a line with no status is a call that never ended. No arguments (RNF03).
CREATE TABLE IF NOT EXISTS mcp_call (
    id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    server    VARCHAR(100)  NOT NULL,
    method    VARCHAR(40)   NOT NULL,
    name      VARCHAR(200)  NOT NULL,
    subject   VARCHAR(200)  NOT NULL,
    actor     VARCHAR(200),
    scopes    VARCHAR(1000) NOT NULL,
    called_at TIMESTAMP WITH TIME ZONE NOT NULL,
    status    INTEGER
);
