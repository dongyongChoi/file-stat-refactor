package com.toyproject.filestatrefactor.stat.api;

import com.toyproject.filestatrefactor.stat.application.UserFileStatService;
import com.toyproject.filestatrefactor.stat.application.response.UserFileStatResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 대시보드 통계 조회. 통계를 생성하지 않고 CDC 로 갱신된 마지막 결과만 읽는다.
 */
@RestController
@RequiredArgsConstructor
public class UserFileStatController {

    private final UserFileStatService userFileStatService;

    @GetMapping("/users/{userId}/file-stats")
    public UserFileStatResponse get(@PathVariable Long userId) {
        return userFileStatService.get(userId);
    }
}
