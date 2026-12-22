package dev.flaglab.domain;

public enum AssignmentReason {
    OVERRIDE,
    BUCKETED,
    OUTSIDE_ROLLOUT,
    NOT_TARGETED,
    NOT_RUNNING,
    DEFAULT
}
