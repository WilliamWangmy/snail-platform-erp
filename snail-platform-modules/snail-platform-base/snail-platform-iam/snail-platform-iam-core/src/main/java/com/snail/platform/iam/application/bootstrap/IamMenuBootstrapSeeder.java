package com.snail.platform.iam.application.bootstrap;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.framework.security.task.IdentityScope;
import com.snail.platform.framework.security.task.SystemIdentityManager;
import com.snail.platform.iam.api.dto.menu.MenuCreateRequest;
import com.snail.platform.iam.api.dto.menu.MenuUpdateRequest;
import com.snail.platform.iam.api.dto.menu.MenuView;
import com.snail.platform.iam.api.dto.menu.RoleMenusRequest;
import com.snail.platform.iam.api.dto.permission.PermissionRegisterRequest;
import com.snail.platform.iam.application.menu.MenuApplicationService;
import com.snail.platform.iam.application.permission.PermissionApplicationService;
import com.snail.platform.iam.config.IamProperties;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.menu.MenuMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.menu.MenuRoleMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.permission.PermissionMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.RoleMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.tenant.TenantMapper;
import com.snail.platform.iam.infrastructure.persistence.po.menu.MenuPo;
import com.snail.platform.iam.infrastructure.persistence.po.menu.MenuRolePo;
import com.snail.platform.iam.infrastructure.persistence.po.permission.PermissionPo;
import com.snail.platform.iam.infrastructure.persistence.po.role.RolePo;
import com.snail.platform.iam.infrastructure.persistence.po.tenant.TenantPo;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * IAM 启动期菜单清单种子：扫描 classpath 上所有模块自带的 {@code menu/menu-manifest.yml}，
 * 幂等注册权限码、创建/更新菜单树，并把清单菜单合并授权给内置超级管理员角色。
 *
 * <p>插拔语义与部署模型一致：清单是各模块 starter 的编译期资源，仅当该模块被引入部署包时
 * 才出现在 classpath，故无需额外维护菜单模块清单；可通过
 * {@code snail.iam.bootstrap.menu-modules} 进一步限定生效模块。</p>
 *
 * <p>执行顺序排在 {@link IamBootstrapSeeder} 之后，确保默认租户、超管角色与账号已就位；
 * 权限码先于菜单注册（菜单服务会校验绑定权限码已注册），角色菜单授权取并集，
 * 绝不覆盖人工维护的既有授权。</p>
 */
@Component
public class IamMenuBootstrapSeeder implements ApplicationRunner, Ordered {

    /** 启动种子安全日志：仅记录模块、菜单编码与计数，不输出凭据。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(IamMenuBootstrapSeeder.class);

    /** 模块菜单清单固定资源路径；classpath*: 前缀汇总所有已部署模块的资源。 */
    private static final String MANIFEST_PATTERN = "classpath*:menu/menu-manifest.yml";

    /** 菜单树最大层级（不含按钮）。 */
    private static final int MAX_MENU_LEVEL = 3;
    /** 目录类型。 */
    private static final String TYPE_DIRECTORY = "DIRECTORY";
    /** 页面类型。 */
    private static final String TYPE_MENU = "MENU";
    /** 按钮类型。 */
    private static final String TYPE_BUTTON = "BUTTON";

    /** IAM 配置，提供启动种子开关、默认租户与超管角色编码。 */
    private final IamProperties properties;
    /** 系统主体管理器：为种子写入打开受控租户作用域。 */
    private final SystemIdentityManager identityManager;
    /** IAM 持久化门面：幂等预检与租户/角色/授权关系读写。 */
    private final IamPersistence persistence;
    /** 权限码应用服务：复用注册校验与平台审计。 */
    private final PermissionApplicationService permissions;
    /** 菜单应用服务：复用菜单 CRUD 校验、审计与角色菜单授权。 */
    private final MenuApplicationService menus;
    /** IAM 基础种子：复用超管角色权限码补授逻辑，避免与菜单注册顺序脱节。 */
    private final IamBootstrapSeeder adminSeeder;

    /**
     * 创建启动期菜单种子执行器。
     *
     * @param properties IAM 配置
     * @param identityManager 系统主体管理器
     * @param persistence IAM 持久化门面
     * @param permissions 权限码应用服务
     * @param menus 菜单应用服务
     * @param adminSeeder IAM 基础种子
     */
    public IamMenuBootstrapSeeder(IamProperties properties, SystemIdentityManager identityManager,
                                  IamPersistence persistence, PermissionApplicationService permissions,
                                  MenuApplicationService menus, IamBootstrapSeeder adminSeeder) {
        this.properties = properties;
        this.identityManager = identityManager;
        this.persistence = persistence;
        this.permissions = permissions;
        this.menus = menus;
        this.adminSeeder = adminSeeder;
    }

    /**
     * 执行菜单清单补缺：发现清单 → 校验结构 → 注册权限码 → 创建/更新菜单 → 授权超管角色。
     *
     * @param args 应用启动参数，本执行器不使用
     */
    @Override
    public void run(ApplicationArguments args) {
        IamProperties.Bootstrap cfg = properties.getBootstrap();
        if (!cfg.isEnabled() || !cfg.isMenuEnabled()) {
            LOGGER.info("iam menu bootstrap seeder skipped: bootstrap.enabled={}, menuEnabled={}",
                    cfg.isEnabled(), cfg.isMenuEnabled());
            return;
        }
        if (!identityManager.isConfigured()) {
            LOGGER.warn("iam menu bootstrap seeder skipped: snail.security.system-principal is not configured");
            return;
        }
        TenantPo tenant = persistence.mapper(TenantMapper.class).selectOne(new LambdaQueryWrapper<TenantPo>()
                .eq(TenantPo::getCode, cfg.getTenantCode())
                .eq(TenantPo::getDeleted, 0));
        if (tenant == null) {
            LOGGER.warn("iam menu bootstrap seeder skipped: default tenant {} not found", cfg.getTenantCode());
            return;
        }
        List<Manifest> manifests = discoverManifests(cfg);
        if (manifests.isEmpty()) {
            LOGGER.info("iam menu bootstrap seeder: no menu manifest found");
            return;
        }
        try (IdentityScope scope = identityManager.openForTenant(tenant.getId())) {
            applyManifests(cfg, tenant, manifests);
        } catch (RuntimeException failure) {
            LOGGER.error("iam menu bootstrap seeder failed: tenant={}", tenant.getCode(), failure);
            throw failure;
        }
    }

    /**
     * 发现并校验 classpath 上的菜单清单，按配置的模块白名单过滤。
     *
     * @param cfg 启动种子配置
     * @return 已校验并线性化的清单集合
     */
    private List<Manifest> discoverManifests(IamProperties.Bootstrap cfg) {
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver().getResources(MANIFEST_PATTERN);
            List<Manifest> result = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (Resource resource : resources) {
                String location = resource.getDescription();
                if (!seen.add(location)) {
                    continue;
                }
                Map<String, Object> doc;
                try (InputStream in = resource.getInputStream()) {
                    doc = new Yaml(new SafeConstructor(new LoaderOptions())).load(in);
                }
                if (!(doc instanceof Map<?, ?> raw)) {
                    throw new IllegalStateException("菜单清单根节点非映射：" + location);
                }
                String module = asString(raw.get("module"));
                if (module == null || module.isBlank()) {
                    throw new IllegalStateException("菜单清单缺少 module 字段：" + location);
                }
                if (!cfg.matchesMenuModule(module)) {
                    continue;
                }
                Object root = raw.get("root");
                if (!(root instanceof Map<?, ?> rootNode)) {
                    throw new IllegalStateException("菜单清单缺少 root 节点：" + location);
                }
                List<ManifestNode> nodes = new ArrayList<>();
                Set<String> codes = new HashSet<>();
                flatten(rootNode, 1, null, codes, nodes, location);
                result.add(new Manifest(module, location, nodes));
            }
            return result;
        } catch (RuntimeException failure) {
            throw failure;
        } catch (Exception failure) {
            throw new IllegalStateException("扫描模块菜单清单失败：" + MANIFEST_PATTERN, failure);
        }
    }

    /**
     * 递归校验并线性化菜单节点，保证父节点先于子节点出现。
     *
     * @param raw 当前节点映射
     * @param level 菜单层级（从 1 开始，按钮不计层级）
     * @param parentCode 父菜单编码，根节点为 null
     * @param codes 全局已见菜单编码，用于查重
     * @param out 线性化输出
     * @param location 清单资源描述，用于报错定位
     */
    private void flatten(Map<?, ?> raw, int level, String parentCode, Set<String> codes,
                         List<ManifestNode> out, String location) {
        String code = asString(raw.get("code"));
        String name = asString(raw.get("name"));
        Object rawType = raw.get("menuType");
        String menuType = rawType == null ? TYPE_DIRECTORY : asString(rawType);
        String where = location + ":" + (code == null ? name : code);
        if (code == null || code.isBlank() || name == null || name.isBlank()) {
            throw new IllegalStateException("菜单节点缺少 code 或 name：" + where);
        }
        if (!TYPE_DIRECTORY.equals(menuType) && !TYPE_MENU.equals(menuType) && !TYPE_BUTTON.equals(menuType)) {
            throw new IllegalStateException("菜单节点 menuType 非法：" + where + "=" + menuType);
        }
        if (!codes.add(code)) {
            throw new IllegalStateException("菜单编码重复：" + where);
        }
        String permissionCode = asString(raw.get("permissionCode"));
        String path = asString(raw.get("path"));
        String component = asString(raw.get("component"));
        String icon = asString(raw.get("icon"));
        int sortOrder = raw.get("sortOrder") instanceof Number n ? n.intValue() : 0;
        boolean visible = !Boolean.FALSE.equals(raw.get("visible"));
        if (TYPE_DIRECTORY.equals(menuType)) {
            if (path == null || path.isBlank() || permissionCode != null || component != null) {
                throw new IllegalStateException("目录须有 path 且不得绑定权限码/组件：" + where);
            }
        } else if (TYPE_MENU.equals(menuType)) {
            if (path == null || path.isBlank() || component == null || component.isBlank()
                    || permissionCode == null || permissionCode.isBlank()) {
                throw new IllegalStateException("页面菜单须有 path、component 与 permissionCode：" + where);
            }
        } else {
            if (permissionCode == null || permissionCode.isBlank()
                    || (path != null && !path.isBlank()) || (component != null && !component.isBlank())) {
                throw new IllegalStateException("按钮须有 permissionCode 且不得配置 path/component：" + where);
            }
        }
        out.add(new ManifestNode(level, code, name, menuType, path, component, icon,
                permissionCode, sortOrder, visible, parentCode));
        if (raw.get("children") instanceof List<?> children) {
            if (level >= MAX_MENU_LEVEL && !children.isEmpty()) {
                throw new IllegalStateException("菜单超过最大层级 " + MAX_MENU_LEVEL + "：" + where);
            }
            for (Object child : children) {
                if (!(child instanceof Map<?, ?> childNode)) {
                    throw new IllegalStateException("菜单 children 节点非映射：" + where);
                }
                flatten(childNode, level + 1, code, codes, out, location);
            }
        }
        if (raw.get("buttons") instanceof List<?> buttons) {
            if (!TYPE_MENU.equals(menuType) && !buttons.isEmpty()) {
                throw new IllegalStateException("仅页面菜单可挂按钮：" + where);
            }
            for (Object button : buttons) {
                if (!(button instanceof Map<?, ?> buttonNode)) {
                    throw new IllegalStateException("菜单 buttons 节点非映射：" + where);
                }
                String buttonPerm = asString(buttonNode.get("permissionCode"));
                String buttonCode = asString(buttonNode.get("code"));
                if (buttonCode == null || buttonCode.isBlank()) {
                    // 按钮编码允许字母/数字/点/下划线/横线，权限码三段冒号转为点号
                    buttonCode = code + "." + (buttonPerm == null ? "" : buttonPerm.replace(':', '.'));
                }
                Map<String, Object> normalized = new LinkedHashMap<>();
                buttonNode.forEach((key, value) -> normalized.put(String.valueOf(key), value));
                normalized.put("code", buttonCode);
                normalized.put("menuType", TYPE_BUTTON);
                flatten(normalized, level + 1, code, codes, out, location);
            }
        }
    }

    /**
     * 按清单顺序执行权限码注册、菜单补缺与角色菜单合并授权。
     *
     * @param cfg 启动种子配置
     * @param tenant 默认租户
     * @param manifests 已校验的清单集合
     */
    private void applyManifests(IamProperties.Bootstrap cfg, TenantPo tenant, List<Manifest> manifests) {
        int registeredPermissions = 0;
        int created = 0;
        int updated = 0;
        int unchanged = 0;
        Set<Long> manifestMenuIds = new LinkedHashSet<>();
        Map<String, MenuPo> byCode = loadMenus();

        for (Manifest manifest : manifests) {
            List<ManifestNode> nodes = manifest.nodes();
            Set<String> wantedPermissions = new TreeSet<>();
            nodes.stream().map(ManifestNode::permissionCode)
                    .filter(Objects::nonNull).forEach(wantedPermissions::add);
            registeredPermissions += ensurePermissions(manifest.module(), wantedPermissions);
            int moduleCreated = 0;
            int moduleUpdated = 0;
            for (ManifestNode node : nodes) {
                MenuPo existing = byCode.get(node.code());
                Long parentId = resolveParentId(node, byCode);
                if (existing == null) {
                    MenuView view = menus.create(new MenuCreateRequest(node.code(), parentId, node.name(),
                            node.menuType(), node.path(), node.component(), node.icon(), node.permissionCode(),
                            node.sortOrder(), node.visible()));
                    byCode.put(node.code(), toPo(view));
                    manifestMenuIds.add(view.id());
                    created++;
                    moduleCreated++;
                } else {
                    List<String> diff = differences(existing, node, byCode);
                    if (!diff.isEmpty()) {
                        if (diff.contains("parentId") && parentId == null) {
                            throw new IllegalStateException("启动种子不支持将菜单改为根节点：" + node.code());
                        }
                        MenuView view = menus.update(existing.getId(), new MenuUpdateRequest(
                                node.name(), parentId, node.path(), node.component(), node.icon(),
                                node.permissionCode(), node.sortOrder(), node.visible(), null,
                                existing.getVersion() == null ? 0 : existing.getVersion()));
                        byCode.put(node.code(), toPo(view));
                        LOGGER.info("iam bootstrap menu updated: code={}, fields={}", node.code(), diff);
                        updated++;
                        moduleUpdated++;
                    } else {
                        unchanged++;
                    }
                    manifestMenuIds.add(existing.getId());
                }
            }
            LOGGER.info("iam bootstrap menu manifest applied: module={}, created={}, updated={}, unchanged={}",
                    manifest.module(), moduleCreated, moduleUpdated, nodes.size() - moduleCreated - moduleUpdated);
        }
        if (cfg.isMenuGrantAdminRole()) {
            grantAdminRole(cfg, tenant, manifestMenuIds);
            // 清单新注册的权限码须同步补授给超管角色，否则菜单树可见但接口鉴权不通过
            adminSeeder.ensureAllPermissionsGranted(tenant, cfg.getAdminRoleCode());
        }
        LOGGER.info("iam menu bootstrap seeder completed: manifests={}, permissions={}, menus={} (create={}, update={}, unchanged={})",
                manifests.size(), registeredPermissions, created + updated + unchanged, created, updated, unchanged);
    }

    /**
     * 注册清单引用的权限码；已存在则跳过，避免覆盖既有描述或状态。
     *
     * @param module 模块 ID，用于生成注册说明
     * @param wanted 目标权限码全集
     * @return 本次新注册的权限码数量
     */
    private int ensurePermissions(String module, Set<String> wanted) {
        Set<String> existing = persistence.mapper(PermissionMapper.class).selectList(
                        new LambdaQueryWrapper<PermissionPo>())
                .stream().map(PermissionPo::getPermissionCode).collect(java.util.stream.Collectors.toSet());
        int registered = 0;
        for (String code : wanted) {
            if (existing.contains(code)) {
                continue;
            }
            permissions.register(new PermissionRegisterRequest(code, "模块菜单清单权限码（" + module + "）"));
            existing.add(code);
            registered++;
        }
        if (registered > 0) {
            LOGGER.info("iam bootstrap permissions registered: module={}, count={}", module, registered);
        }
        return registered;
    }

    /**
     * 加载全量未删除菜单，按 code 建索引；同时供父节点解析与字段比对使用。
     *
     * @return code → 菜单 PO
     */
    private Map<String, MenuPo> loadMenus() {
        Map<String, MenuPo> byCode = new LinkedHashMap<>();
        for (MenuPo po : persistence.mapper(MenuMapper.class).selectList(null)) {
            byCode.put(po.getCode(), po);
        }
        return byCode;
    }

    /**
     * 解析节点的父菜单 ID；父节点必须已存在且位于同一清单内。
     *
     * @param node 菜单节点
     * @param byCode 现有菜单索引（含本清单已创建的节点）
     * @return 父菜单 ID，根节点返回 null
     */
    private Long resolveParentId(ManifestNode node, Map<String, MenuPo> byCode) {
        if (node.parentCode() == null) {
            return null;
        }
        MenuPo parent = byCode.get(node.parentCode());
        if (parent == null) {
            throw new IllegalStateException("菜单 " + node.code() + " 的父节点 " + node.parentCode() + " 不存在");
        }
        return parent.getId();
    }

    /**
     * 逐字段比对已存在菜单与清单期望值，返回有差异的字段名集合。
     *
     * @param existing 现有菜单
     * @param want 清单期望节点
     * @param byCode 现有菜单索引，用于把 parentId 反解为 parentCode
     * @return 差异字段列表，空列表表示完全一致
     */
    private List<String> differences(MenuPo existing, ManifestNode want, Map<String, MenuPo> byCode) {
        List<String> diff = new ArrayList<>();
        if (!Objects.equals(existing.getName(), want.name())) {
            diff.add("name");
        }
        if (!Objects.equals(existing.getMenuType(), want.menuType())) {
            diff.add("menuType");
        }
        String existingParentCode = existing.getParentId() == null ? null
                : byCode.values().stream()
                        .filter(p -> Objects.equals(p.getId(), existing.getParentId()))
                        .map(MenuPo::getCode).findFirst().orElse(null);
        if (!Objects.equals(existingParentCode, want.parentCode())) {
            diff.add("parentId");
        }
        if (!Objects.equals(existing.getPath(), want.path())) {
            diff.add("path");
        }
        if (!Objects.equals(existing.getComponent(), want.component())) {
            diff.add("component");
        }
        if (!Objects.equals(existing.getIcon(), want.icon())) {
            diff.add("icon");
        }
        if (!Objects.equals(existing.getPermissionCode(), want.permissionCode())) {
            diff.add("permissionCode");
        }
        int sortOrder = existing.getSortOrder() == null ? 0 : existing.getSortOrder();
        if (sortOrder != want.sortOrder()) {
            diff.add("sortOrder");
        }
        boolean visible = existing.getVisible() != null && existing.getVisible() == 1;
        if (visible != want.visible()) {
            diff.add("visible");
        }
        return diff;
    }

    /**
     * 把清单菜单 ID 合并授权给内置超管角色：仅补缺，保留既有人工授权。
     *
     * @param cfg 启动种子配置
     * @param tenant 默认租户
     * @param manifestMenuIds 清单中的全部菜单 ID
     */
    private void grantAdminRole(IamProperties.Bootstrap cfg, TenantPo tenant, Set<Long> manifestMenuIds) {
        if (manifestMenuIds.isEmpty()) {
            return;
        }
        RolePo role = persistence.mapper(RoleMapper.class).selectOne(new LambdaQueryWrapper<RolePo>()
                .eq(RolePo::getTenantId, tenant.getId())
                .eq(RolePo::getCode, cfg.getAdminRoleCode())
                .eq(RolePo::getDeleted, 0));
        if (role == null) {
            LOGGER.warn("iam bootstrap menu grant skipped: role {} not found", cfg.getAdminRoleCode());
            return;
        }
        Set<Long> granted = persistence.mapper(MenuRoleMapper.class).selectList(
                        new LambdaQueryWrapper<MenuRolePo>()
                                .eq(MenuRolePo::getTenantId, tenant.getId())
                                .eq(MenuRolePo::getRoleId, role.getId()))
                .stream().map(MenuRolePo::getMenuId).collect(java.util.stream.Collectors.toSet());
        Set<Long> merged = new LinkedHashSet<>(granted);
        merged.addAll(manifestMenuIds);
        if (merged.size() == granted.size()) {
            return;
        }
        menus.grantRoleMenus(role.getId(), new RoleMenusRequest(
                role.getVersion() == null ? 0 : role.getVersion(), new ArrayList<>(merged)));
        LOGGER.info("iam bootstrap role menus granted: role={}, before={}, added={}",
                cfg.getAdminRoleCode(), granted.size(), merged.size() - granted.size());
    }

    /**
     * 把菜单视图转换为 PO，供后续同批次节点比对父节点与字段。
     *
     * @param view 菜单视图
     * @return 等价菜单 PO
     */
    private MenuPo toPo(MenuView view) {
        MenuPo po = new MenuPo();
        po.setId(view.id());
        po.setCode(view.code());
        po.setParentId(view.parentId());
        po.setName(view.name());
        po.setMenuType(view.menuType());
        po.setPath(view.path());
        po.setComponent(view.component());
        po.setIcon(view.icon());
        po.setPermissionCode(view.permissionCode());
        po.setSortOrder(view.sortOrder());
        po.setVisible(view.visible() ? 1 : 0);
        po.setStatus(view.status());
        po.setVersion(view.version());
        return po;
    }

    /**
     * 安全读取 YAML 标量值；非字符串标量返回 null，由调用方按场景报错。
     *
     * @param value YAML 节点值
     * @return 字符串值，可空
     */
    private String asString(Object value) {
        return value instanceof String s ? s : null;
    }

    /**
     * 排在 IAM 启动种子（HIGHEST_PRECEDENCE + 100）之后，确保租户与超管角色已就位。
     *
     * @return 有序值
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 110;
    }

    /** 单份模块菜单清单：模块 ID、资源描述与线性化后的有序节点。 */
    private record Manifest(String module, String location, List<ManifestNode> nodes) {
    }

    /** 线性化菜单节点：字段与清单一一对应，parentCode 用于跨节点解析父子关系。 */
    private record ManifestNode(int level, String code, String name, String menuType, String path,
                                String component, String icon, String permissionCode, int sortOrder,
                                boolean visible, String parentCode) {
    }
}
