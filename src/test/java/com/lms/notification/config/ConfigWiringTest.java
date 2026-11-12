package com.lms.notification.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.templateresolver.StringTemplateResolver;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class ConfigWiringTest {

    @Test
    @DisplayName("RabbitMQConfig sử dụng ObjectMapper được inject thay vì tạo ObjectMapper mặc định tách biệt")
    void rabbitMqConfig_UsesInjectedObjectMapper() {
        ObjectMapper customMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        RabbitMQConfig config = new RabbitMQConfig();

        MessageConverter converter = config.jsonMessageConverter(customMapper);
        Instant now = Instant.parse("2026-11-12T07:00:00Z");
        Message message = converter.toMessage(Map.of("occurredAt", now), new MessageProperties());

        @SuppressWarnings("unchecked")
        Map<String, Object> decoded = (Map<String, Object>) converter.fromMessage(message);
        assertThat(decoded).containsKey("occurredAt");
        assertThat(decoded.get("occurredAt")).isInstanceOfAny(Number.class, String.class);
    }

    @Test
    @DisplayName("ThymeleafConfig bật cache mặc định ở production và cho phép tắt qua spring.thymeleaf.cache")
    void thymeleafConfig_RespectsCacheConfiguration() {
        ThymeleafConfig defaultConfig = new ThymeleafConfig();
        SpringTemplateEngine defaultEngine = (SpringTemplateEngine) defaultConfig.emailTemplateEngine();
        assertThat(defaultEngine.getTemplateResolvers())
                .allSatisfy(resolver -> {
                    if (resolver instanceof ClassLoaderTemplateResolver htmlResolver) {
                        assertThat(htmlResolver.isCacheable()).isTrue();
                    } else if (resolver instanceof StringTemplateResolver strResolver) {
                        assertThat(strResolver.isCacheable()).isTrue();
                    }
                });

        ThymeleafConfig devConfig = new ThymeleafConfig();
        ReflectionTestUtils.setField(devConfig, "templateCacheEnabled", false);
        SpringTemplateEngine devEngine = (SpringTemplateEngine) devConfig.emailTemplateEngine();
        assertThat(devEngine.getTemplateResolvers())
                .allSatisfy(resolver -> {
                    if (resolver instanceof ClassLoaderTemplateResolver htmlResolver) {
                        assertThat(htmlResolver.isCacheable()).isFalse();
                    } else if (resolver instanceof StringTemplateResolver strResolver) {
                        assertThat(strResolver.isCacheable()).isFalse();
                    }
                });
    }

    @Test
    @DisplayName("RedisConfig khởi tạo StringRedisTemplate với StringRedisSerializer khớp NotificationServiceImpl")
    void redisConfig_CreatesStringRedisTemplate() {
        RedisConnectionFactory connectionFactory = mock(RedisConnectionFactory.class);
        RedisConfig redisConfig = new RedisConfig();

        StringRedisTemplate template = redisConfig.stringRedisTemplate(connectionFactory);

        assertThat(template.getConnectionFactory()).isSameAs(connectionFactory);
        assertThat(template.getKeySerializer()).isInstanceOf(StringRedisSerializer.class);
        assertThat(template.getValueSerializer()).isInstanceOf(StringRedisSerializer.class);
    }
}
