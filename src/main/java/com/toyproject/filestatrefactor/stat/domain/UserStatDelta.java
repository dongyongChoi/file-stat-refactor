package com.toyproject.filestatrefactor.stat.domain;

/**
 * 한 사용자에게 적용할 통계 증감값.
 */
public record UserStatDelta(Long userId, StatDelta delta) {
}
