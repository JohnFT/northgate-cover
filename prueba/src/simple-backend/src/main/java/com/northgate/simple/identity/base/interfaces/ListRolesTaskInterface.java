package com.northgate.simple.identity.base.interfaces;

import java.util.List;

import com.northgate.simple.identity.base.dto.response.RoleResponse;

public interface ListRolesTaskInterface {

    List<RoleResponse> execute();
}
