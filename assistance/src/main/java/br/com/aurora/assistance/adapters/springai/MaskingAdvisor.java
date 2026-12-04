package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.shared.domain.PersonalDataMask;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.core.Ordered;
import reactor.core.publisher.Flux;

/**
 * RN04 as an advisor: the messages of the conversation are masked on the way to the model, and the plates come back in
 * its answer, in a blocking call and in a streamed one.
 */
public final class MaskingAdvisor implements CallAdvisor, StreamAdvisor {

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        PersonalDataMask mask = maskOf(request);
        return restored(chain.nextCall(masked(request, mask)), mask::restore);
    }

    // A CallAdvisor is skipped by stream(): without this, the streamed call sent the CPF to the model (lesson 06-11).
    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        PersonalDataMask mask = maskOf(request);
        // qwen3:8b streamed PLACA-1 as PL, ACA, - and 1: no part alone is a pseudonym (lesson 06-11).
        PersonalDataMask.Restoring restoring = mask.restoring();
        AtomicReference<@Nullable ChatClientResponse> last = new AtomicReference<>();
        return chain.nextStream(masked(request, mask))
                .map(part -> {
                    last.set(part);
                    return restored(part, restoring::next);
                })
                .concatWith(Flux.defer(() -> {
                    String rest = restoring.rest();
                    ChatClientResponse end = last.get();
                    return rest.isEmpty() || end == null
                            ? Flux.empty()
                            : Flux.just(end.mutate()
                                    .chatResponse(new ChatResponse(List.of(new Generation(new AssistantMessage(rest)))))
                                    .build());
                }));
    }

    /**
     * The key of the mask of a question in the tool context. The tool loop runs above this advisor, which masks each
     * round; with no mask there, each round masked with a new one, and a tool got the pseudonym the model wrote: the
     * shop got PLACA-1 (lesson 12-03). With it, every round uses the mask of the question, and a tool that receives a
     * plate reads it back.
     */
    public static final String MASK = "aurora.personal-data-mask";

    private static PersonalDataMask maskOf(ChatClientRequest request) {
        return request.prompt().getOptions() instanceof ToolCallingChatOptions options
                        && options.getToolContext() != null
                        && options.getToolContext().get(MASK) instanceof PersonalDataMask mask
                ? mask
                : new PersonalDataMask();
    }

    private static ChatClientRequest masked(ChatClientRequest request, PersonalDataMask mask) {
        return request.mutate().prompt(masked(request.prompt(), mask)).build();
    }

    static Prompt masked(Prompt prompt, PersonalDataMask mask) {
        List<Message> masked = prompt.getInstructions().stream()
                .map(message -> switch (message) {
                    case UserMessage user -> masked(user, mask);
                    // The session gives back the answers as the policyholder read them, with the plates restored.
                    // Masking only the questions sent BRA2E19 to the model on the next call (lesson 07-02).
                    case AssistantMessage answer -> masked(answer, mask);
                    // A tool result carries what the tool read: conversation_search reads the log, with the plates as
                    // the policyholder wrote them (lesson 07-04).
                    case ToolResponseMessage results -> masked(results, mask);
                    default -> message;
                })
                .toList();
        return prompt.mutate().messages(masked).build();
    }

    // A message with only a photo has no text, and nothing to mask in it.
    private static Message masked(UserMessage user, PersonalDataMask mask) {
        String text = user.getText();
        return text == null ? user : user.mutate().text(mask.mask(text)).build();
    }

    // An answer that only calls tools has no text.
    private static Message masked(AssistantMessage answer, PersonalDataMask mask) {
        String text = answer.getText();
        return text == null ? answer : answer.mutate().content(mask.mask(text)).build();
    }

    private static Message masked(ToolResponseMessage results, PersonalDataMask mask) {
        return ToolResponseMessage.builder()
                .responses(results.getResponses().stream()
                        .map(result -> new ToolResponseMessage.ToolResponse(
                                result.id(), result.name(), mask.mask(result.responseData())))
                        .toList())
                .metadata(results.getMetadata())
                .build();
    }

    private static ChatClientResponse restored(ChatClientResponse response, UnaryOperator<String> restore) {
        ChatResponse answer = response.chatResponse();
        return answer == null
                ? response
                : response.mutate().chatResponse(restored(answer, restore)).build();
    }

    static ChatResponse restored(ChatResponse answer, UnaryOperator<String> restore) {
        List<Generation> restored = answer.getResults().stream()
                .map(generation -> {
                    var output = generation.getOutput();
                    String text = output.getText();
                    return text == null
                            ? generation
                            : new Generation(
                                    output.mutate().content(restore.apply(text)).build(), generation.getMetadata());
                })
                .toList();
        return ChatResponse.builder().from(answer).generations(restored).build();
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
