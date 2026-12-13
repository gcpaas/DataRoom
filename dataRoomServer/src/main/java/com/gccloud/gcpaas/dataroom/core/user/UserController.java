package com.gccloud.gcpaas.dataroom.core.user;

import com.gccloud.gcpaas.dataroom.core.bean.Resp;
import com.gccloud.gcpaas.dataroom.core.bean.PageVo;
import com.gccloud.gcpaas.dataroom.core.config.DataRoomConfig;
import com.gccloud.gcpaas.dataroom.core.constant.DataRoomRole;
import com.gccloud.gcpaas.dataroom.core.constant.UserStatus;
import com.gccloud.gcpaas.dataroom.core.entity.UserEntity;
import com.gccloud.gcpaas.dataroom.core.exception.DataRoomException;
import com.gccloud.gcpaas.dataroom.core.shiro.LoginUser;
import com.gccloud.gcpaas.dataroom.core.user.dto.UserDTO;
import com.gccloud.gcpaas.dataroom.core.user.dto.UserProfileDTO;
import com.gccloud.gcpaas.dataroom.core.user.dto.UserQueryDTO;
import com.gccloud.gcpaas.dataroom.core.user.service.TokenService;
import com.gccloud.gcpaas.dataroom.core.user.service.UserService;
import com.gccloud.gcpaas.dataroom.core.util.LoginUserUtils;
import com.gccloud.gcpaas.dataroom.core.util.CryptoService;
import com.gccloud.gcpaas.dataroom.core.util.TokenUtils;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.xiaoymin.knife4j.annotations.ApiSort;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.StringUtils;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.stereotype.Controller;
import org.springframework.util.Assert;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 用户管理
 */
@Tag(name = "用户管理", description = "提供用户登录、认证及用户信息相关接口。")
@ApiSort(value = 200)
@RestController
@Controller
@RequestMapping("/dataRoom/user")

public class UserController {

    @Resource
    private UserService userService;
    @Resource
    private TokenService tokenService;
    @Resource
    private DataRoomConfig dataRoomConfig;
    @Resource
    private CryptoService cryptoService;
    @Resource(name = "captchaCache")
    private Cache<String, String> captchaCache;

    @GetMapping("/current")
    @RequiresRoles(value = DataRoomRole.SHARER)
    @Operation(summary = "登录用户", description = "获取当前登录用户信息")
    public Resp<LoginUser> current() {
        LoginUser currentUser = LoginUserUtils.getCurrentUser();
        currentUser.setPassword(null);
        return Resp.success(currentUser);
    }

    @PostMapping("/login")
    @Operation(summary = "登录", description = "账号密码登录，需携带验证码")
    
    public Resp<String> login(@RequestBody Map<String, String> params) {
        String username = params.get("username");
        String password = params.get("password");
        String captchaKey = params.get("captchaKey");
        String captchaCode = params.get("captchaCode");

        // 校验验证码
        if (StringUtils.isBlank(captchaKey) || StringUtils.isBlank(captchaCode)) {
            return Resp.error("验证码不能为空");
        }
        String cachedCode = captchaCache.getIfPresent(captchaKey);
        if (cachedCode == null) {
            return Resp.error("验证码已过期，请刷新后重试");
        }
        if (!cachedCode.equals(captchaCode.toLowerCase())) {
            return Resp.error("验证码不正确");
        }
        // 验证通过后立即删除，防止重复使用
        captchaCache.invalidate(captchaKey);

        // 解密密码
        String decryptedPassword = cryptoService.decryptClientPayload(password);
        Assert.isTrue(StringUtils.isNotBlank(decryptedPassword), "用户名或密码错误");

        // 优先从数据库查询用户（使用account字段查询）
        UserEntity dbUser = userService.getByAccount(username);
        if (dbUser != null) {
            if (userService.isLoginLockActive(dbUser)) {
                return Resp.error("账号已锁定，请10分钟后重试");
            }
            if (dbUser.getStatus() != UserStatus.NORMAL && dbUser.getStatus() != UserStatus.LOCKED) {
                return Resp.error("用户已禁用或状态异常");
            }
            // 数据库用户认证
            if (!cryptoService.verifyPassword(decryptedPassword, dbUser.getPassword())) {
                userService.recordLoginFailure(dbUser);
                Assert.isTrue(false, "用户名或密码错误");
            }
            if (cryptoService.needsPasswordUpgrade(dbUser.getPassword())) {
                userService.upgradePassword(dbUser, cryptoService.hashPassword(decryptedPassword));
            }
            if (UserService.isExpired(dbUser)) {
                return Resp.error("用户已过期");
            }
            userService.recordLoginSuccess(dbUser);
            String token = tokenService.createToken(username);
            return Resp.success(token);
        }
        throw new DataRoomException("用户名或密码错误");
    }

    @PostMapping("/logout")
    @Operation(summary = "退出登录", description = "删除当前登录token")
    public Resp<Void> logout(HttpServletRequest request) {
        tokenService.removeToken(TokenUtils.getToken(request, dataRoomConfig.getJwt().getTokenKey()));
        return Resp.success(null);
    }

    @GetMapping("/page")
    @RequiresRoles(value = DataRoomRole.MANAGER)
    @Operation(summary = "分页查询用户")
    public Resp<PageVo<UserEntity>> page(UserQueryDTO queryDTO) {
        return Resp.success(userService.page(queryDTO));
    }

    @GetMapping("/detail/{id}")
    @RequiresRoles(value = DataRoomRole.MANAGER)
    @Operation(summary = "获取用户详情")
    public Resp<UserEntity> detail(@PathVariable String id) {
        return Resp.success(userService.getUserById(id));
    }

    @PostMapping("/add")
    @RequiresRoles(value = DataRoomRole.MANAGER)
    @Operation(summary = "新增用户")
    public Resp<Void> add(@RequestBody UserDTO dto) {
        if (StringUtils.isNotBlank(dto.getPassword())) {
            dto.setPassword(cryptoService.decryptClientPayload(dto.getPassword()));
        }
        userService.add(dto);
        return Resp.success(null);
    }

    @PostMapping("/update")
    @RequiresRoles(value = DataRoomRole.MANAGER)
    @Operation(summary = "更新用户")
    public Resp<Void> update(@RequestBody UserDTO dto) {
        if (StringUtils.isNotBlank(dto.getPassword())) {
            dto.setPassword(cryptoService.decryptClientPayload(dto.getPassword()));
        }
        userService.update(dto);
        return Resp.success(null);
    }

    @PostMapping("/delete/{id}")
    @RequiresRoles(value = DataRoomRole.MANAGER)
    @Operation(summary = "删除用户")
    public Resp<Void> delete(@PathVariable String id) {
        userService.delete(id);
        return Resp.success(null);
    }

    @PostMapping("/unlock/{id}")
    @RequiresRoles(value = DataRoomRole.MANAGER)
    @Operation(summary = "解锁用户")
    public Resp<Void> unlock(@PathVariable String id) {
        userService.unlock(id);
        return Resp.success(null);
    }

    @GetMapping("/roles")
    @RequiresRoles(value = DataRoomRole.MANAGER)
    @Operation(summary = "获取所有角色")
    public Resp<List<Map<String, String>>> roles() {
        List<Map<String, String>> roles = List.of(
                Map.of("code", DataRoomRole.MANAGER, "name", "管理员"),
                Map.of("code", DataRoomRole.DEVELOPER, "name", "开发者"),
                Map.of("code", DataRoomRole.SHARER, "name", "访问者")
        );
        return Resp.success(roles);
    }

    @PostMapping("/profile/update")
    @RequiresRoles(value = DataRoomRole.DEVELOPER)
    @Operation(summary = "更新个人信息", description = "仅允许修改用户名和密码")
    
    public Resp<Void> updateProfile(@RequestBody UserProfileDTO dto) {
        LoginUser currentUser = LoginUserUtils.getCurrentUser();
        String password = StringUtils.isNotBlank(dto.getPassword())
                ? cryptoService.decryptClientPayload(dto.getPassword()) : dto.getPassword();
        userService.updateProfile(currentUser.getAccount(), dto.getUsername(), password);
        return Resp.success(null);
    }
}
