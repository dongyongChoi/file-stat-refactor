package com.toyproject.filestatrefactor.file.infrastructure.messaging;

import com.toyproject.filestatrefactor.file.infrastructure.persistence.FileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * CDC 이벤트가 어떤 사용자의 통계에 영향을 주는지 찾는다.
 *
 * <ul>
 *   <li>FILES: 행에 USER_ID 가 있으므로 그대로 사용한다. 소유자가 바뀐 update 라면 이전/이후 사용자 모두 갱신한다.</li>
 *   <li>FILE_HIST: USER_ID 가 없으므로 FILE_ID 로 FILES 를 조회해 소유자를 찾는다.</li>
 *   <li>FOLDER: 파일 통계 값에 영향이 없으므로 무시한다.</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FileChangeUserResolver {

    static final String USER_ID = "USER_ID";
    static final String FILE_ID = "FILE_ID";

    private final DebeziumTopicProperties topicProperties;
    private final FileRepository fileRepository;

    public Set<Long> resolve(String topic, DebeziumChangeEvent event) {
        DebeziumTopicProperties.Topics topics = topicProperties.topics();
        Set<Long> userIds = new LinkedHashSet<>();

        if (topics.files().equals(topic)) {
            event.beforeLong(USER_ID).ifPresent(userIds::add);
            event.afterLong(USER_ID).ifPresent(userIds::add);
        } else if (topics.fileHist().equals(topic)) {
            Optional<Long> fileId = event.currentLong(FILE_ID);
            fileId.flatMap(fileRepository::findUserIdById).ifPresentOrElse(
                    userIds::add,
                    () -> log.warn("FILE_HIST 이벤트의 파일 소유자를 찾을 수 없습니다. fileId={}", fileId.orElse(null))
            );
        }
        return userIds;
    }
}
