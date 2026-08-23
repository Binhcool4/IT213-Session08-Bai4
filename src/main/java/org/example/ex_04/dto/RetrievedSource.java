package org.example.ex_04.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RetrievedSource {
    private String id;
    private String text;
    private Double score;
    private Map<String, Object> metadata;
}
