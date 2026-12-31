package com.helphub.java.model;

import com.google.gson.annotations.SerializedName;

import java.io.Serializable;
import java.util.List;

public class SafetyTip implements Serializable {
    @SerializedName("id")
    public String id;

    @SerializedName("emergency_type")
    public String emergencyType;

    @SerializedName("title_en")
    public String titleEn;

    @SerializedName("title_bn")
    public String titleBn;

    @SerializedName("summary_en")
    public String summaryEn;

    @SerializedName("summary_bn")
    public String summaryBn;

    @SerializedName("steps_en")
    public List<String> stepsEn;

    @SerializedName("steps_bn")
    public List<String> stepsBn;

    @SerializedName("do_not_en")
    public List<String> doNotEn;

    @SerializedName("do_not_bn")
    public List<String> doNotBn;

    @SerializedName("priority")
    public int priority;

    public String getTitle(boolean bangla) {
        return (bangla && titleBn != null && !titleBn.isEmpty()) ? titleBn : (titleEn != null ? titleEn : "");
    }

    public String getSummary(boolean bangla) {
        return (bangla && summaryBn != null && !summaryBn.isEmpty()) ? summaryBn : (summaryEn != null ? summaryEn : "");
    }

    public List<String> getSteps(boolean bangla) {
        return (bangla && stepsBn != null && !stepsBn.isEmpty()) ? stepsBn : stepsEn;
    }
}
