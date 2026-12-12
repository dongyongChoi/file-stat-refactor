package com.toyproject.filestatrefactor.stat.application;

import com.toyproject.filestatrefactor.stat.application.response.UserFileStatResponse;
import com.toyproject.filestatrefactor.stat.infrastructure.persistence.UserFileStatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserFileStatService {

    private final UserFileStatRepository userFileStatRepository;

    /**
     * 실시간 통계 = 기준 통계 + 아직 MERGE 되지 않은 delta 합계.
     */
    public UserFileStatResponse get(Long userId) {
        return UserFileStatResponse.of(userId, userFileStatRepository.findRealtimeStat(userId));
    }
}
