package com.g01.club.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CancelDTO {

    @Size(max = 200, message = "原因长度不能超过 200")
    private String reason;
}
