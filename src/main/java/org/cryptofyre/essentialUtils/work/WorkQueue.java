package org.cryptofyre.essentialUtils.work;

import java.util.Deque;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Thread-safe per-player work queue.
 */
public class WorkQueue {
    private final Deque<WorkItem> q = new ConcurrentLinkedDeque<>();

    public void add(WorkItem wi) { q.addLast(wi); }
    public WorkItem poll() { return q.pollFirst(); }
    public int size() { return q.size(); }
    public boolean isEmpty() { return q.isEmpty(); }
    public void clear() { q.clear(); }
}
