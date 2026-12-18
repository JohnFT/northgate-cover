package com.northgate.simple.policy.common.model;

/** Optional policy search filters; null means "any". */
public record PolicyFilter(String status, String policyNumber, String businessName) {
}
