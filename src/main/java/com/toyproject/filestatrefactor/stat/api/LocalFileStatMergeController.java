package com.toyproject.filestatrefactor.stat.api;

import com.toyproject.filestatrefactor.stat.application.FileStatMergeService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;

/**
 * 로컬 검증용: 새벽 배치를 기다리지 않고 MERGE 를 실행한다. local 프로필에서만 노출된다.
 */
@Profile("local")
@RestController
@RequiredArgsConstructor
public class LocalFileStatMergeController {

    private final FileStatMergeService fileStatMergeService;

    /**
     * @param until 생략하면 전날까지. 오늘 이후 날짜는 거부된다.
     */
    @PostMapping("/internal/file-stats/merge")
    public Map<String, Object> merge(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate until) {
        int mergedUsers = until == null
                ? fileStatMergeService.mergeUntilYesterday()
                : fileStatMergeService.mergeUntil(until);
        return Map.of("mergedUsers", mergedUsers);
    }
}
