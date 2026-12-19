package com.etrace.application;

import cn.dev33.satoken.stp.StpUtil;
import com.etrace.domain.exception.DomainException;
import com.etrace.domain.exception.ErrorCodes;
import com.etrace.infrastructure.entity.SysUser;
import com.etrace.infrastructure.repository.SysUserRepository;
import org.springframework.stereotype.Service;

@Service
public class AuthApp {

    private final SysUserRepository userRepo;

    public AuthApp(SysUserRepository userRepo) {
        this.userRepo = userRepo;
    }

    public SysUser login(String username, String password) {
        SysUser user = userRepo.findByUsername(username)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "用户不存在"));
        if (!user.getPasswordHash().equals(password)) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "密码错误");
        }
        StpUtil.login(user.getId());
        return user;
    }
}