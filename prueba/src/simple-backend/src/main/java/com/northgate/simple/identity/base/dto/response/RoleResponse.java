package com.northgate.simple.identity.base.dto.response;

import java.util.List;

public record RoleResponse(String role, List<String> permissions) {
}
