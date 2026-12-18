package br.com.gabriellucas.tcc.rag.config;

import br.com.gabriellucas.tcc.rag.localmodel.LocalModelService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class LocalModelsConfiguration {
    @Bean(destroyMethod = "close")
    LocalModelService localModels(RagProperties properties) {
        return new LocalModelService(properties.localModels());
    }
}
