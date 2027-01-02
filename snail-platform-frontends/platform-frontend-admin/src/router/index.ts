import { createRouter, createWebHistory, type RouteLocationNormalized, type RouteRecordRaw } from 'vue-router';
import { useAuthStore } from '@/stores/auth';
import type { MenuTreeNode } from '@/api/types';

const LoginView = () => import('@/views/login/LoginView.vue');
const AdminLayout = () => import('@/layouts/AdminLayout.vue');
const HomeView = () => import('@/views/home/HomeView.vue');
const OrgView = () => import('@/views/hrm/OrgView.vue');
const EmployeeView = () => import('@/views/hrm/EmployeeView.vue');
const RoleView = () => import('@/views/iam/RoleView.vue');
const AccountView = () => import('@/views/iam/AccountView.vue');
const ApprovalTaskView = () => import('@/views/approval/ApprovalTaskView.vue');
const ApprovalStartedView = () => import('@/views/approval/ApprovalStartedView.vue');
const ApprovalCcView = () => import('@/views/approval/ApprovalCcView.vue');
const ApprovalNotificationView = () => import('@/views/approval/ApprovalNotificationView.vue');
const ApprovalModelView = () => import('@/views/approval/ApprovalModelView.vue');
const ApprovalDesignerPage = () => import('@/views/approval/designer/DesignerPage.vue');
const ApprovalInstanceDetailView = () => import('@/views/approval/ApprovalInstanceDetailView.vue');
const ApprovalAdminView = () => import('@/views/approval/ApprovalAdminView.vue');
const ChangePasswordView = () => import('@/views/login/ChangePasswordView.vue');
const UiKitView = () => import('@/views/ui-kit/UiKitView.vue');
const ForbiddenView = () => import('@/views/error/ForbiddenView.vue');
const NotFoundView = () => import('@/views/error/NotFoundView.vue');
const PlaceholderView = () => import('@/views/placeholder/PlaceholderView.vue');

/**
 * 后端菜单 code → 已实现页面组件的映射；未命中走占位页（菜单先行工作流）。
 * 新页面落地时在此登记 code 即可，无需改菜单数据。
 */
const componentByMenuCode: Record<string, RouteRecordRaw['component']> = {
  'iam-account': AccountView,
  'iam-role': RoleView,
  'hrm-org': OrgView,
  'hrm-employee': EmployeeView,
  approvalTodo: ApprovalTaskView,
  approvalDone: ApprovalTaskView,
  approvalStarted: ApprovalStartedView,
  approvalCc: ApprovalCcView,
  approvalNotifications: ApprovalNotificationView,
  approvalModels: ApprovalModelView,
  'approval-admin-definition': ApprovalAdminView,
  'approval-admin-instance': ApprovalAdminView,
  'approval-admin-job': ApprovalAdminView,
  'approval-admin-audit': ApprovalAdminView,
  'approval-admin-tenant-config': ApprovalAdminView,
};

/**
 * 静态路由 = 登录 + 布局 + 首页兜底；业务路由由 /menus/my 下发动态注册（design §6.5 / 菜单管理详细设计）。
 * 菜单树不可用（权限空 / 后端未建菜单）时保留静态注册的页面，保证演示可用。
 */
const staticRoutes: RouteRecordRaw[] = [
  { path: '/login', name: 'login', component: LoginView, meta: { public: true } },
  { path: '/change-password', name: 'change-password', component: ChangePasswordView, meta: { titleKey: 'changePwd.title' } },
  { path: '/403', name: 'forbidden', component: ForbiddenView, meta: { public: true } },
  { path: '/404', name: 'not-found', component: NotFoundView, meta: { public: true } },
  {
    path: '/',
    name: 'layout',
    component: AdminLayout,
    redirect: '/home',
    children: [
      { path: 'home', name: 'home', component: HomeView, meta: { menuKey: 'home', titleKey: 'menu.home', icon: 'HomeFilled' } },
      { path: 'hrm/org', name: 'hrm-org', component: OrgView, meta: { menuKey: 'org', titleKey: 'menu.org', icon: 'OfficeBuilding', permission: 'hrm:org:view' } },
      { path: 'hrm/employee', name: 'hrm-employee', component: EmployeeView, meta: { menuKey: 'employee', titleKey: 'menu.employee', icon: 'User', permission: 'hrm:employee:view' } },
      { path: 'iam/role', name: 'iam-role', component: RoleView, meta: { menuKey: 'role', titleKey: 'menu.role', icon: 'Stamp', permission: 'iam:role:view' } },
      { path: 'iam/account', name: 'iam-account', component: AccountView, meta: { menuKey: 'account', titleKey: 'menu.account', icon: 'Key', permission: 'iam:account:view' } },
      { path: 'approval/todo', name: 'approval-todo', component: ApprovalTaskView, meta: { menuKey: 'approvalTodo', titleKey: 'menu.approvalTodo', icon: 'Finished', permission: 'approval:task:read' } },
      { path: 'approval/done', name: 'approval-done', component: ApprovalTaskView, meta: { menuKey: 'approvalDone', titleKey: 'menu.approvalDone', icon: 'CircleCheck', permission: 'approval:task:read' } },
      { path: 'approval/started', name: 'approval-started', component: ApprovalStartedView, meta: { menuKey: 'approvalStarted', titleKey: 'menu.approvalStarted', icon: 'Promotion', permission: 'approval:instance:read' } },
      { path: 'approval/cc', name: 'approval-cc', component: ApprovalCcView, meta: { menuKey: 'approvalCc', titleKey: 'menu.approvalCc', icon: 'Document' } },
      { path: 'approval/notifications', name: 'approval-notifications', component: ApprovalNotificationView, meta: { menuKey: 'approvalNotifications', titleKey: 'menu.approvalNotifications', icon: 'Bell' } },
      { path: 'approval/models', name: 'approval-models', component: ApprovalModelView, meta: { menuKey: 'approvalModels', titleKey: 'menu.approvalModels', icon: 'Share', permission: 'approval:model:list' } },
      { path: 'approval/designer/:modelId?', name: 'approval-designer', component: ApprovalDesignerPage, meta: { titleKey: 'menu.approvalDesigner', permission: 'approval:model:list' } },
      { path: 'approval/instances/:id', name: 'approval-instance-detail', component: ApprovalInstanceDetailView, meta: { titleKey: 'menu.approvalInstanceDetail', permission: 'approval:instance:read' } },
      { path: 'approval/admin', name: 'approval-admin', component: ApprovalAdminView, meta: { menuKey: 'approvalAdmin', titleKey: 'menu.approvalAdmin', icon: 'Setting' } },
      // 组件总览：公共设计系统的登记与验收入口，不依赖后端菜单数据（设计文档 V2.0 §9.1）
      { path: 'ui/kit', name: 'ui-kit', component: UiKitView, meta: { menuKey: 'kit', titleKey: 'menu.kit', icon: 'Grid' } },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/404' },
];

const router = createRouter({
  history: createWebHistory(),
  routes: staticRoutes,
});

/** 动态注册路由统一使用 `menu-` 前缀命名，便于登出/换号时整体清理。 */
const DYNAMIC_ROUTE_PREFIX = 'menu-';

/** 移除全部动态注册的业务路由。 */
export function resetDynamicRoutes(): void {
  for (const record of router.getRoutes()) {
    const name = record.name?.toString();
    if (name?.startsWith(DYNAMIC_ROUTE_PREFIX)) router.removeRoute(name);
  }
}

/**
 * 按 /menus/my 下发的菜单树注册业务路由（幂等：先清后注册）。
 *
 * <p>只注册 MENU 类型节点；DIRECTORY 用于侧边栏分组、BUTTON 用于按钮权限，
 * 均不产生路由。后端已按角色过滤授权，前端不再重复做权限裁剪。
 * 组件映射未命中的 code 落到占位页，保证菜单可见可导航。</p>
 *
 * @param tree 后端下发的菜单树
 */
export function registerDynamicRoutes(tree: MenuTreeNode[]): void {
  resetDynamicRoutes();
  const walk = (nodes: MenuTreeNode[]): void => {
    for (const node of nodes) {
      if (node.menuType === 'MENU' && node.path) {
        router.addRoute('layout', {
          path: node.path,
          name: DYNAMIC_ROUTE_PREFIX + node.code,
          component: componentByMenuCode[node.code] ?? PlaceholderView,
          meta: { menuKey: node.code, title: node.name, dynamic: true },
        });
      }
      if (node.children?.length) walk(node.children);
    }
  };
  walk(tree);
}

/** 强改密时的统一落点，并尽量保留原目标地址供改密后返回。 */
const forcePasswordTarget = (to: RouteLocationNormalized) => {
  if (to.path === '/change-password') return true;
  const queryRedirect = typeof to.query.redirect === 'string' ? to.query.redirect : '';
  const redirect = queryRedirect || (to.path !== '/login' ? to.fullPath : '');
  return { path: '/change-password', query: redirect ? { redirect } : {} };
};

router.beforeEach(async (to) => {
  const auth = useAuthStore();
  if (to.meta.public) {
    const ssoCallback = to.path === '/login'
      && typeof to.query.code === 'string'
      && typeof to.query.state === 'string';
    if (!auth.isLoggedIn || ssoCallback) return true;
    // 403/404 为纯公共提示页，始终放行，不参与登录态与权限判断。
    if (to.path === '/403' || to.path === '/404') return true;
    // 已登录访问登录页：先确保强改密不可绕过，再回到首页。
    if (!auth.me) {
      try {
        await auth.fetchMe();
      } catch {
        auth.clear();
        return true;
      }
    }
    if (auth.forcePasswordChange) return forcePasswordTarget(to);
    return to.path === '/login' ? { path: '/home' } : true;
  }
  if (!auth.isLoggedIn) {
    return { path: '/login', query: to.fullPath !== '/' ? { redirect: to.fullPath } : {} };
  }
  if (!auth.me) {
    try {
      await auth.fetchMe();
    } catch {
      auth.clear();
      return { path: '/login' };
    }
  }
  // 后端持久化的强改密标记优先于所有受保护页面，刷新/路由跳转均不可绕过。
  if (auth.forcePasswordChange) return forcePasswordTarget(to);
  if (to.path === '/change-password') return { path: '/home' };
  // 首次进入受保护区域时拉取授权菜单并动态注册路由；重解析当前目标以命中新路由。
  if (!auth.menusLoaded) {
    await auth.fetchMenus();
    registerDynamicRoutes(auth.menuTree);
    return to.fullPath;
  }
  // 按后端下发的权限码拦截无权页面；`*` 通配权限由 store.has 处理。
  const required = to.meta.permission;
  if (typeof required === 'string' && !auth.has(required)) {
    return { path: '/403', query: { from: to.fullPath } };
  }
  return true;
});

export default router;
