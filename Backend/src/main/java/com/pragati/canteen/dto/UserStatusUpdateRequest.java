package com.pragati.canteen.dto;

import jakarta.validation.constraints.NotNull;
import lombok.*;

/**
 * Request payload for activating or deactivating a Student/Faculty user account.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserStatusUpdateRequest {

    @NotNull(message = "Active status flag is required.")
    private Boolean active;
}
