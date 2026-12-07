package com.streaksage.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import javax.validation.constraints.Size;
import java.time.LocalDate;

@Data
public class CompletionRequest {

    /** Optional; defaults to "today" in the user's timezone. Past dates = back-fill. */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate date;

    @Size(max = 255)
    private String note;
}
