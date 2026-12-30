package com.thoeun.agriculture.dto.auth;

import java.util.List;

// Plain-text codes are returned exactly once; only hashes are stored
public record RecoveryCodesResponse(List<String> recoveryCodes) {
}
