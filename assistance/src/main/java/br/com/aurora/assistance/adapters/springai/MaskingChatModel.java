package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.domain.PersonalDataMask;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * RN04 for a call that reaches the model with no ChatClient, and so with no advisor: the summary of a conversation.
 * The same mask as the {@link MaskingAdvisor}, on the way to the model and back (lesson 07-03).
 */
public final class MaskingChatModel implements ChatModel {

    private final ChatModel model;

    public MaskingChatModel(ChatModel model) {
        this.model = model;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        PersonalDataMask mask = new PersonalDataMask();
        return MaskingAdvisor.restored(model.call(MaskingAdvisor.masked(prompt, mask)), mask::restore);
    }

    // getOptions, and not getDefaultOptions: the ChatClient reads this one (lesson 07-04).
    @Override
    public ChatOptions getOptions() {
        return model.getOptions();
    }
}
