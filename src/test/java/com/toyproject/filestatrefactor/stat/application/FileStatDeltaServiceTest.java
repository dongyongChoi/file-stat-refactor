package com.toyproject.filestatrefactor.stat.application;

import com.toyproject.filestatrefactor.stat.domain.FileStatDelta;
import com.toyproject.filestatrefactor.stat.domain.StatDelta;
import com.toyproject.filestatrefactor.stat.domain.UserStatDelta;
import com.toyproject.filestatrefactor.stat.infrastructure.persistence.FileStatDeltaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class FileStatDeltaServiceTest {

    // 2026-12-12 00:30 KST (UTC 로는 전날 15:30)
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-11T15:30:00Z"), ZoneId.of("Asia/Seoul"));

    @Mock
    FileStatDeltaRepository fileStatDeltaRepository;

    FileStatDeltaService service;

    @BeforeEach
    void setUp() {
        service = new FileStatDeltaService(fileStatDeltaRepository, CLOCK);
    }

    @Test
    @DisplayName("delta 를 저장하고, delta_date 는 저장 시각의 (KST) 날짜로 정한다")
    void record() {
        UserStatDelta delta = new UserStatDelta(1L, new StatDelta(-1, -100, 1, 100));
        given(fileStatDeltaRepository.existsByEventKeyAndUserId("t-0-1", 1L)).willReturn(false);

        service.record("t-0-1", List.of(delta));

        ArgumentCaptor<FileStatDelta> captor = ArgumentCaptor.forClass(FileStatDelta.class);
        then(fileStatDeltaRepository).should().save(captor.capture());
        FileStatDelta saved = captor.getValue();
        assertThat(saved.getEventKey()).isEqualTo("t-0-1");
        assertThat(saved.getUserId()).isEqualTo(1L);
        assertThat(saved.getActiveCountDelta()).isEqualTo(-1);
        assertThat(saved.getActiveSizeDelta()).isEqualTo(-100);
        assertThat(saved.getTrashedCountDelta()).isEqualTo(1);
        assertThat(saved.getTrashedSizeDelta()).isEqualTo(100);
        assertThat(saved.getDeltaDate()).isEqualTo(LocalDate.of(2026, 12, 12));
    }

    @Test
    @DisplayName("이미 기록된 (이벤트, 사용자) delta 는 다시 저장하지 않는다")
    void skipDuplicate() {
        given(fileStatDeltaRepository.existsByEventKeyAndUserId("t-0-1", 1L)).willReturn(true);

        service.record("t-0-1", List.of(new UserStatDelta(1L, new StatDelta(1, 100, 0, 0))));

        then(fileStatDeltaRepository).should(never()).save(any());
    }
}
