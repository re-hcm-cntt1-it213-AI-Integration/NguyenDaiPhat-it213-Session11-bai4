package com.example.promptregistry;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.util.HashMap;
import java.util.Map;

@SpringBootApplication
public class DemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(DemoApplication.class, args);
    }

    @Bean
    public CommandLineRunner runDemo(PromptRegistryService promptRegistryService) {
        return args -> {
            System.out.println("\n=== BẮT ĐẦU CHẠY THỬ NGHIỆM PROMPT REGISTRY ===");

            Map<String, Object> variables = new HashMap<>();
            variables.put("user_name", "Nguyễn Văn A");
            variables.put("current_balance", "1,500,000");
            variables.put("bank_policy", "KH-2024-V1");

            System.out.println("\n--- LƯỢT GỌI THỨ 1 (Kỳ vọng Fetch từ Langfuse hoặc Fallback nếu Offline) ---");
            String prompt1 = promptRegistryService.getPrompt("banking_transfer_prompt", variables);
            System.out.println("Kết quả Prompt 1:\n" + prompt1);

            System.out.println("\n--- LƯỢT GỌI THỨ 2 (Kỳ vọng lấy từ Local Cache ngay lập tức) ---");
            String prompt2 = promptRegistryService.getPrompt("banking_transfer_prompt", variables);
            System.out.println("Kết quả Prompt 2:\n" + prompt2);
        };
    }
}