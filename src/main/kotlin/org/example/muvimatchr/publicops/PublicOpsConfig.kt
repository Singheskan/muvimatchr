package org.example.muvimatchr.publicops

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling
import java.time.Clock

@Configuration
@EnableScheduling
class PublicOpsConfig {
    @Bean
    fun clock(): Clock = Clock.systemUTC()
}
