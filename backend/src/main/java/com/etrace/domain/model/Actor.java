package com.etrace.domain.model;

import java.util.Objects;

/**
 * 状态迁移操作者值对象。
 */
public record Actor(String userId, Role role) {
    public Actor {
        Objects.requireNonNull(role, "role must not be null");
    }

    public static Actor system() {
        return new Actor("SYSTEM", Role.SYSTEM);
    }
}
