package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.domain.PersonalDataMask;
import java.util.List;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.Ordered;

/**
 * RN04 as an advisor: the user messages are masked on the way to the model, and the plates come back in its answer.
 * Only the blocking call for now: a streamed answer splits a pseudonym across chunks (lesson 06-11).
 */
public final class MaskingAdvisor implements CallAdvisor {

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        PersonalDataMask mask = new PersonalDataMask();
        Prompt prompt = request.prompt();
        List<Message> masked = prompt.getInstructions().stream()
                .map(message -> message instanceof UserMessage user ? masked(user, mask) : message)
                .toList();
        ChatClientResponse response = chain.nextCall(request.mutate()
                .prompt(prompt.mutate().messages(masked).build())
                .build());
        ChatResponse answer = response.chatResponse();
        if (answer == null) {
            return response;
        }
        List<Generation> restored = answer.getResults().stream()
                .map(generation -> {
                    var output = generation.getOutput();
                    String text = output.getText();
                    return text == null
                            ? generation
                            : new Generation(
                                    output.mutate().content(mask.restore(text)).build(), generation.getMetadata());
                })
                .toList();
        return response.mutate()
                .chatResponse(ChatResponse.builder()
                        .from(answer)
                        .generations(restored)
                        .build())
                .build();
    }

    // A message with only a photo has no text, and nothing to mask in it.
    private static Message masked(UserMessage user, PersonalDataMask mask) {
        String text = user.getText();
        return text == null ? user : user.mutate().text(mask.mask(text)).build();
    }

    @Override
    public String getName() {
        return "MaskingAdvisor";
    }

    // Next to the model: after the schema validation (LOWEST_PRECEDENCE - 2000) and before the call to the model
    // (LOWEST_PRECEDENCE). Outside of it, the validation saw PLACA-1, refused the pattern and asked three more times
    // (lesson 06-10). The tool calling advisor comes first by default, so each call of its loop is masked too.
    static final int ORDER = Ordered.LOWEST_PRECEDENCE - 1000;

    @Override
    public int getOrder() {
        return ORDER;
    }
}
