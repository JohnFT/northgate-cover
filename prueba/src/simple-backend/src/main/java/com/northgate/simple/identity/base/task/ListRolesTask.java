package com.northgate.simple.identity.base.task;

import java.util.Arrays;
import java.util.List;

import org.springframework.stereotype.Component;

import com.northgate.simple.identity.base.dto.response.RoleResponse;
import com.northgate.simple.identity.base.interfaces.ListRolesTaskInterface;
import com.northgate.simple.identity.common.service.RolePermissionService;
import com.northgate.simple.shared.constants.Enums.Role;

@Component
public class ListRolesTask implements ListRolesTaskInterface {

    @Override
    public List<RoleResponse> execute() {
        return Arrays.stream(Role.values())
                .map(role -> new RoleResponse(role.name(), RolePermissionService.permissions(role)))
                .toList();
    }
}
