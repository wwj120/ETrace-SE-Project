package com.etrace.interfaces.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.etrace.application.AuthApp;
import com.etrace.infrastructure.entity.SysUser;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthApp authApp;

    public AuthController(AuthApp authApp) {
        this.authApp = authApp;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, String> body) {
        SysUser user = authApp.login(body.get("username"), body.get("password"));
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("token", StpUtil.getTokenValue());
        res.put("userId", user.getId().toString());
        res.put("username", user.getUsername());
        res.put("maskedPhone", com.etrace.application.CertificateApp.maskPhone(user.getPhone()));
        res.put("role", user.getRole());
        res.put("displayName", user.getDisplayName());
        return res;
    }
}