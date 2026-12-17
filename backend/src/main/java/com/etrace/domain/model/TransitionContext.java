package com.etrace.domain.model;

/**
 * 状态迁移上下文参数。
 */
public record TransitionContext(
        String note,
        String collectorId,
        String reasonCode,
        String batchNo
) {
    public static TransitionContext ofNote(String note) {
        return new TransitionContext(note, null, null, null);
    }

    public static TransitionContext empty() {
        return new TransitionContext(null, null, null, null);
    }
}
