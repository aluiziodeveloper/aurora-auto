package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.ai.decision.DecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

// No part of the assistant asks a decision model: the tool search is not on (lesson 08-08).
@SpringBootTest
class DecisionModelTest {

    @Autowired
    ApplicationContext context;

    @Test
    void theAssistantCreatesNoDecisionModel() {
        assertThat(context.getBeanNamesForType(DecisionModel.class)).isEmpty();
    }
}
