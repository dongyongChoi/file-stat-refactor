package com.toyproject.filestatrefactor.stat.application;

import com.toyproject.filestatrefactor.stat.infrastructure.persistence.UserFileStatRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class FileStatMergeServiceTest {

    // 2026-12-12 03:00 KST
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-11T18:00:00Z"), ZoneId.of("Asia/Seoul"));
    static final LocalDate TODAY = LocalDate.of(2026, 12, 12);

    @Mock
    UserFileStatRepository userFileStatRepository;

    FileStatMergeService service;

    @BeforeEach
    void setUp() {
        service = new FileStatMergeService(userFileStatRepository, CLOCK);
    }

    @Test
    @DisplayName("새벽 배치는 전날까지의 delta 를 MERGE 한다")
    void mergeUntilYesterday() {
        given(userFileStatRepository.mergeDeltasUntil(TODAY.minusDays(1), LocalDateTime.now(CLOCK))).willReturn(3);

        assertThat(service.mergeUntilYesterday()).isEqualTo(3);
    }

    @Test
    @DisplayName("오늘 이후 날짜까지 MERGE 하려 하면 거부한다 (쌓이는 중인 오늘 delta 가 누락되므로)")
    void rejectToday() {
        assertThatThrownBy(() -> service.mergeUntil(TODAY)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.mergeUntil(TODAY.plusDays(1))).isInstanceOf(IllegalArgumentException.class);

        then(userFileStatRepository).should(never()).mergeDeltasUntil(any(), any());
    }
}
