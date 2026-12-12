package com.toyproject.filestatrefactor.global.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * delta 날짜와 배치 날짜 경계가 서버 OS 시간대에 흔들리지 않도록 시간대를 명시한다.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock(@Value("${app.stat.zone}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
