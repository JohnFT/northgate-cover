package com.northgate.simple.bean.model;

/** Optional policy search filters; null means "any". */
public record PolicyFilter(String status, String policyNumber, String businessName) {
}
