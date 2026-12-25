package com.sprintmind.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.allocation")
public class AllocationProperties {
    private double skillWeight = 0.40;
    private double capacityWeight = 0.30;
    private double experienceWeight = 0.20;
    private double balanceWeight = 0.10;
    private boolean allowSkillMismatch = false;

    public double getSkillWeight() { return skillWeight; }
    public void setSkillWeight(double skillWeight) { this.skillWeight = skillWeight; }
    public double getCapacityWeight() { return capacityWeight; }
    public void setCapacityWeight(double capacityWeight) { this.capacityWeight = capacityWeight; }
    public double getExperienceWeight() { return experienceWeight; }
    public void setExperienceWeight(double experienceWeight) { this.experienceWeight = experienceWeight; }
    public double getBalanceWeight() { return balanceWeight; }
    public void setBalanceWeight(double balanceWeight) { this.balanceWeight = balanceWeight; }
    public boolean isAllowSkillMismatch() { return allowSkillMismatch; }
    public void setAllowSkillMismatch(boolean allowSkillMismatch) { this.allowSkillMismatch = allowSkillMismatch; }
}
