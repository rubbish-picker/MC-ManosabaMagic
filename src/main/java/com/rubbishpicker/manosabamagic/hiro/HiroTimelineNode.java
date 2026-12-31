package com.rubbishpicker.manosabamagic.hiro;

public record HiroTimelineNode(
        String id,
        String parentId,
        String message,
        long createdAtMillis) {
}