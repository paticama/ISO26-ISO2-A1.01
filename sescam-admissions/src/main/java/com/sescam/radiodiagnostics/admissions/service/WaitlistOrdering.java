package com.sescam.radiodiagnostics.admissions.service;

import com.sescam.radiodiagnostics.admissions.domain.WaitlistEntry;
import com.sescam.radiodiagnostics.common.admissions.WaitlistPolicyGateway;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Queue-ordering rules of UC-AAD-03 (step 5). The order is deterministic:
 * <ol>
 *   <li>priority, using the order of the configured policy (most urgent first);</li>
 *   <li>waiting time: the oldest request goes first;</li>
 *   <li>orderId, only to break exact ties.</li>
 * </ol>
 * Entries without priority (INCOMPLETE, A2) go last and get no queue position.
 */
public class WaitlistOrdering {

    private final WaitlistPolicyGateway policy;

    public WaitlistOrdering(WaitlistPolicyGateway policy) {
        this.policy = Objects.requireNonNull(policy);
    }

    public Comparator<WaitlistEntry> comparator() {
        List<PriorityLevel> order = policy.priorityOrder();
        return Comparator.comparingInt((WaitlistEntry entry) -> rank(order, entry.getPriority()))
                .thenComparing(WaitlistEntry::getRequestedAt)
                .thenComparing(WaitlistEntry::getOrderId);
    }

    /** Returns a new list with the entries in queue order. */
    public List<WaitlistEntry> order(List<WaitlistEntry> entries) {
        return entries.stream().sorted(comparator()).toList();
    }

    /** Queue positions 1..n by entryId; only queued entries (WAITING, CONFIRMED) get one. */
    public Map<String, Integer> positions(List<WaitlistEntry> entries) {
        Map<String, Integer> positions = new HashMap<>();
        int next = 1;
        for (WaitlistEntry entry : order(entries)) {
            if (entry.isQueued()) {
                positions.put(entry.getEntryId(), next++);
            }
        }
        return positions;
    }

    /** Index in the policy order; no priority or a priority missing from the policy goes after all others. */
    private static int rank(List<PriorityLevel> order, PriorityLevel priority) {
        int index = priority == null ? -1 : order.indexOf(priority);
        return index < 0 ? order.size() : index;
    }
}
