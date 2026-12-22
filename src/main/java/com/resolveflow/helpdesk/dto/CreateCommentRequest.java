package com.resolveflow.helpdesk.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateCommentRequest(
        @NotBlank(message = "Comment content cannot be empty")
        @Size(max = 4000, message = "Comment cannot exceed 4000 characters")
        String content,

        Boolean isInternalNote
) {}
