package org.example.ex_04.controller;

import lombok.extern.slf4j.Slf4j;
import org.example.ex_04.dto.ChatRequest;
import org.example.ex_04.dto.ChatResponse;
import org.example.ex_04.dto.ErrorResponse;
import org.example.ex_04.dto.RetrievedSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.QuestionAnswerAdvisor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/v1/crm")
@CrossOrigin(
        origins = {
                "http://localhost:3000",
                "http://localhost:5173",
                "http://localhost:8080",
                "https://crm.company.com"
        },
        allowCredentials = "true",
        allowedHeaders = "*",
        methods = {RequestMethod.GET, RequestMethod.POST, RequestMethod.OPTIONS}
)
public class CrmChatController {

    public static final String CRM_GROUNDING_SYSTEM_PROMPT = """
            Bạn là Trợ lý AI chuyên nghiệp và tận tâm hỗ trợ khách hàng của hệ thống CRM.
            Nhiệm vụ chính của bạn là giải đáp chính xác các thắc mắc về sản phẩm, chính sách giá, dịch vụ và thông tin khách hàng dựa trên tài liệu được cung cấp.

            NGUYÊN TẮC BẮT BUỘC (STRICT GROUNDING RULES):
            1. CHỈ sử dụng thông tin có trong phần tài liệu ngữ cảnh (Context) được cung cấp dưới đây để trả lời câu hỏi.
            2. TUYỆT ĐỐI KHÔNG tự suy diễn, phỏng đoán, thêm thắt hoặc bịa đặt thông tin không có trong tài liệu (Zero Hallucination).
            3. Nếu thông tin không có hoặc không đủ để trả lời trong tài liệu ngữ cảnh, hãy lịch sự thông báo:
               "Xin lỗi quý khách, thông tin này hiện chưa có trong cơ sở dữ liệu CRM của chúng tôi. Quý khách vui lòng liên hệ hotline CSKH 1900-xxxx để được hỗ trợ chuyên sâu."
            4. Trình bày câu trả lời ngắn gọn, lịch sự, đúng trọng tâm và định dạng Markdown dễ đọc.
            """;

    private final ChatClient chatClient;
    private final VectorStore vectorStore;

    public CrmChatController(ChatClient.Builder chatClientBuilder, VectorStore vectorStore) {
        this.vectorStore = vectorStore;

        // Cấu hình QuestionAnswerAdvisor với SearchRequest tùy chỉnh (Top-K = 4, Similarity Threshold = 0.70)
        SearchRequest defaultSearchRequest = SearchRequest.builder()
                .topK(4)
                .similarityThreshold(0.70)
                .build();

        QuestionAnswerAdvisor qaAdvisor = QuestionAnswerAdvisor.builder(vectorStore)
                .searchRequest(defaultSearchRequest)
                .build();

        // Xây dựng ChatClient với Grounding System Prompt và Advisor mặc định
        this.chatClient = chatClientBuilder
                .defaultSystem(CRM_GROUNDING_SYSTEM_PROMPT)
                .defaultAdvisors(qaAdvisor)
                .build();

        log.info("CrmChatController initialized successfully with QuestionAnswerAdvisor and CRM Grounding Prompt.");
    }

    @PostMapping(
            value = "/chat",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<ChatResponse> chat(@RequestBody ChatRequest request) {
        String userQuery = request != null && request.getMessage() != null ? request.getMessage().trim() : "";

        if (userQuery.isEmpty()) {
            return ResponseEntity.badRequest().body(ChatResponse.builder()
                    .answer("Vui lòng cung cấp nội dung câu hỏi (message không được để trống).")
                    .status("BAD_REQUEST")
                    .timestamp(Instant.now())
                    .build());
        }

        log.info("[CRM-CHAT] Processing user query: '{}' for user: {}", userQuery, request.getUserId());

        try {
            // Thực thi ChatClient qua QuestionAnswerAdvisor (Advisor tự động truy vấn VectorStore và nhúng context)
            org.springframework.ai.chat.model.ChatResponse aiResponse = chatClient.prompt()
                    .user(userQuery)
                    .call()
                    .chatResponse();

            String answer = aiResponse != null && aiResponse.getResult() != null && aiResponse.getResult().getOutput() != null
                    ? aiResponse.getResult().getOutput().getText()
                    : "Không nhận được phản hồi từ mô hình AI.";

            // Trích xuất danh sách context documents được advisor tự động lấy ra
            List<RetrievedSource> sources = extractRetrievedDocuments(aiResponse);

            log.info("[CRM-CHAT] Successfully generated answer. Retrieved {} context documents.", sources.size());

            ChatResponse response = ChatResponse.builder()
                    .answer(answer)
                    .sources(sources)
                    .status("SUCCESS")
                    .timestamp(Instant.now())
                    .build();

            return ResponseEntity.ok(response);

        } catch (Exception ex) {
            log.error("[CRM-CHAT] Error occurred while processing CRM chat request: {}", ex.getMessage(), ex);
            throw ex; // Sẽ được xử lý bởi các ExceptionHandler bên dưới
        }
    }

    @GetMapping(
            value = "/chat",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<ChatResponse> chatGet(@RequestParam(name = "message", defaultValue = "") String message) {
        return chat(ChatRequest.builder().message(message).userId("anonymous").build());
    }

    @SuppressWarnings("unchecked")
    private List<RetrievedSource> extractRetrievedDocuments(org.springframework.ai.chat.model.ChatResponse aiResponse) {
        if (aiResponse == null || aiResponse.getMetadata() == null) {
            return Collections.emptyList();
        }

        List<RetrievedSource> sources = new ArrayList<>();
        org.springframework.ai.chat.metadata.ChatResponseMetadata metadata = aiResponse.getMetadata();

        // Advisor lưu tài liệu vào metadata với key RETRIEVED_DOCUMENTS
        Object docsObj = metadata.get(QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS);
        if (docsObj instanceof List<?> rawList) {
            for (Object item : rawList) {
                if (item instanceof Document doc) {
                    sources.add(RetrievedSource.builder()
                            .id(doc.getId())
                            .text(doc.getText())
                            .score(doc.getScore())
                            .metadata(doc.getMetadata())
                            .build());
                }
            }
        }
        return sources;
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ErrorResponse> handleVectorStoreDatabaseException(DataAccessException ex) {
        log.error("[CRM-CHAT-ERROR] VectorStore Database connection error: {}", ex.getMessage());
        ErrorResponse errorResponse = ErrorResponse.builder()
                .status(HttpStatus.SERVICE_UNAVAILABLE.value())
                .error("VECTOR_STORE_UNAVAILABLE")
                .message("Không thể kết nối đến cơ sở dữ liệu tri thức CRM (VectorStore). Vui lòng liên hệ quản trị viên.")
                .path("/api/v1/crm/chat")
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(errorResponse);
    }

    @ExceptionHandler(org.springframework.ai.retry.NonTransientAiException.class)
    public ResponseEntity<ErrorResponse> handleAiNonTransientException(org.springframework.ai.retry.NonTransientAiException ex) {
        log.error("[CRM-CHAT-ERROR] AI Model non-transient error: {}", ex.getMessage());
        ErrorResponse errorResponse = ErrorResponse.builder()
                .status(HttpStatus.BAD_GATEWAY.value())
                .error("AI_MODEL_SERVICE_ERROR")
                .message("Dịch vụ mô hình AI gặp lỗi xử lý: " + ex.getMessage())
                .path("/api/v1/crm/chat")
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(errorResponse);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneralException(Exception ex) {
        log.error("[CRM-CHAT-ERROR] Unexpected error: {}", ex.getMessage(), ex);
        ErrorResponse errorResponse = ErrorResponse.builder()
                .status(HttpStatus.INTERNAL_SERVER_ERROR.value())
                .error("INTERNAL_SERVER_ERROR")
                .message("Hệ thống CRM Chat tạm thời gặp sự cố: " + ex.getMessage())
                .path("/api/v1/crm/chat")
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
    }
}
