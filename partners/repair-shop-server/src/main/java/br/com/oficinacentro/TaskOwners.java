package br.com.oficinacentro;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.a2aproject.sdk.server.ServerCallContext;
import org.a2aproject.sdk.server.auth.TaskAuthorizationProvider;
import org.a2aproject.sdk.server.auth.TaskOperation;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Each task of the agent is read and changed only by the client that created it (lesson 15-14; D119, item 4). The
 * client is the subject of the token, as Spring Security validated it: the community server puts an unauthenticated
 * user in the context of every call, so the user of the SDK says nothing.
 */
final class TaskOwners implements TaskAuthorizationProvider {

    private final Map<String, String> owners = new ConcurrentHashMap<>();

    @Override
    public boolean checkCreate(ServerCallContext context, TaskOperation operation) {
        return caller() != null;
    }

    @Override
    public void recordOwnership(ServerCallContext context, String taskId, TaskOperation operation) {
        String caller = caller();
        if (caller != null) {
            owners.putIfAbsent(taskId, caller);
        }
    }

    @Override
    public boolean isTaskRecorded(String taskId) {
        return owners.containsKey(taskId);
    }

    // With no task, the list: anyone authenticated asks it, and the SDK asks again for each task in it.
    @Override
    public boolean checkRead(ServerCallContext context, @Nullable String taskId, TaskOperation operation) {
        String caller = caller();
        return caller != null && (taskId == null || caller.equals(owners.get(taskId)));
    }

    @Override
    public boolean checkWrite(ServerCallContext context, String taskId, TaskOperation operation) {
        String caller = caller();
        return caller != null && caller.equals(owners.get(taskId));
    }

    private static @Nullable String caller() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null || !authentication.isAuthenticated() ? null : authentication.getName();
    }
}
