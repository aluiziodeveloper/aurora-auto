package br.com.aurora.assistance.adapters.partners;

import br.com.aurora.assistance.application.ShopNegotiation;
import br.com.aurora.assistance.domain.ShopEstimate;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.a2aproject.sdk.client.transport.jsonrpc.JSONRPCTransport;
import org.a2aproject.sdk.spec.A2AClientException;
import org.a2aproject.sdk.spec.Artifact;
import org.a2aproject.sdk.spec.DataPart;
import org.a2aproject.sdk.spec.EventKind;
import org.a2aproject.sdk.spec.Message;
import org.a2aproject.sdk.spec.MessageSendConfiguration;
import org.a2aproject.sdk.spec.MessageSendParams;
import org.a2aproject.sdk.spec.Part;
import org.a2aproject.sdk.spec.Task;
import org.a2aproject.sdk.spec.TaskQueryParams;
import org.a2aproject.sdk.spec.TaskState;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

/**
 * The agent of the shop over A2A (lessons 15-12 and 15-13). The request goes as data, with the ceiling as text; the
 * task comes back at once, and the Aurora asks for it until it ends or until its own deadline. The answer is read as
 * data, through the rule of the Aurora (RN15): the items, never the total of the shop, and no text of the shop.
 */
public final class A2aShopNegotiation implements ShopNegotiation {

    private static final Log log = LogFactory.getLog(A2aShopNegotiation.class);

    private final JSONRPCTransport shop;
    private final Duration timeout;
    private final Duration interval;

    public A2aShopNegotiation(String url, Duration timeout, Duration interval) {
        this.shop = new JSONRPCTransport(url);
        this.timeout = timeout;
        this.interval = interval;
    }

    @Override
    public Optional<ShopEstimate> revise(String claimNumber, String plate, BigDecimal ceiling) {
        try {
            Optional<Task> task = finished(send(claimNumber, plate, ceiling));
            if (task.isEmpty() || task.get().status().state() != TaskState.TASK_STATE_COMPLETED) {
                log.warn("The shop gave no revision of the claim " + claimNumber + ": "
                        + task.map(t -> t.status().state().name()).orElse("no answer in " + timeout));
                return Optional.empty();
            }
            return estimate(claimNumber, task.get());
        } catch (A2AClientException e) {
            log.warn("The shop could not be asked for the revision of the claim " + claimNumber, e);
            return Optional.empty();
        } catch (NumberFormatException e) {
            log.warn("The shop answered the revision of the claim " + claimNumber + " with an amount out of shape");
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    // The task at once (returnImmediately): no connection waits for the work of the shop.
    private EventKind send(String claimNumber, String plate, BigDecimal ceiling) throws A2AClientException {
        Message message = Message.builder()
                .role(Message.Role.ROLE_USER)
                .messageId(UUID.randomUUID().toString())
                .parts(List.of(new DataPart(
                        Map.of("claimNumber", claimNumber, "plate", plate, "ceiling", ceiling.toPlainString()))))
                .build();
        return shop.sendMessage(
                MessageSendParams.builder()
                        .message(message)
                        .configuration(MessageSendConfiguration.builder()
                                .returnImmediately(true)
                                .build())
                        .build(),
                null);
    }

    // GetTask until a final state, or until the deadline of the Aurora: empty when the shop does not end in time.
    private Optional<Task> finished(EventKind answer) throws A2AClientException, InterruptedException {
        if (!(answer instanceof Task task)) {
            return Optional.empty();
        }
        long deadline = System.nanoTime() + timeout.toNanos();
        while (!task.status().state().isFinal()) {
            if (System.nanoTime() + interval.toNanos() > deadline) {
                return Optional.empty();
            }
            Thread.sleep(interval);
            task = shop.getTask(new TaskQueryParams(task.id()), null);
        }
        return Optional.of(task);
    }

    // The data of the answer, in the words of the shop: the reference and the items, each amount as text.
    private static Optional<ShopEstimate> estimate(String claimNumber, Task task) {
        List<Artifact> artifacts = task.artifacts();
        if (artifacts == null) {
            return Optional.empty();
        }
        for (Artifact artifact : artifacts) {
            for (Part<?> part : artifact.parts()) {
                if (part instanceof DataPart data
                        && data.data() instanceof Map<?, ?> fields
                        && fields.get("estimateNumber") instanceof String reference
                        && fields.get("items") instanceof List<?> items) {
                    return Optional.of(ShopEstimate.fromPartner(
                            claimNumber,
                            reference,
                            items.stream()
                                    .filter(Map.class::isInstance)
                                    .map(item -> (Map<?, ?>) item)
                                    .map(item -> ShopEstimate.Item.fromPartner(
                                            String.valueOf(item.get("description")),
                                            new BigDecimal(String.valueOf(item.get("amount")))))
                                    .toList()));
                }
            }
        }
        return Optional.empty();
    }
}
