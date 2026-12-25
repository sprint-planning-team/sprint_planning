package com.sprintmind.dto;

/**
 * Configurable weighted allocation scoring factors.
 * Weights are automatically normalized to sum to 1.0 during scoring.
 */
public record AllocationWeights(
        double skillWeight,
        double capacityWeight,
        double experienceWeight,
        double balanceWeight,
        boolean allowSkillMismatch
) {
    public static AllocationWeights defaults() {
        return new AllocationWeights(0.40, 0.30, 0.20, 0.10, false);
    }

    public AllocationWeights normalized() {
        double sum = Math.max(0.0, skillWeight) + Math.max(0.0, capacityWeight)
                + Math.max(0.0, experienceWeight) + Math.max(0.0, balanceWeight);
        if (sum <= 0.0001) {
            return defaults();
        }
        return new AllocationWeights(
                Math.round((Math.max(0.0, skillWeight) / sum) * 10000.0) / 10000.0,
                Math.round((Math.max(0.0, capacityWeight) / sum) * 10000.0) / 10000.0,
                Math.round((Math.max(0.0, experienceWeight) / sum) * 10000.0) / 10000.0,
                Math.round((Math.max(0.0, balanceWeight) / sum) * 10000.0) / 10000.0,
                allowSkillMismatch
        );
    }
}
