package com.snail.platform.iam.api.dto.permission;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 权限码注册请求；权限码创建后不可改，仅支持启停（详细设计 §7.2）。
 *
 * @param permissionCode 权限码，&lt;domain&gt;:&lt;resource&gt;:&lt;action&gt; 三段式，禁止通配符
 * @param description 用途说明，可空
 */
public record PermissionRegisterRequest(
        @NotBlank @Size(max = 128)
        @Pattern(regexp = "[a-z][a-z0-9]*(?:-[a-z0-9]+)*(?::[a-z][a-z0-9]*(?:-[a-z0-9]+)*){2}",
                message = "permission code must be <domain>:<resource>:<action>")
        String permissionCode,
        @Size(max = 255) String description) {
}
