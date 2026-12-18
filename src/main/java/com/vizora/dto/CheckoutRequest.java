package com.vizora.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.List;

public record CheckoutRequest(
        @NotBlank String customerName,
        @NotBlank @Email String email,
        @Pattern(regexp = "^$|[0-9+\\- ]{7,20}", message = "Invalid phone number") String phone,
        @NotBlank String address,
        @NotEmpty @Valid List<Item> items) {

    public record Item(
            @NotNull Long productId,
            @Min(1) int quantity) {
    }
}