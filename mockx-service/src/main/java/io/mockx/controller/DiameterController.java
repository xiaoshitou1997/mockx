package io.mockx.controller;

import io.mockx.ApiResponse;
import io.mockx.enums.Permission;
import io.mockx.exception.BizException;
import io.mockx.exception.ErrorCode;
import io.mockx.security.RequirePermission;
import io.mockx.dto.diameter.AvpDefinitionView;
import io.mockx.protocol.diameter.codec.AvpDictionary;
import io.mockx.protocol.diameter.codec.AvpType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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
    public ApiResponse<AvpDefinitionView> registerAvp(@RequestBody Map<String, Object> body) {
        String name = body.get("name") == null ? null : String.valueOf(body.get("name"));
        AvpType type;
        try {
            type = AvpType.valueOf(String.valueOf(body.get("type")));
        } catch (IllegalArgumentException e) {
            throw BizException.of(ErrorCode.BAD_REQUEST);
        }
        if (name == null || name.trim().isEmpty() || !(body.get("code") instanceof Number)) {
            throw BizException.of(ErrorCode.BAD_REQUEST);
        }
        int code = ((Number) body.get("code")).intValue();
        long vendorId = body.get("vendorId") instanceof Number ? ((Number) body.get("vendorId")).longValue() : 0L;
        AvpDictionary.register(name, code, vendorId, type);
        return ApiResponse.ok(new AvpDefinitionView(name, code, type.name(), vendorId));
    }
}
