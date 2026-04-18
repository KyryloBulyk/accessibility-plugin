package com.github.optimusgang.accessibility.dto;

public record HTMLReport(String htmlValue, Integer inapplicableCount, Integer incompleteCount, Integer violations) {
}
