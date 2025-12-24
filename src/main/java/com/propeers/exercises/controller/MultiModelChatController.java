package com.propeers.exercises.controller;

import java.util.HashMap;
import java.util.Map;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.propeers.exercises.model.JobEntry;

@RestController
@RequestMapping("/api/v1")
public class MultiModelChatController {

    private final ChatClient openaiChatClient;
    private final ChatClient ollamaChatClient;

    public MultiModelChatController(@Qualifier("openaiChatClient") ChatClient openaiChatClient,
            @Qualifier("ollamaChatClient") ChatClient ollamaChatClient) {
        this.openaiChatClient = openaiChatClient;
        this.ollamaChatClient = ollamaChatClient;
    }

    @GetMapping("openai/chat")
    public String openAichat(@RequestParam("message") String message) {
        return openaiChatClient.prompt(message).call().content();
    }

    @GetMapping("ollama/chat")
    public String ollamaChat(@RequestParam("message") String message) {
        return ollamaChatClient.prompt(message).call().content();
    }

    @GetMapping("chat")
    public String chat(@RequestParam("message") String message) {
        // Count the number of words in the message
        int wordCount = message.trim().split("\\s+").length;

        // Route to Ollama if less than 10 words, otherwise use OpenAI
        if (wordCount < 10) {
            System.out.println("Routing to Ollama");
            return ollamaChatClient.prompt(message).call().content();
        } else {
            System.out.println("Routing to OpenAI");
            return openaiChatClient.prompt(message).call().content();
        }
    }

    @GetMapping("job/parse/ollama")
    public JobEntry parseJobWithOllama(@RequestParam("jobDescription") String jobDescription) {
        BeanOutputConverter<JobEntry> converter = new BeanOutputConverter<>(JobEntry.class);
        String format = converter.getFormat();

        String prompt = """
                Extract the following information from this job description and return it in the specified format:
                - Job title
                - Technology stack (as a list)
                - Minimum years of experience (as a number)

                Job Description: %s

                %s
                """.formatted(jobDescription, format);

        String response = ollamaChatClient.prompt(prompt).call().content();
        return converter.convert(response);
    }

    @GetMapping("job/parse/openai")
    public JobEntry parseJobWithOpenAI(@RequestParam("jobDescription") String jobDescription) {
        String prompt = """
                Extract the following information from this job description:
                - Job title
                - Technology stack (as a list)
                - Minimum years of experience (as a number)

                Job Description: %s
                """.formatted(jobDescription);

        return openaiChatClient.prompt(prompt)
                .call()
                .entity(JobEntry.class);
    }

    @GetMapping("job/parse/compare")
    public Map<String, Object> compareJobParsing(@RequestParam("jobDescription") String jobDescription) {
        Map<String, Object> result = new HashMap<>();

        try {
            JobEntry ollamaResult = parseJobWithOllama(jobDescription);
            result.put("ollama", Map.of(
                    "success", true,
                    "data", ollamaResult));
        } catch (Exception e) {
            result.put("ollama", Map.of(
                    "success", false,
                    "error", e.getMessage()));
        }

        try {
            JobEntry openaiResult = parseJobWithOpenAI(jobDescription);
            result.put("openai", Map.of(
                    "success", true,
                    "data", openaiResult));
        } catch (Exception e) {
            result.put("openai", Map.of(
                    "success", false,
                    "error", e.getMessage()));
        }

        return result;
    }

    @GetMapping("code/generate-validated")
    public Map<String, Object> generateValidatedCode(@RequestParam("request") String codeRequest) {
        Map<String, Object> response = new HashMap<>();

        // Step 1: Model A (OpenAI) generates code based on user request
        System.out.println("Step 1: Generating code with OpenAI...");
        String generationPrompt = """
                Generate a code snippet based on the following request.
                Only return the code, no explanations.

                Request: %s
                """.formatted(codeRequest);

        String generatedCode;
        try {
            generatedCode = openaiChatClient.prompt(generationPrompt).call().content();
            response.put("generatedCode", generatedCode);
            System.out.println("Code generated successfully");
        } catch (Exception e) {
            response.put("error", "Failed to generate code: " + e.getMessage());
            response.put("approved", false);
            return response;
        }

        // Step 2: Model B (Ollama) validates the code for security vulnerabilities
        System.out.println("Step 2: Validating code with Ollama...");
        String validationPrompt = """
                Does this code contain any obvious security vulnerabilities?
                Answer ONLY with YES or NO. Nothing else.

                Code:
                %s
                """.formatted(generatedCode);

        String validationResponse;
        try {
            validationResponse = ollamaChatClient.prompt(validationPrompt).call().content().trim().toUpperCase();
            response.put("validationResponse", validationResponse);
            System.out.println("Validation response: " + validationResponse);
        } catch (Exception e) {
            response.put("error", "Failed to validate code: " + e.getMessage());
            response.put("approved", false);
            return response;
        }

        // Step 3: Only return the code if Model B says "NO"
        boolean isApproved = validationResponse.contains("NO") && !validationResponse.contains("YES");
        response.put("approved", isApproved);

        if (isApproved) {
            response.put("message", "Code passed security validation");
            response.put("code", generatedCode);
        } else {
            response.put("message", "Code failed security validation - potential vulnerabilities detected");
            response.put("code", null);
            response.put("reason", "Security validation failed");
        }

        return response;
    }

    @GetMapping("code/generate")
    public Map<String, Object> generateCodeOnly(@RequestParam("request") String codeRequest) {
        Map<String, Object> response = new HashMap<>();

        String generationPrompt = """
                Generate a code snippet based on the following request.
                Only return the code, no explanations.

                Request: %s
                """.formatted(codeRequest);

        try {
            String generatedCode = openaiChatClient.prompt(generationPrompt).call().content();
            response.put("code", generatedCode);
            response.put("validated", false);
            response.put("message", "Code generated without validation");
        } catch (Exception e) {
            response.put("error", "Failed to generate code: " + e.getMessage());
        }

        return response;
    }

    @GetMapping("code/validate")
    public Map<String, Object> validateCodeOnly(@RequestParam("code") String code) {
        Map<String, Object> response = new HashMap<>();

        String validationPrompt = """
                Does this code contain any obvious security vulnerabilities?
                Answer ONLY with YES or NO. Nothing else.

                Code:
                %s
                """.formatted(code);

        try {
            String validationResponse = ollamaChatClient.prompt(validationPrompt).call().content().trim().toUpperCase();
            boolean hasVulnerabilities = validationResponse.contains("YES") || !validationResponse.contains("NO");

            response.put("validationResponse", validationResponse);
            response.put("hasVulnerabilities", hasVulnerabilities);
            response.put("safe", !hasVulnerabilities);
        } catch (Exception e) {
            response.put("error", "Failed to validate code: " + e.getMessage());
        }

        return response;
    }
}
