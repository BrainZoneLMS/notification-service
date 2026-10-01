package com.lms.notification;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;

/**
 * Entry point của Notification Service trong hệ sinh thái LMS.
 * Quét đồng thời các thành phần thuộc com.lms.notification và thư viện dùng chung com.lms.common.
 */
@SpringBootApplication(scanBasePackages = {"com.lms.notification", "com.lms.common"})
@EnableScheduling
@EnableAsync
public class NotificationServiceApplication {

    public static void main(String[] args) {
        loadDotEnvIfPresent();
        SpringApplication.run(NotificationServiceApplication.class, args);
    }

    /**
     * Tự động nạp các biến từ tệp .env tại thư mục gốc vào System Properties nếu chưa có.
     * Giúp ứng dụng chạy liền mạch khi ấn Run trong VS Code, IntelliJ hoặc lệnh mvn spring-boot:run.
     */
    private static void loadDotEnvIfPresent() {
        File envFile = new File(".env");
        if (!envFile.exists() || !envFile.isFile()) {
            return;
        }

        try (BufferedReader reader = new BufferedReader(new FileReader(envFile))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#") || !line.contains("=")) {
                    continue;
                }
                int eqIdx = line.indexOf('=');
                String key = line.substring(0, eqIdx).trim();
                String value = line.substring(eqIdx + 1).trim();

                // Loại bỏ dấu ngoặc kép hoặc đơn nếu có
                if ((value.startsWith("\"") && value.endsWith("\"")) || (value.startsWith("'") && value.endsWith("'"))) {
                    value = value.substring(1, value.length() - 1);
                }

                if (System.getProperty(key) == null && System.getenv(key) == null) {
                    System.setProperty(key, value);
                }
            }
        } catch (Exception ignored) {
            // Bỏ qua lỗi nếu không đọc được .env để Spring Boot fallback về application.yml
        }
    }
}
