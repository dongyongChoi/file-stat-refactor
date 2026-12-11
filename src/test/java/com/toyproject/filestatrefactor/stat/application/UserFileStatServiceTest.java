package com.toyproject.filestatrefactor.stat.application;

import com.toyproject.filestatrefactor.stat.domain.FileStatSummary;
import com.toyproject.filestatrefactor.stat.domain.UserFileStat;
import com.toyproject.filestatrefactor.stat.infrastructure.persistence.UserFileStatRepository;
import com.toyproject.filestatrefactor.stat.infrastructure.persistence.UserFileStatRepository.FileStatusAggregate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class UserFileStatServiceTest {

    static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-12T00:00:00Z"), ZONE);

    @Mock
    UserFileStatRepository userFileStatRepository;

    UserFileStatService service;

    @BeforeEach
    void setUp() {
        service = new UserFileStatService(userFileStatRepository, CLOCK);
    }

    @Test
    @DisplayName("통계가 없던 사용자는 원장 집계 결과로 새 통계 행을 만든다")
    void createWhenAbsent() {
        given(userFileStatRepository.aggregateByUserId(1L)).willReturn(List.of(
                aggregate("ACTIVE", 3L, 3000L),
                aggregate("TRASHED", 1L, 500L)
        ));
        given(userFileStatRepository.findByUserId(1L)).willReturn(Optional.empty());

        service.refresh(1L);

        ArgumentCaptor<UserFileStat> captor = ArgumentCaptor.forClass(UserFileStat.class);
        then(userFileStatRepository).should().save(captor.capture());
        UserFileStat saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(1L);
        assertThat(saved.getActiveFileCount()).isEqualTo(3L);
        assertThat(saved.getActiveFileSize()).isEqualTo(3000L);
        assertThat(saved.getTrashedFileCount()).isEqualTo(1L);
        assertThat(saved.getTrashedFileSize()).isEqualTo(500L);
        assertThat(saved.getRefreshedAt()).isEqualTo(LocalDateTime.now(CLOCK));
    }

    @Test
    @DisplayName("기존 통계는 누적하지 않고 집계 결과로 덮어쓴다 (같은 이벤트를 다시 받아도 결과가 같다)")
    void overwriteExisting() {
        UserFileStat existing = UserFileStat.empty(1L);
        existing.refresh(new FileStatSummary(10, 10_000, 5, 5_000), LocalDateTime.now(CLOCK).minusDays(1));
        given(userFileStatRepository.findByUserId(1L)).willReturn(Optional.of(existing));
        given(userFileStatRepository.aggregateByUserId(1L)).willReturn(List.of(aggregate("ACTIVE", 2L, null)));

        service.refresh(1L);
        service.refresh(1L);

        assertThat(existing.getActiveFileCount()).isEqualTo(2L);
        assertThat(existing.getActiveFileSize()).isZero();
        assertThat(existing.getTrashedFileCount()).isZero();
        assertThat(existing.getTrashedFileSize()).isZero();
    }

    @Test
    @DisplayName("한 번도 집계되지 않은 사용자를 조회하면 generated=false 로 응답한다")
    void getNotGenerated() {
        given(userFileStatRepository.findByUserId(7L)).willReturn(Optional.empty());

        assertThat(service.get(7L).generated()).isFalse();
    }

    private static FileStatusAggregate aggregate(String status, Long count, Long size) {
        return new FileStatusAggregate() {
            public String getFileStatus() { return status; }
            public Long getFileCount() { return count; }
            public Long getFileSize() { return size; }
        };
    }
}
