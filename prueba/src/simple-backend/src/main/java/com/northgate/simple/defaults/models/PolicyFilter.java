package com.northgate.simple.defaults.models;

/** Optional policy search filters; null means "any". */
public record PolicyFilter(String status, String policyNumber, String businessName) {
}
