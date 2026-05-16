package com.reels.module.review.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class NeighborDTO {
    private Ref current;
    private Ref prev;
    private Ref next;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Ref {
        private Long id;
        private String reviewId;
    }
}
