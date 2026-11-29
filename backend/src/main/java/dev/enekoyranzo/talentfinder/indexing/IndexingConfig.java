package dev.enekoyranzo.talentfinder.indexing;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@EnableConfigurationProperties({EmbeddingProperties.class, IndexingProperties.class, IndexingWorkerProperties.class})
public class IndexingConfig {
}