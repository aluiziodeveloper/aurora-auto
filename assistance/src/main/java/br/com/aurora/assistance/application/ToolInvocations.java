package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ToolInvoked;

/** Port: where the tool calls of the assistant go, to be audited (RN13, lesson 08-11). */
@FunctionalInterface
public interface ToolInvocations {

    void invoked(ToolInvoked event);
}
