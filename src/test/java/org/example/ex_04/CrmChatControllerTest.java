package org.example.ex_04;

import org.example.ex_04.controller.CrmChatController;
import org.example.ex_04.dto.ChatRequest;
import org.example.ex_04.dto.ChatResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CrmChatControllerTest {

    @Mock
    private ChatClient.Builder chatClientBuilder;

    @Mock
    private ChatClient chatClient;

    @Mock
    private ChatClient.ChatClientRequestSpec requestSpec;

    @Mock
    private ChatClient.CallResponseSpec callResponseSpec;

    @Mock
    private VectorStore vectorStore;

    private CrmChatController controller;

    @BeforeEach
    void setUp() {
        when(chatClientBuilder.defaultSystem(anyString())).thenReturn(chatClientBuilder);
        when(chatClientBuilder.defaultAdvisors(any(Advisor[].class))).thenReturn(chatClientBuilder);
        when(chatClientBuilder.build()).thenReturn(chatClient);

        controller = new CrmChatController(chatClientBuilder, vectorStore);
    }

    @Test
    @DisplayName("Test chat API thành công khi truy vấn thông tin chính sách bảo hành CRM")
    void testChatSuccess() {
        // Given
        ChatRequest request = ChatRequest.builder()
                .message("Chính sách bảo hành sản phẩm điện tử CRM như thế nào?")
                .userId("customer_123")
                .conversationId("conv_999")
                .build();

        AssistantMessage assistantMessage = new AssistantMessage("Theo chính sách CRM, thiết bị điện tử được bảo hành 12 tháng chính hãng 1 đổi 1 trong 30 ngày đầu.");
        Generation generation = new Generation(assistantMessage);
        org.springframework.ai.chat.model.ChatResponse mockAiResponse = new org.springframework.ai.chat.model.ChatResponse(List.of(generation));

        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.chatResponse()).thenReturn(mockAiResponse);

        // When
        ResponseEntity<ChatResponse> responseEntity = controller.chat(request);

        // Then
        assertNotNull(responseEntity);
        assertEquals(HttpStatus.OK, responseEntity.getStatusCode());
        assertNotNull(responseEntity.getBody());
        assertTrue(responseEntity.getBody().getAnswer().contains("12 tháng"));
        assertEquals("SUCCESS", responseEntity.getBody().getStatus());
    }

    @Test
    @DisplayName("Test chat API trả về Bad Request khi message bị rỗng")
    void testChatEmptyMessage() {
        ChatRequest request = ChatRequest.builder().message("   ").build();
        ResponseEntity<ChatResponse> responseEntity = controller.chat(request);

        assertEquals(HttpStatus.BAD_REQUEST, responseEntity.getStatusCode());
        assertNotNull(responseEntity.getBody());
        assertEquals("BAD_REQUEST", responseEntity.getBody().getStatus());
    }
}
