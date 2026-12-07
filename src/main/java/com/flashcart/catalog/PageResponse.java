package com.flashcart.catalog;

import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class PageResponse<T> {
    private List<T> data;
    private String nextCursor; // The cursor to fetch the next page. Null if it's the last page.
}