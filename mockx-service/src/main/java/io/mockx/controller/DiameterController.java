package io.mockx.controller;

import io.mockx.common.error.CommonErrorCodeEnum;

import io.mockx.common.web.ApiResponse;
import io.mockx.enums.Permission;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.security.RequirePermission;
import io.mockx.dto.diameter.AvpDefinitionView;
import io.mockx.dto.diameter.RegisterAvpRequest;
import io.mockx.protocol.diameter.codec.AvpDictionary;
import io.mockx.protocol.diameter.codec.AvpType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/diameter")
public class DiameterController {

    @GetMapping("/dictionary")
    @RequirePermission(Permission.DIAMETER_DICT_MANAGE)
    public ApiResponse<List<AvpDefinitionView>> dictionary() {
        List<AvpDefinitionView> result = new ArrayList<>();
        for (AvpDictionary.Def def : AvpDictionary.all()) {
            result.add(new AvpDefinitionView(def.name(), def.code(), def.type().name(), def.vendorId()));
        }
        return ApiResponse.ok(result);
    }

    @PostMapping("/dictionary")
    @RequirePermission(Permission.DIAMETER_DICT_MANAGE)
    public ApiResponse<AvpDefinitionView> registerAvp(@Valid @RequestBody RegisterAvpRequest request) {
        AvpType type;
        try {
            type = AvpType.valueOf(request.getType());
        } catch (IllegalArgumentException e) {
            throw new ServiceException(CommonErrorCodeEnum.COMMON_PARAM_INVALID);
        }
        long vendorId = request.getVendorId() == null ? 0L : request.getVendorId();
        String name = request.getName().trim();
        AvpDictionary.register(name, request.getCode(), vendorId, type);
        return ApiResponse.ok(new AvpDefinitionView(name, request.getCode(), type.name(), vendorId));
    }
}
