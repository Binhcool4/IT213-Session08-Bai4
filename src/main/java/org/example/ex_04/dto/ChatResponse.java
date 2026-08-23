package org.example.ex_04.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatResponse {
    private String answer;
    private List<RetrievedSource> sources;
    @Builder.Default
    private Instant timestamp = Instant.now();
    @Builder.Default
    private String status = "SUCCESS";
}
