package com.payflow.dto;

import java.util.List;

/**
 * One page of results plus what the page links need ("Page 2 of 7").
 * Page numbers start at 0 internally; the JSP shows number + 1.
 * (Method names mirror Spring Data's Page, which you will meet in other projects.)
 */
public class PageResult<T> {

    private final List<T> content;
    private final int number;
    private final int size;
    private final long totalElements;

    public PageResult(List<T> content, int number, int size, long totalElements) {
        this.content = content;
        this.number = number;
        this.size = size;
        this.totalElements = totalElements;
    }

    public static <T> PageResult<T> empty(int size) {
        return new PageResult<>(List.of(), 0, size, 0);
    }

    public List<T> getContent() {
        return content;
    }

    public int getNumber() {
        return number;
    }

    public int getSize() {
        return size;
    }

    public long getTotalElements() {
        return totalElements;
    }

    /** Rounds up: 21 rows at 10 per page = 3 pages. */
    public int getTotalPages() {
        return (int) ((totalElements + size - 1) / size);
    }

    public boolean isFirst() {
        return number == 0;
    }

    public boolean isLast() {
        return number >= getTotalPages() - 1;
    }
}
